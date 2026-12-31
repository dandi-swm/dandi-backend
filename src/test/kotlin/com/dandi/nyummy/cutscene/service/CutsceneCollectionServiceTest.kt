package com.dandi.nyummy.cutscene.service

import com.dandi.nyummy.coin.entity.Coin
import com.dandi.nyummy.coin.enum.CoinHistoryCategory
import com.dandi.nyummy.coin.service.CoinService
import com.dandi.nyummy.cutscene.dto.CutsceneBundleResult
import com.dandi.nyummy.cutscene.dto.CutsceneResult
import com.dandi.nyummy.cutscene.entity.CutsceneBundleReward
import com.dandi.nyummy.cutscene.entity.UserCutscene
import com.dandi.nyummy.cutscene.repository.CutsceneBundleRewardRepository
import com.dandi.nyummy.cutscene.repository.UserCutsceneRepository
import com.dandi.nyummy.exception.BusinessException
import com.dandi.nyummy.exception.errorcode.CutsceneErrorCode
import com.dandi.nyummy.exception.errorcode.ErrorCode
import com.dandi.nyummy.language.enum.Language
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CutsceneCollectionServiceTest {

    private val userId = 1L
    private val bundleId = "MORNING"
    private val now = Instant.parse("2026-12-30T00:00:00Z")
    private val firstClaimedAt = now.minusSeconds(3600)
    private val coin = Coin(userId = userId).apply { balance = 1000 }

    private val cutsceneBundleService = mockk<CutsceneBundleService>()
    private val userCutsceneRepository = mockk<UserCutsceneRepository>()
    private val cutsceneBundleRewardRepository = mockk<CutsceneBundleRewardRepository>()
    private val coinService = mockk<CoinService>()

    private val cutsceneCollectionService = CutsceneCollectionService(
        cutsceneBundleService = cutsceneBundleService,
        userCutsceneRepository = userCutsceneRepository,
        cutsceneBundleRewardRepository = cutsceneBundleRewardRepository,
        cutsceneBundleRewardTransactionService =
        CutsceneBundleRewardTransactionService(cutsceneBundleRewardRepository, coinService),
        clock = Clock.fixed(now.plusMillis(700), ZoneOffset.UTC),
    )

    private fun stubCollection(
        cutsceneIds: List<Long>,
        collectedIds: List<Long>,
        claimedReward: CutsceneBundleReward? = null,
    ): List<UserCutscene> {
        val userCutscenes = collectedIds.map { UserCutscene(userId, it, firstMetAt = now, firstMealId = 10L) }
        every { cutsceneBundleService.getCutsceneBundles() } returns listOf(createBundle(cutsceneIds))
        every { userCutsceneRepository.findAllByUserId(userId) } returns userCutscenes
        every { userCutsceneRepository.findByUserIdAndCutsceneId(userId, any()) } answers {
            userCutscenes.find { it.cutsceneId == secondArg<Long>() }
        }
        every { cutsceneBundleRewardRepository.findAllByUserId(userId) } returns listOfNotNull(claimedReward)
        every { cutsceneBundleRewardRepository.findByUserIdAndBundleId(userId, bundleId) } returns claimedReward
        every { cutsceneBundleRewardRepository.save(any()) } answers { firstArg() }
        every { coinService.lockCoin(userId) } returns coin
        every { coinService.increaseBalance(any(), any(), any(), any()) } returns 1300
        return userCutscenes
    }

    private fun createClaimedReward() =
        CutsceneBundleReward(userId, bundleId, coinQuantity = 200, claimedAt = firstClaimedAt)

    @Test
    fun `다 모은 묶음의 보상을 받으면 묶음의 코인을 한 번 넣고 초 단위 시각을 반환한다`() {
        stubCollection(cutsceneIds = listOf(13L, 14L), collectedIds = listOf(13L, 14L))

        val response = cutsceneCollectionService.claimCutsceneBundleReward(userId, bundleId)

        assertEquals(300, response.coinQuantity)
        assertEquals(1300, response.balance)
        assertEquals(now, response.claimedAt)
        verify(exactly = 1) {
            coinService.increaseBalance(coin, 300, CoinHistoryCategory.CUTSCENE_BUNDLE_REWARD, any())
        }
    }

    @Test
    fun `받은 뒤 묶음에 새 컷신이 추가돼도 코인을 더 주지 않고 처음 결과를 반환한다`() {
        stubCollection(
            cutsceneIds = listOf(13L, 14L, 60L),
            collectedIds = listOf(13L, 14L),
            claimedReward = createClaimedReward(),
        )

        val response = cutsceneCollectionService.claimCutsceneBundleReward(userId, bundleId)

        assertEquals(200, response.coinQuantity)
        assertEquals(firstClaimedAt, response.claimedAt)
        assertEquals(coin.balance, response.balance)
        verify(exactly = 1) { coinService.lockCoin(userId) }
        verifyNoRewardGiven()
    }

    @Test
    fun `다 모으지 않은 묶음은 BUNDLE_NOT_COMPLETED 예외를 던지고 코인을 주지 않는다`() {
        stubCollection(cutsceneIds = listOf(13L, 14L), collectedIds = listOf(13L))

        assertBusinessException(CutsceneErrorCode.BUNDLE_NOT_COMPLETED) {
            cutsceneCollectionService.claimCutsceneBundleReward(userId, bundleId)
        }

        verify(exactly = 0) { coinService.lockCoin(any()) }
        verifyNoRewardGiven()
    }

    @Test
    fun `없는 묶음은 BUNDLE_NOT_FOUND 예외를 던지고 코인을 주지 않는다`() {
        stubCollection(cutsceneIds = listOf(13L), collectedIds = listOf(13L))

        assertBusinessException(CutsceneErrorCode.BUNDLE_NOT_FOUND) {
            cutsceneCollectionService.claimCutsceneBundleReward(userId, "NOT_EXISTING")
        }

        verify(exactly = 0) { coinService.lockCoin(any()) }
        verifyNoRewardGiven()
    }

    @Test
    fun `상세를 열면 도감의 NEW가 꺼지고 다시 열어도 처음 연 시각이 남는다`() {
        val userCutscene = stubCollection(cutsceneIds = listOf(13L, 14L), collectedIds = listOf(13L)).single()
        assertTrue(cutsceneCollectionService.getCutsceneCollection(userId, Language.KO).hasNew)

        cutsceneCollectionService.updateCutsceneViewedAt(userId, 13L)

        assertEquals(now, userCutscene.viewedAt)
        val collection = cutsceneCollectionService.getCutsceneCollection(userId, Language.KO)
        assertFalse(collection.hasNew)
        assertFalse(collection.bundles.single().hasNew)
        assertFalse(collection.cutscenes.first { it.cutsceneId == 13L }.isNew)

        val viewedAt = now.minusSeconds(60)
        userCutscene.viewedAt = viewedAt
        cutsceneCollectionService.updateCutsceneViewedAt(userId, 13L)
        assertEquals(viewedAt, userCutscene.viewedAt)
    }

    @Test
    fun `만나지 않은 컷신의 상세를 열면 CUTSCENE_NOT_COLLECTED 예외를 던지고 NEW를 그대로 둔다`() {
        val userCutscene = stubCollection(cutsceneIds = listOf(13L, 14L), collectedIds = listOf(13L)).single()

        assertBusinessException(CutsceneErrorCode.CUTSCENE_NOT_COLLECTED) {
            cutsceneCollectionService.updateCutsceneViewedAt(userId, 14L)
        }

        assertNull(userCutscene.viewedAt)
    }

    private fun verifyNoRewardGiven() {
        verify(exactly = 0) { cutsceneBundleRewardRepository.save(any()) }
        verify(exactly = 0) { coinService.increaseBalance(any(), any(), any(), any()) }
    }

    private fun assertBusinessException(errorCode: ErrorCode, block: () -> Unit) {
        val exception = assertFailsWith<BusinessException> { block() }
        assertEquals(errorCode, exception.errorCode)
    }

    private fun createBundle(cutsceneIds: List<Long>) = CutsceneBundleResult(
        id = bundleId,
        displayOrder = 1,
        startHour = 5,
        endHour = 11,
        pickRate = null,
        isEverydayMixed = false,
        rewardCoinQuantity = 300,
        lockedDescription = "",
        lockedDescriptionTranslations = emptyMap(),
        cutscenes = cutsceneIds.mapIndexed { index, id ->
            CutsceneResult(
                id = id,
                bundleId = bundleId,
                displayOrder = index + 1,
                name = "컷신 $id",
                nameTranslations = emptyMap(),
                daysOfWeek = null,
                startHour = null,
                endHour = null,
            )
        },
    )
}
