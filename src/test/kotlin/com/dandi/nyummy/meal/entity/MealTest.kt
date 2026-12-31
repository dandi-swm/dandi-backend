package com.dandi.nyummy.meal.entity

import com.dandi.nyummy.meal.dto.Nutrition
import com.dandi.nyummy.meal.enum.MealAnalysisVersion
import com.dandi.nyummy.meal.enum.MealStatus
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class MealTest {

    // resetNutrition

    @Test
    fun `합계와 아이콘을 비워도 대표 이름과 고양이 코멘트, 상태는 그대로다`() {
        val meal = Meal(
            status = MealStatus.COMPLETED,
            imageKey = "meals/1/uuid.jpg",
            mealAt = Instant.parse("2026-11-14T03:00:00Z"),
            userId = 1L,
            analysisVersion = MealAnalysisVersion.V2,
        ).apply {
            updateName("불고기 백반")
            updateNutrition(Nutrition(calory = 825, carbs = 88, protein = 44, fat = 31))
            updateIconId(12L)
            updateCatComment("든든하게 먹었다냥")
        }

        meal.resetNutrition()

        assertNull(meal.calory)
        assertNull(meal.carbs)
        assertNull(meal.protein)
        assertNull(meal.fat)
        assertNull(meal.iconId)
        assertEquals("불고기 백반", meal.name)
        assertEquals("든든하게 먹었다냥", meal.catComment)
        assertEquals(MealStatus.COMPLETED, meal.status)
    }

    // canClaimCutscene

    @Test
    fun `컷신은 WAITING과 ANALYZING과 COMPLETED 상태에서만 받을 수 있다`() {
        val claimableStatuses = MealStatus.entries.filter { createCutsceneMeal(it).canClaimCutscene }

        assertEquals(listOf(MealStatus.WAITING, MealStatus.ANALYZING, MealStatus.COMPLETED), claimableStatuses)
    }

    @Test
    fun `이미 컷신을 받았거나 컷신을 받을 수 있게 기록한 식사가 아니면 어느 상태에서도 받을 수 없다`() {
        MealStatus.entries.forEach { status ->
            val claimedMeal = createCutsceneMeal(status).apply { updateCutsceneId(1L) }
            val notEligibleMeal = createCutsceneMeal(status, isCutsceneEligible = false)

            assertFalse(claimedMeal.canClaimCutscene, "status=$status")
            assertFalse(notEligibleMeal.canClaimCutscene, "status=$status")
        }
    }

    private fun createCutsceneMeal(status: MealStatus, isCutsceneEligible: Boolean = true) = Meal(
        status = status,
        imageKey = "meals/1.jpg",
        mealAt = Instant.parse("2026-12-30T13:00:00Z"),
        userId = 1L,
        isCutsceneEligible = isCutsceneEligible,
    )
}
