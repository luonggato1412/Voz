package com.vozreader.data.network

import com.vozreader.ui.components.CloudflareVerificationEvaluator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CloudflareChallengeCoordinatorTest {

    @Test
    fun concurrentRequestsCoalesceIntoSingleChallengeAndShareOutcome() = runTest {
        val coordinator = CloudflareChallengeCoordinator()

        val call1 = async { coordinator.requestVerification("https://voz.vn/f/17/", "old_cf") }
        val call2 = async { coordinator.requestVerification("https://voz.vn/t/123/", "old_cf") }
        val call3 = async { coordinator.requestVerification("https://voz.vn/account/alerts", "old_cf") }

        advanceUntilIdle()

        val active = coordinator.activeChallenge.value
        assertNotNull(active)
        assertEquals(1L, active!!.id)
        assertEquals("https://voz.vn/f/17/", active.url)
        assertEquals("old_cf", active.previousCfClearance)

        coordinator.resolveChallenge(active.id, succeeded = true)
        advanceUntilIdle()

        assertTrue(call1.await())
        assertTrue(call2.await())
        assertTrue(call3.await())
        assertNull(coordinator.activeChallenge.value)
    }

    @Test
    fun dismissedChallengeReturnsFalseAndAllowsSubsequentChallenges() = runTest {
        val coordinator = CloudflareChallengeCoordinator()

        val first = async { coordinator.requestVerification("https://voz.vn/") }
        advanceUntilIdle()
        val firstId = coordinator.activeChallenge.value!!.id
        coordinator.resolveChallenge(firstId, succeeded = false)
        assertFalse(first.await())
        assertNull(coordinator.activeChallenge.value)

        val second = async { coordinator.requestVerification("https://voz.vn/f/33/") }
        advanceUntilIdle()
        val secondReq = coordinator.activeChallenge.value!!
        assertEquals(firstId + 1, secondReq.id)
        coordinator.resolveChallenge(secondReq.id, succeeded = true)
        assertTrue(second.await())
    }

    @Test
    fun verificationEvaluatorRequiresDistinctNewCfClearanceAndValidPageTitle() {
        // Blank or unchanged cf_clearance must NOT pass
        assertFalse(
            CloudflareVerificationEvaluator.isVerified(
                currentCfClearance = null,
                previousCfClearance = "old_val",
                pageTitle = "theNEXTvoz",
            ),
        )
        assertFalse(
            CloudflareVerificationEvaluator.isVerified(
                currentCfClearance = "old_val",
                previousCfClearance = "old_val",
                pageTitle = "theNEXTvoz",
            ),
        )

        // New cf_clearance while still on "Just a moment..." must NOT pass
        assertFalse(
            CloudflareVerificationEvaluator.isVerified(
                currentCfClearance = "new_val",
                previousCfClearance = "old_val",
                pageTitle = "Just a moment...",
            ),
        )
        assertFalse(
            CloudflareVerificationEvaluator.isVerified(
                currentCfClearance = "new_val",
                previousCfClearance = null,
                pageTitle = "",
            ),
        )

        // Distinct new cf_clearance + real forum title MUST pass
        assertTrue(
            CloudflareVerificationEvaluator.isVerified(
                currentCfClearance = "new_val",
                previousCfClearance = "old_val",
                pageTitle = "theNEXTvoz",
            ),
        )
        assertTrue(
            CloudflareVerificationEvaluator.isVerified(
                currentCfClearance = "fresh_val",
                previousCfClearance = null,
                pageTitle = "Chuyện trò linh tinh | theNEXTvoz",
            ),
        )
    }
}
