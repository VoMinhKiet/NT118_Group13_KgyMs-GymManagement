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
    private fun file(uid: String) = AtomicFile(File(directory, "nutrition_intake_${memberAccountKey(uid)}.json"))

    override suspend fun read(uid: String): NutritionIntake = withContext(Dispatchers.IO) {
        diskLock.withLock { readFile(uid) }
    }

    private fun readFile(uid: String): NutritionIntake {
        val raw = try {
            file(uid).readFully().toString(Charsets.UTF_8)
        } catch (missing: FileNotFoundException) {
            if (file(uid).baseFile.exists()) throw missing
            return NutritionIntake()
        }
        val data = JSONObject(raw)
        check(data.getInt("version") == 1 && data.getString("account") == memberAccountKey(uid))
        val goal = if (data.isNull("energyGoal")) null else data.getInt("energyGoal")
        val entries = data.getJSONArray("entries")
        return NutritionIntake(List(entries.length()) { index -> decodeEntry(entries.getJSONObject(index), uid) }, goal)
    }

    override suspend fun write(uid: String, data: NutritionIntake) = withContext(Dispatchers.IO) {
        diskLock.withLock { writeFile(uid, data) }
    }

    private fun writeFile(uid: String, data: NutritionIntake) {
        val rows = JSONArray()
        data.entries.forEach { row ->
            require(row.uid == uid)
            rows.put(encodeEntry(row))
        }
        val bytes = JSONObject().put("version", 1).put("account", memberAccountKey(uid))
            .put("energyGoal", data.energyGoal ?: JSONObject.NULL)
            .put("entries", rows).toString().toByteArray(Charsets.UTF_8)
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

    private fun encodeEntry(row: NutritionIntakeEntry): JSONObject {
        val amounts = JSONObject()
        row.reference.amounts.forEach { (nutrient, amount) -> amounts.put(nutrient.name, amount) }
        return JSONObject().put("id", row.id).put("date", row.date).put("slot", row.slot.name)
            .put("foodId", row.foodId).put("vi", row.vi).put("en", row.en).put("portion", row.portion.name)
            .put("quantity", row.quantity).put("referenceQuantity", row.referenceQuantity).put("amounts", amounts)
    }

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
