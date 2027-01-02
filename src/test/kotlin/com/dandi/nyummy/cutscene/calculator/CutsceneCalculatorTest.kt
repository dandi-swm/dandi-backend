package com.dandi.nyummy.cutscene.calculator

import com.dandi.nyummy.cutscene.dto.CutsceneBundleResult
import com.dandi.nyummy.cutscene.entity.Cutscene
import com.dandi.nyummy.cutscene.entity.CutsceneBundle
import com.dandi.nyummy.cutscene.mapper.toCutsceneBundleResult
import java.time.DayOfWeek
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CutsceneCalculatorTest {

    private val everydayIds = (1L..12L).toList()
    private val morningIds = (13L..24L).toList()
    private val lunchIds = (25L..32L).toList()
    private val dinnerIds = (33L..40L).toList()
    private val lateNightIds = (41L..50L).toList()
    private val rareIds = (51L..56L).toList()
    private val mondayId = 57L
    private val fridayId = 58L
    private val weekendBrunchId = 59L

    private val bundles = listOf(
        createBundle("EVERYDAY", 1, createCutscenes("EVERYDAY", everydayIds)),
        createBundle("MORNING", 2, createCutscenes("MORNING", morningIds), startHour = 5, endHour = 11),
        createBundle(
            "LUNCH",
            3,
            createCutscenes("LUNCH", lunchIds),
            startHour = 11,
            endHour = 15,
            isEverydayMixed = true,
        ),
        createBundle(
            "DINNER",
            4,
            createCutscenes("DINNER", dinnerIds),
            startHour = 17,
            endHour = 21,
            isEverydayMixed = true,
        ),
        createBundle("LATE_NIGHT", 5, createCutscenes("LATE_NIGHT", lateNightIds), startHour = 21, endHour = 5),
        createBundle("RARE", 6, createCutscenes("RARE", rareIds), pickRate = 10),
        createBundle(
            "WEEKDAY",
            7,
            listOf(
                createCutscene(mondayId, "WEEKDAY", 1, daysOfWeek = listOf(DayOfWeek.MONDAY)),
                createCutscene(fridayId, "WEEKDAY", 2, daysOfWeek = listOf(DayOfWeek.FRIDAY)),
                createCutscene(
                    weekendBrunchId,
                    "WEEKDAY",
                    3,
                    daysOfWeek = listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
                    startHour = 9,
                    endHour = 14,
                ),
            ),
            pickRate = 20,
        ),
    )

    @Test
    fun `아침은 5시부터 11시 전까지 아침 묶음에서만 고른다`() {
        assertEquals(lateNightIds, getCandidateIds(hour = 4))
        assertEquals(morningIds, getCandidateIds(hour = 5))
        assertEquals(morningIds, getCandidateIds(hour = 10))
    }

    @Test
    fun `점심은 11시부터 15시 전까지 점심과 평소 묶음을 섞어 고른다`() {
        assertEquals(lunchIds + everydayIds, getCandidateIds(hour = 11))
        assertEquals(lunchIds + everydayIds, getCandidateIds(hour = 14))
    }

    @Test
    fun `맞는 시간대 묶음이 없는 15시부터 17시 전까지는 평소 묶음에서만 고른다`() {
        assertEquals(everydayIds, getCandidateIds(hour = 15))
        assertEquals(everydayIds, getCandidateIds(hour = 16))
    }

    @Test
    fun `저녁은 17시부터 21시 전까지 저녁과 평소 묶음을 섞어 고른다`() {
        assertEquals(dinnerIds + everydayIds, getCandidateIds(hour = 17))
        assertEquals(dinnerIds + everydayIds, getCandidateIds(hour = 20))
    }

    @Test
    fun `야식은 21시부터 자정을 넘겨 5시 전까지 야식 묶음에서만 고른다`() {
        listOf(21, 22, 23, 0, 1, 2, 3, 4).forEach { hour ->
            assertEquals(lateNightIds, getCandidateIds(hour), "hour=$hour")
        }
        val withoutMorning = bundles.filter { it.id != "MORNING" }
        assertEquals(everydayIds, getCandidateIds(hour = 5, bundles = withoutMorning))
    }

    @Test
    fun `희귀는 100번 중 10번 뽑는다`() {
        assertTrue(pickCutsceneId(12, DayOfWeek.WEDNESDAY, rareRoll = 0) in rareIds)
        assertTrue(pickCutsceneId(12, DayOfWeek.WEDNESDAY, rareRoll = 9) in rareIds)
        assertTrue(pickCutsceneId(12, DayOfWeek.WEDNESDAY, rareRoll = 10) in lunchIds + everydayIds)
    }

    @Test
    fun `희귀가 뽑히면 요일 컷신이 나올 수 있는 때에도 희귀 묶음에서 고른다`() {
        assertEquals(rareIds, getCandidateIds(12, DayOfWeek.MONDAY, rareRoll = 9, weekdayRoll = 0))
    }

    @Test
    fun `희귀가 아니면 요일 컷신을 100번 중 20번 뽑는다`() {
        assertEquals(mondayId, pickCutsceneId(12, DayOfWeek.MONDAY, weekdayRoll = 0))
        assertEquals(mondayId, pickCutsceneId(12, DayOfWeek.MONDAY, weekdayRoll = 19))
        assertTrue(pickCutsceneId(12, DayOfWeek.MONDAY, weekdayRoll = 20) in lunchIds + everydayIds)
    }

    @Test
    fun `월요일과 금요일 컷신은 그 요일 하루 내내 나온다`() {
        (0..23).forEach { hour ->
            assertEquals(listOf(mondayId), getCandidateIds(hour, DayOfWeek.MONDAY, weekdayRoll = 19), "hour=$hour")
            assertEquals(listOf(fridayId), getCandidateIds(hour, DayOfWeek.FRIDAY, weekdayRoll = 19), "hour=$hour")
        }
    }

    @Test
    fun `주말 브런치 컷신은 토요일과 일요일 9시부터 14시 전까지만 나온다`() {
        listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY).forEach { dayOfWeek ->
            assertEquals(morningIds, getCandidateIds(8, dayOfWeek, weekdayRoll = 0))
            assertEquals(listOf(weekendBrunchId), getCandidateIds(9, dayOfWeek, weekdayRoll = 0))
            assertEquals(listOf(weekendBrunchId), getCandidateIds(13, dayOfWeek, weekdayRoll = 0))
            assertEquals(lunchIds + everydayIds, getCandidateIds(14, dayOfWeek, weekdayRoll = 0))
        }
    }

    @Test
    fun `나올 요일 컷신이 없으면 요일 확률을 굴리지 않는다`() {
        listOf(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY).forEach { dayOfWeek ->
            val random = FixedRandom(rolls = listOf(99, 0))

            pickCutscene(bundles, hour = 12, dayOfWeek, random)

            assertEquals(1, random.rollCount, "dayOfWeek=$dayOfWeek")
        }
    }

    @Test
    fun `평소 묶음이 없거나 둘이면 오류가 난다`() {
        val withoutEveryday = bundles.filter { it.id != "EVERYDAY" }
        val withTwoEverydays = bundles + createBundle("EVERYDAY_2", 8, createCutscenes("EVERYDAY_2", listOf(60L)))

        listOf(withoutEveryday, withTwoEverydays).forEach { invalidBundles ->
            assertFailsWith<IllegalStateException> {
                pickCutscene(invalidBundles, hour = 8, DayOfWeek.WEDNESDAY, FixedRandom(rolls = listOf(99)))
            }
        }
    }

    @Test
    fun `시간대 묶음과 평소 묶음에서도 편의 요일과 시각 조건에 맞는 편만 고른다`() {
        val conditionalBundles = listOf(
            createBundle(
                "EVERYDAY",
                1,
                listOf(
                    createCutscene(1L, "EVERYDAY", 1),
                    createCutscene(2L, "EVERYDAY", 2, daysOfWeek = listOf(DayOfWeek.MONDAY)),
                    createCutscene(3L, "EVERYDAY", 3, startHour = 15, endHour = 16),
                ),
            ),
            createBundle(
                "LUNCH",
                2,
                listOf(
                    createCutscene(4L, "LUNCH", 1),
                    createCutscene(5L, "LUNCH", 2, daysOfWeek = listOf(DayOfWeek.MONDAY)),
                    createCutscene(6L, "LUNCH", 3, startHour = 11, endHour = 12),
                ),
                startHour = 11,
                endHour = 15,
                isEverydayMixed = true,
            ),
        )

        assertEquals(listOf(4L, 6L, 1L), getCandidateIds(11, DayOfWeek.WEDNESDAY, bundles = conditionalBundles))
        assertEquals(listOf(4L, 1L), getCandidateIds(12, DayOfWeek.WEDNESDAY, bundles = conditionalBundles))
        assertEquals(listOf(4L, 5L, 1L, 2L), getCandidateIds(12, DayOfWeek.MONDAY, bundles = conditionalBundles))
        assertEquals(listOf(1L, 3L), getCandidateIds(15, DayOfWeek.WEDNESDAY, bundles = conditionalBundles))
        assertEquals(listOf(1L, 2L), getCandidateIds(16, DayOfWeek.MONDAY, bundles = conditionalBundles))
    }

    @Test
    fun `조건에 맞는 편이 하나도 없으면 오류가 난다`() {
        val bundlesWithoutCandidate = listOf(
            createBundle("EVERYDAY", 1, createCutscenes("EVERYDAY", everydayIds)),
            createBundle(
                "MORNING",
                2,
                listOf(createCutscene(13L, "MORNING", 1, daysOfWeek = listOf(DayOfWeek.MONDAY))),
                startHour = 5,
                endHour = 11,
            ),
        )

        assertFailsWith<IllegalStateException> {
            pickCutscene(bundlesWithoutCandidate, hour = 8, DayOfWeek.WEDNESDAY, FixedRandom(rolls = emptyList()))
        }
    }

    private fun pickCutsceneId(
        hour: Int,
        dayOfWeek: DayOfWeek,
        rareRoll: Int = 99,
        weekdayRoll: Int = 99,
        index: Int = 0,
        bundles: List<CutsceneBundleResult> = this.bundles,
    ): Long = pickCutscene(bundles, hour, dayOfWeek, FixedRandom(listOf(rareRoll, weekdayRoll), index)).id

    private fun getCandidateIds(
        hour: Int,
        dayOfWeek: DayOfWeek = DayOfWeek.WEDNESDAY,
        rareRoll: Int = 99,
        weekdayRoll: Int = 99,
        bundles: List<CutsceneBundleResult> = this.bundles,
    ): List<Long> {
        val random = FixedRandom(listOf(rareRoll, weekdayRoll))
        pickCutscene(bundles, hour, dayOfWeek, random)
        return (0 until random.candidateCount).map { index ->
            pickCutsceneId(hour, dayOfWeek, rareRoll, weekdayRoll, index, bundles)
        }
    }

    private class FixedRandom(private val rolls: List<Int>, private val index: Int = 0) : Random() {
        var rollCount = 0
            private set
        var candidateCount = 0
            private set

        override fun nextBits(bitCount: Int): Int = error("nextInt(until)만 쓴다")

        override fun nextInt(until: Int): Int {
            if (until == 100) return rolls[rollCount++]
            candidateCount = until
            return index
        }
    }

    private fun createBundle(
        id: String,
        displayOrder: Int,
        cutscenes: List<Cutscene>,
        startHour: Int? = null,
        endHour: Int? = null,
        pickRate: Int? = null,
        isEverydayMixed: Boolean = false,
    ): CutsceneBundleResult = CutsceneBundle(
        id = id,
        displayOrder = displayOrder,
        name = id,
        startHour = startHour,
        endHour = endHour,
        pickRate = pickRate,
        isEverydayMixed = isEverydayMixed,
        rewardCoinQuantity = 300,
        lockedDescription = "",
        lockedDescriptionTranslations = emptyMap(),
    ).toCutsceneBundleResult(cutscenes)

    private fun createCutscenes(bundleId: String, ids: List<Long>): List<Cutscene> =
        ids.mapIndexed { index, id -> createCutscene(id, bundleId, displayOrder = index + 1) }

    private fun createCutscene(
        id: Long,
        bundleId: String,
        displayOrder: Int,
        daysOfWeek: List<DayOfWeek>? = null,
        startHour: Int? = null,
        endHour: Int? = null,
    ): Cutscene = Cutscene(
        id = id,
        bundleId = bundleId,
        displayOrder = displayOrder,
        name = "컷신 $id",
        nameTranslations = emptyMap(),
        daysOfWeek = daysOfWeek,
        startHour = startHour,
        endHour = endHour,
    )
}
