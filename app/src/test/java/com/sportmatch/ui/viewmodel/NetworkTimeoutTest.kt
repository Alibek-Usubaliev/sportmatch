package com.sportmatch.ui.viewmodel

import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class NetworkTimeoutTest {
    @Test
    fun nullableResponseIsNotTimeout() = runBlocking {
        assertNull(networkRequest { null })
    }

    @Test
    fun parentCancellationIsPreserved() = runBlocking {
        try {
            withTimeout(20) {
                networkRequest { delay(1_000) }
            }
            fail("Expected parent timeout")
        } catch (_: TimeoutCancellationException) {
        }
    }
}
