package com.dandi.nyummy.cutscene.service

import com.dandi.nyummy.cutscene.dto.CutsceneBundleResult
import com.dandi.nyummy.cutscene.dto.CutsceneResult
import com.dandi.nyummy.cutscene.entity.UserCutscene
import com.dandi.nyummy.cutscene.repository.UserCutsceneRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.springframework.test.util.ReflectionTestUtils
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CutsceneServiceTest {

    private val userId = 1L
    private val mealId = 10L
    private val now = Instant.parse("2026-12-30T00:00:00Z")
    private val seoul = ZoneId.of("Asia/Seoul")

    // 식사를 기록한 시각(recordedAt)은 서울 밤 10시(뉴욕 아침 8시), 컷신을 받은 시각(now)은 서울 아침 9시다.
    private val recordedAt = Instant.parse("2026-12-30T13:00:00Z")

    private val cutsceneBundleService = mockk<CutsceneBundleService>()
    private val userCutsceneRepository = mockk<UserCutsceneRepository>()
    private val random = mockk<Random>()

    private val cutsceneService = CutsceneService(
        cutsceneBundleService = cutsceneBundleService,
        userCutsceneRepository = userCutsceneRepository,
        clock = Clock.fixed(now.plusMillis(700), ZoneOffset.UTC),
        random = random,
    )

    private val userCutscenes = mutableListOf<UserCutscene>()

    init {
        every { cutsceneBundleService.getCutsceneBundles() } returns listOf(
            createBundle("EVERYDAY", 1, listOf(1L, 2L)),
            createBundle("MORNING", 2, listOf(13L, 14L), startHour = 5, endHour = 11),
            createBundle("LATE_NIGHT", 3, listOf(41L, 42L), startHour = 21, endHour = 5),
        )
        every { userCutsceneRepository.findAllByUserId(userId) } answers { userCutscenes.toList() }
        every { userCutsceneRepository.findByUserIdAndCutsceneId(userId, any()) } answers {
            userCutscenes.find { it.cutsceneId == secondArg<Long>() }
        }
        every { userCutsceneRepository.save(any()) } answers {
            firstArg<UserCutscene>().also { createUserCutscene(it) }
        }
        every { random.nextInt(any()) } returns 0
    }

    private fun createUserCutscene(userCutscene: UserCutscene) {
        ReflectionTestUtils.setField(userCutscene, "id", userCutscenes.size + 1L)
        userCutscenes += userCutscene
    }

    private fun givenCollected(vararg cutsceneIds: Long) {
        cutsceneIds.forEach { createUserCutscene(UserCutscene(userId, it, now, firstMealId = 9L)) }
    }

    @Test
    fun `받은 시각이 아니라 식사를 기록한 시각을 사용자 시간대로 바꿔 컷신을 뽑는다`() {
        assertEquals("LATE_NIGHT", cutsceneService.createMealCutscene(userId, mealId, recordedAt, seoul).bundleId)
        assertEquals(
            "MORNING",
            cutsceneService.createMealCutscene(userId, mealId, recordedAt, ZoneId.of("America/New_York")).bundleId,
        )
    }

    @Test
    fun `처음 만난 컷신이면 도감에 남기고 이번 것까지 센 수를 반환한다`() {
        givenCollected(1L)

        val response = cutsceneService.createMealCutscene(userId, mealId, recordedAt, seoul)

        assertEquals(41L, response.cutsceneId)
        assertTrue(response.isFirst)
        assertFalse(response.isBundleCompleted)
        assertEquals(1, response.bundleCollectedCount)
        assertEquals(2, response.bundleTotalCount)
        assertEquals(2, response.collectedCount)
        assertEquals(6, response.totalCount)
        val saved = userCutscenes.last()
        assertEquals(41L, saved.cutsceneId)
        assertEquals(mealId, saved.firstMealId)
        assertEquals(now, saved.firstMetAt)
    }

    @Test
    fun `이미 만난 컷신이면 도감에 다시 남기지 않고 isFirst가 false다`() {
        givenCollected(42L, 41L)

        val response = cutsceneService.createMealCutscene(userId, mealId, recordedAt, seoul)

        assertEquals(41L, response.cutsceneId)
        assertFalse(response.isFirst)
        assertFalse(response.isBundleCompleted)
        verify(exactly = 0) { userCutsceneRepository.save(any()) }
    }

    @Test
    fun `이번에 처음 만나 묶음을 다 모으면 isBundleCompleted가 true다`() {
        givenCollected(42L)

        val response = cutsceneService.createMealCutscene(userId, mealId, recordedAt, seoul)

        assertTrue(response.isBundleCompleted)
        assertEquals(2, response.bundleCollectedCount)
    }

    @Test
    fun `같은 식사로 다시 조회하면 그 뒤에 다른 컷신을 만났어도 처음 응답과 같다`() {
        val first = cutsceneService.createMealCutscene(userId, mealId, recordedAt, seoul)
        givenCollected(42L, 1L)

        assertEquals(first, cutsceneService.getMealCutscene(userId, mealId, first.cutsceneId))
        verify(exactly = 1) { userCutsceneRepository.save(any()) }
    }

    @Test
    fun `튜토리얼을 마치면 1번 컷신을 처음 만난 식사 없이 도감에 남긴다`() {
        cutsceneService.createTutorialUserCutscene(userId)

        val saved = userCutscenes.single()
        assertEquals(1L, saved.cutsceneId)
        assertEquals(now, saved.firstMetAt)
        assertNull(saved.firstMealId)
    }

    @Test
    fun `1번 컷신이 이미 도감에 있으면 튜토리얼에서 다시 남기지 않는다`() {
        givenCollected(1L)

        cutsceneService.createTutorialUserCutscene(userId)

        verify(exactly = 0) { userCutsceneRepository.save(any()) }
    }

    private fun createBundle(
        id: String,
        displayOrder: Int,
        cutsceneIds: List<Long>,
        startHour: Int? = null,
        endHour: Int? = null,
    ) = CutsceneBundleResult(
        id = id,
        displayOrder = displayOrder,
        startHour = startHour,
        endHour = endHour,
        pickRate = null,
        isEverydayMixed = false,
        rewardCoinQuantity = 300,
        lockedDescription = "",
        lockedDescriptionTranslations = emptyMap(),
        cutscenes = cutsceneIds.mapIndexed { index, cutsceneId ->
            CutsceneResult(
                id = cutsceneId,
                bundleId = id,
                displayOrder = index + 1,
                name = "컷신 $cutsceneId",
                nameTranslations = emptyMap(),
                daysOfWeek = null,
                startHour = null,
                endHour = null,
            )
        },
    )
}
