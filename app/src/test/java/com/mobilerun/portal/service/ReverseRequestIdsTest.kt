package com.mobilerun.portal.service

import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ReverseRequestIdsTest {
    private class RecordingTransport : ReverseRpcTransport {
        override val generation = 1L
        val ids: MutableList<Long> = Collections.synchronizedList(mutableListOf())

        override fun send(text: String): Boolean {
            ids.add(JSONObject(text).getLong("id"))
            return true
        }
    }

    @Test
    fun idsStartPositiveAndIncrease() {
        val first = ReverseRequestIds.next()
        val second = ReverseRequestIds.next()

        assertTrue(first >= 1L)
        assertTrue(second > first)
    }
}
