package com.dandi.nyummy.cutscene.service

import com.dandi.nyummy.coin.entity.Coin
import com.dandi.nyummy.coin.enum.CoinHistoryCategory
import com.dandi.nyummy.coin.service.CoinService
import com.dandi.nyummy.cutscene.entity.CutsceneBundleReward
import com.dandi.nyummy.cutscene.repository.CutsceneBundleRewardRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.springframework.test.util.ReflectionTestUtils
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class CutsceneBundleRewardTransactionServiceTest {

    private val userId = 1L
    private val bundleId = "MORNING"
    private val rewardId = 7L
    private val now = Instant.parse("2026-12-30T00:00:00Z")
    private val coin = Coin(userId = userId).apply { balance = 1000 }

    private val cutsceneBundleRewardRepository = mockk<CutsceneBundleRewardRepository>()
    private val coinService = mockk<CoinService>()

    private val cutsceneBundleRewardTransactionService =
        CutsceneBundleRewardTransactionService(cutsceneBundleRewardRepository, coinService)

    private fun stubReward(claimedReward: CutsceneBundleReward?) {
        every { coinService.lockCoin(userId) } returns coin
        every { cutsceneBundleRewardRepository.findByUserIdAndBundleId(userId, bundleId) } returns claimedReward
        every { cutsceneBundleRewardRepository.save(any()) } answers {
            firstArg<CutsceneBundleReward>().also { ReflectionTestUtils.setField(it, "id", rewardId) }
        }
        every { coinService.increaseBalance(any(), any(), any(), any()) } returns 1300
    }

    @Test
    fun `코인 행을 잠근 뒤에 받은 기록을 확인하고 기록을 남긴 다음 코인을 넣는다`() {
        stubReward(claimedReward = null)

        val response =
            cutsceneBundleRewardTransactionService.claimCutsceneBundleReward(userId, bundleId, 300, claimedAt = now)

        assertEquals(bundleId, response.bundleId)
        assertEquals(300, response.coinQuantity)
        assertEquals(1300, response.balance)
        assertEquals(now, response.claimedAt)
        verifyOrder {
            coinService.lockCoin(userId)
            cutsceneBundleRewardRepository.findByUserIdAndBundleId(userId, bundleId)
            cutsceneBundleRewardRepository.save(any())
            coinService.increaseBalance(coin, 300, CoinHistoryCategory.CUTSCENE_BUNDLE_REWARD, rewardId)
        }
        verify(exactly = 1) { coinService.increaseBalance(any(), any(), any(), any()) }
    }

    @Test
    fun `이미 받았으면 코인을 더 주지 않고 처음 받은 코인과 시각과 지금 잔액을 반환한다`() {
        val firstClaimedAt = now.minusSeconds(3600)
        stubReward(claimedReward = CutsceneBundleReward(userId, bundleId, coinQuantity = 200, firstClaimedAt))

        val response =
            cutsceneBundleRewardTransactionService.claimCutsceneBundleReward(userId, bundleId, 300, claimedAt = now)

        assertEquals(200, response.coinQuantity)
        assertEquals(firstClaimedAt, response.claimedAt)
        assertEquals(coin.balance, response.balance)
        verifyOrder {
            coinService.lockCoin(userId)
            cutsceneBundleRewardRepository.findByUserIdAndBundleId(userId, bundleId)
        }
        verify(exactly = 0) { cutsceneBundleRewardRepository.save(any()) }
        verify(exactly = 0) { coinService.increaseBalance(any(), any(), any(), any()) }
    }
}
