package com.kgyms.app.data.local

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class MemberMediaDiskCacheTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun cachedVersionCanBeReadOfflineAfterReopeningTheCache() = runBlocking {
        val cache = MemberMediaDiskCache(folder.root, 30, 10)
        val key = "photo-v1-320"
        val events = mutableListOf<MemberMediaLoadEvent>()
        assertEquals("OK", loadCachedMemberMedia(key, cache, ::decode, events::add) { "OK".toByteArray() })
        assertEquals(listOf(MemberMediaLoadEvent.DiskMiss, MemberMediaLoadEvent.NetworkReady, MemberMediaLoadEvent.DiskStored), events)
        events.clear()
        var attempted = false
        val reopened = MemberMediaDiskCache(folder.root, 30, 10)
        val image = loadCachedMemberMedia(key, reopened, ::decode, events::add) { attempted = true; throw IOException("offline") }
        assertEquals("OK", image)
        assertFalse(attempted)
        assertEquals(listOf(MemberMediaLoadEvent.DiskHit), events)
        assertNull(loadCachedMemberMedia("photo-v2-320", reopened, ::decode) { throw IOException("offline") })
    }

    @Test fun corruptedCacheAndFailedResponsesLeaveTheBundledFallbackAvailable() = runBlocking {
        val cache = MemberMediaDiskCache(folder.root, 30, 10)
        cache.write("corrupt", "bad".toByteArray())
        val events = mutableListOf<MemberMediaLoadEvent>()
        assertNull(loadCachedMemberMedia("corrupt", cache, ::decode, events::add) { "invalid".toByteArray() })
        assertEquals(listOf(MemberMediaLoadEvent.DiskDecodeFailed, MemberMediaLoadEvent.NetworkDecodeFailed), events)
        assertNull(cache.read("corrupt"))
        assertEquals("OK", loadCachedMemberMedia("corrupt", cache, ::decode) { "OK".toByteArray() })
        assertArrayEquals("OK".toByteArray(), cache.read("corrupt"))
    }

    @Test fun capsSingleEntriesAndEvictsTheLeastRecentlyUsedImage() {
        var now = 10000L
        val cache = MemberMediaDiskCache(folder.root, 6, 4) { now += 10000; now }
        cache.write("a", byteArrayOf(1, 2, 3))
        cache.write("b", byteArrayOf(4, 5, 6))
        assertArrayEquals(byteArrayOf(1, 2, 3), cache.read("a"))
        cache.write("c", byteArrayOf(7, 8, 9))
        assertNull(cache.read("b"))
        cache.write("oversize", ByteArray(5))
        assertNull(cache.read("oversize"))
        assertNotNull(cache.read("a"))
        assertNotNull(cache.read("c"))
    }

    @Test fun cancellationIsNotConvertedToOfflineFailure() = runBlocking {
        val cache = MemberMediaDiskCache(folder.root, 30, 10)
        try {
            loadCachedMemberMedia("key", cache, ::decode) { throw CancellationException("closed") }
            fail("Expected cancellation")
        } catch (_: CancellationException) {
            assertNull(cache.read("key"))
        }
    }

    @Test fun concurrentRendersOfTheSameRenditionFetchOnceAndReuseTheCache() = runBlocking {
        val locks = MemberMediaRequestLocks()
        val cache = MemberMediaDiskCache(folder.root, 30, 10)
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var downloads = 0
        suspend fun render() = locks.withUrl("photo-v1-320") {
            loadCachedMemberMedia("photo-v1-320", cache, ::decode) {
                downloads++
                started.complete(Unit)
                finish.await()
                "OK".toByteArray()
            }
        }
        val first = async { render() }
        started.await()
        val second = async(start = CoroutineStart.UNDISPATCHED) { render() }
        assertFalse(second.isCompleted)
        finish.complete(Unit)
        assertEquals("OK", first.await())
        assertEquals("OK", second.await())
        assertEquals(1, downloads)
    }

    @Test fun leavingAnImageScreenReleasesTheRenditionForTheNextCaller() = runBlocking {
        val locks = MemberMediaRequestLocks()
        val first = async(start = CoroutineStart.UNDISPATCHED) {
            locks.withUrl("photo-v1-640") { CompletableDeferred<Unit>().await() }
        }
        val second = async(start = CoroutineStart.UNDISPATCHED) {
            locks.withUrl("photo-v1-640") { "OK" }
        }
        assertFalse(second.isCompleted)
        first.cancelAndJoin()
        assertEquals("OK", second.await())
    }

    private fun decode(bytes: ByteArray) = bytes.toString(Charsets.UTF_8).takeIf { it == "OK" }
}
