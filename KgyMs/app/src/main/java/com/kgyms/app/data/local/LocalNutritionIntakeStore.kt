package com.kgyms.app.data.local

import android.content.Context
import android.util.AtomicFile
import com.kgyms.app.data.model.*
import com.kgyms.app.data.repository.NutritionIntakeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException

internal class LocalNutritionIntakeStore(context: Context) : NutritionIntakeStore {
    private companion object { val diskLock = Mutex() }

    private val directory = context.applicationContext.noBackupFilesDir
    private fun file(uid: String, legacy: Boolean = false): AtomicFile {
        val prefix = if (legacy) "nutrition_intake" else "nutrition_intake_sync"
        return AtomicFile(File(directory, "${prefix}_${memberAccountKey(uid)}.json"))
    }

    override suspend fun read(uid: String): IntakeJournal = withContext(Dispatchers.IO) {
        diskLock.withLock {
            val data = readObject(file(uid))
            if (data == null) {
                val initial = IntakeJournal.migrate(readLegacy(uid))
                // Commit the outbox and its IDs before they can be sent. Leave the old file intact.
                writeFile(uid, initial)
                initial
            } else {
                check(data.getInt("version") == 2 && data.getString("account") == memberAccountKey(uid))
                val records = data.getJSONArray("records").rows().map { decodeRow(it, uid) }
                val indexed = records.associateBy { it.key }
                check(indexed.size == records.size)
                IntakeJournal(indexed, decodeMutations(data.getJSONArray("pending"), uid),
                    decodeMutations(data.getJSONArray("conflicts"), uid), data.getLong("localRevision"))
            }
        }
    }

    private fun readObject(file: AtomicFile): JSONObject? {
        val raw = try {
            file.readFully().toString(Charsets.UTF_8)
        } catch (missing: FileNotFoundException) {
            if (file.baseFile.exists()) throw missing
            return null
        }
        return JSONObject(raw)
    }

    private fun readLegacy(uid: String): NutritionIntake {
        val data = readObject(file(uid, legacy = true)) ?: return NutritionIntake()
        check(data.getInt("version") == 1 && data.getString("account") == memberAccountKey(uid))
        val goal = if (data.isNull("energyGoal")) null else data.getInt("energyGoal")
        val entries = data.getJSONArray("entries")
        return NutritionIntake(List(entries.length()) { index -> decodeEntry(entries.getJSONObject(index), uid) }, goal)
    }

    override suspend fun write(uid: String, data: IntakeJournal) = withContext(Dispatchers.IO) {
        diskLock.withLock {
            // Separate session objects can briefly overlap during a recreation or account switch.
            val current = readObject(file(uid)) ?: throw IntakeJournalChanged()
            check(current.getInt("version") == 2 && current.getString("account") == memberAccountKey(uid))
            if (data.localRevision != current.getLong("localRevision") + 1) throw IntakeJournalChanged()
            writeFile(uid, data)
        }
    }

    private fun writeFile(uid: String, data: IntakeJournal) {
        fun row(key: IntakeKey, revision: Int, writeId: String, value: IntakeValue): JSONObject {
            require(value.entry == null || value.entry.uid == uid)
            return JSONObject().put("date", key.date).put("id", key.id)
                .put("record", JSONObject(IntakeSyncCodec.encode(key, revision, writeId, value)))
        }
        fun queue(items: List<IntakeMutation>) = JSONArray(items.map {
            row(it.key, it.expected + 1, it.writeId, it.value).put("migration", it.migration)
        })
        val records = JSONArray(data.records.values.map { row(it.key, it.revision, it.writeId, it.value) })
        val bytes = JSONObject().put("version", 2).put("account", memberAccountKey(uid))
            .put("localRevision", data.localRevision)
            .put("records", records).put("pending", queue(data.pending)).put("conflicts", queue(data.conflicts))
            .toString().toByteArray(Charsets.UTF_8)
        val file = file(uid)
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            stream.fd.sync()
            file.finishWrite(stream)
        } catch (failure: Exception) {
            file.failWrite(stream)
            throw failure
        }
    }

    private fun JSONArray.rows() = List(length()) { getJSONObject(it) }

    private fun decodeRow(row: JSONObject, uid: String) = IntakeSyncCodec.decode(uid,
        IntakeKey(row.getString("date"), row.getString("id")), row.getJSONObject("record").nutritionFields())

    private fun decodeMutations(rows: JSONArray, uid: String) = rows.rows().map { row ->
        val record = decodeRow(row, uid)
        IntakeMutation(record.key, record.revision - 1, record.writeId, record.value, row.getBoolean("migration"))
    }.also { require(it.map(IntakeMutation::writeId).distinct().size == it.size) }

    private fun decodeEntry(row: JSONObject, uid: String): NutritionIntakeEntry {
        val amounts = row.getJSONObject("amounts")
        return NutritionIntakeEntry(
            id = row.getString("id"), uid = uid, date = row.getString("date"),
            slot = MealSlot.valueOf(row.getString("slot")), foodId = row.getString("foodId"),
            vi = row.getString("vi"), en = row.getString("en"),
            portion = FoodPortion.valueOf(row.getString("portion")), quantity = row.getDouble("quantity"),
            referenceQuantity = row.getDouble("referenceQuantity"),
            reference = FoodNutrition(FoodNutrient.entries.filter { amounts.has(it.name) }
                .associateWith { amounts.getDouble(it.name) }),
        )
    }
}
