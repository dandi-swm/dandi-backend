package com.dandi.nyummy.meal.service

import com.dandi.nyummy.cutscene.dto.MealCutsceneResponse
import com.dandi.nyummy.cutscene.service.CutsceneService
import com.dandi.nyummy.exception.BusinessException
import com.dandi.nyummy.exception.errorcode.AuthErrorCode
import com.dandi.nyummy.exception.errorcode.CutsceneErrorCode
import com.dandi.nyummy.exception.errorcode.ErrorCode
import com.dandi.nyummy.exception.errorcode.MealErrorCode
import com.dandi.nyummy.exception.errorcode.UserErrorCode
import com.dandi.nyummy.meal.entity.Meal
import com.dandi.nyummy.meal.enum.MealStatus
import com.dandi.nyummy.meal.repository.MealRepository
import com.dandi.nyummy.user.entity.Profile
import com.dandi.nyummy.user.repository.ProfileRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.springframework.test.util.ReflectionTestUtils
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class MealCutsceneServiceTest {

    private val userId = 1L
    private val mealId = 10L
    private val zone = ZoneId.of("America/New_York")
    private val createdAt = Instant.parse("2026-12-30T13:00:00Z")

    // 사진의 촬영 시각. 이 시각으로 뽑으면 결과가 갈리도록 기록한 시각과 시와 요일을 다르게 둔다.
    private val mealAt = Instant.parse("2026-12-28T00:00:00Z")
    private val claimableStatuses = setOf(MealStatus.WAITING, MealStatus.ANALYZING, MealStatus.COMPLETED)

    private val profileRepository = mockk<ProfileRepository>()
    private val mealRepository = mockk<MealRepository>()
    private val cutsceneService = mockk<CutsceneService>()

    private val mealCutsceneService = MealCutsceneService(profileRepository, mealRepository, cutsceneService)

    private val mealCutscene = MealCutsceneResponse(
        cutsceneId = 13L,
        bundleId = "MORNING",
        isFirst = true,
        isBundleCompleted = false,
        bundleCollectedCount = 1,
        bundleTotalCount = 12,
        collectedCount = 1,
        totalCount = 59,
    )

    private fun givenMeal(
        status: MealStatus = MealStatus.WAITING,
        isCutsceneEligible: Boolean = true,
        ownerId: Long = userId,
    ): Meal {
        val meal = Meal(
            status = status,
            imageKey = "meals/1.jpg",
            mealAt = mealAt,
            userId = ownerId,
            isCutsceneEligible = isCutsceneEligible,
        )
        ReflectionTestUtils.setField(meal, "id", mealId)
        meal.createdAt = createdAt
        every { profileRepository.findProfileWithLockByUserId(userId) } returns Profile(userId = userId)
        every { mealRepository.findMealWithLockById(mealId) } returns meal
        every { cutsceneService.createMealCutscene(userId, mealId, createdAt, zone) } returns mealCutscene
        every { cutsceneService.getMealCutscene(userId, mealId, mealCutscene.cutsceneId) } returns mealCutscene
        return meal
    }

    @Test
    fun `프로필과 식사를 차례로 잠근 뒤 기록한 시각과 시간대로 컷신을 받아 식사에 남긴다`() {
        val meal = givenMeal()

        assertEquals(mealCutscene, mealCutsceneService.claimMealCutscene(userId, mealId, zone))

        assertEquals(mealCutscene.cutsceneId, meal.cutsceneId)
        verifyOrder {
            profileRepository.findProfileWithLockByUserId(userId)
            mealRepository.findMealWithLockById(mealId)
            cutsceneService.createMealCutscene(userId, mealId, createdAt, zone)
        }
    }

    @Test
    fun `같은 식사로 다시 부르면 새로 뽑지 않고 처음 받은 컷신을 준다`() {
        givenMeal()

        val first = mealCutsceneService.claimMealCutscene(userId, mealId, zone)
        val second = mealCutsceneService.claimMealCutscene(userId, mealId, ZoneId.of("Asia/Seoul"))

        assertEquals(first, second)
        verify(exactly = 1) { cutsceneService.createMealCutscene(any(), any(), any(), any()) }
        verify(exactly = 1) { cutsceneService.getMealCutscene(userId, mealId, first.cutsceneId) }
    }

    @Test
    fun `이미 받은 식사는 받을 수 없는 상태가 됐어도 처음 받은 컷신을 준다`() {
        val meal = givenMeal()
        mealCutsceneService.claimMealCutscene(userId, mealId, zone)
        meal.updateStatus(MealStatus.FAILED)

        assertEquals(mealCutscene, mealCutsceneService.claimMealCutscene(userId, mealId, zone))
    }

    @Test
    fun `계산을 기다리거나 계산 중이거나 끝난 식사로 컷신을 받는다`() {
        claimableStatuses.forEach { status ->
            val meal = givenMeal(status)

            mealCutsceneService.claimMealCutscene(userId, mealId, zone)

            assertEquals(mealCutscene.cutsceneId, meal.cutsceneId, "status=$status")
        }
    }

    @Test
    fun `그 밖의 상태면 CUTSCENE_NOT_CLAIMABLE 예외를 던지고 컷신을 남기지 않는다`() {
        (MealStatus.entries - claimableStatuses).forEach { status ->
            assertNotClaimed(CutsceneErrorCode.CUTSCENE_NOT_CLAIMABLE, givenMeal(status))
        }
    }

    @Test
    fun `컷신을 받을 수 있게 기록한 식사가 아니면 CUTSCENE_NOT_CLAIMABLE 예외를 던진다`() {
        assertNotClaimed(
            CutsceneErrorCode.CUTSCENE_NOT_CLAIMABLE,
            givenMeal(MealStatus.COMPLETED, isCutsceneEligible = false),
        )
    }

    @Test
    fun `삭제된 식사면 MEAL_NOT_FOUND 예외를 던진다`() {
        assertNotClaimed(MealErrorCode.MEAL_NOT_FOUND, givenMeal().apply { updateDeletedAt(createdAt) })
    }

    @Test
    fun `남의 식사면 FORBIDDEN 예외를 던진다`() {
        assertNotClaimed(AuthErrorCode.FORBIDDEN, givenMeal(ownerId = 2L))
    }

    @Test
    fun `식사나 프로필이 없으면 예외를 던진다`() {
        givenMeal()
        every { mealRepository.findMealWithLockById(mealId) } returns null
        assertBusinessException(MealErrorCode.MEAL_NOT_FOUND) {
            mealCutsceneService.claimMealCutscene(userId, mealId, zone)
        }

        every { profileRepository.findProfileWithLockByUserId(userId) } returns null
        assertBusinessException(UserErrorCode.PROFILE_NOT_FOUND) {
            mealCutsceneService.claimMealCutscene(userId, mealId, zone)
        }
    }

    private fun assertNotClaimed(errorCode: ErrorCode, meal: Meal) {
        assertBusinessException(errorCode) { mealCutsceneService.claimMealCutscene(userId, mealId, zone) }

        assertNull(meal.cutsceneId)
        verify(exactly = 0) { cutsceneService.createMealCutscene(any(), any(), any(), any()) }
    }

    private fun assertBusinessException(errorCode: ErrorCode, block: () -> Unit) {
        val exception = assertFailsWith<BusinessException> { block() }
        assertEquals(errorCode, exception.errorCode)
    }
}
