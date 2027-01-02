package com.dandi.nyummy.cutscene.service

import com.dandi.nyummy.cutscene.calculator.pickCutscene
import com.dandi.nyummy.cutscene.dto.MealCutsceneResponse
import com.dandi.nyummy.cutscene.entity.UserCutscene
import com.dandi.nyummy.cutscene.repository.UserCutsceneRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/**
 * 식사로 받을 컷신을 뽑고, 만난 컷신을 도감에 남긴다.
 *
 * 도감에 넣는 함수([createMealCutscene], [createTutorialUserCutscene])는 호출하는 쪽이 그 트랜잭션의 첫 조회로 프로필 행을 잠가야 한다.
 * 그래야 같은 사용자의 요청이 줄을 서고, 잠금 뒤의 일반 조회가 앞 요청이 남긴 컷신까지 본다.
 * 잠그지 않으면 동시에 같은 컷신을 만난 요청 하나가 유니크 키 위반으로 실패하고, 진행 수가 어긋날 수 있다.
 *
 * INSERT IGNORE나 잠금 읽기로 바꾸지 않는다. 둘 다 이 사용자 밖의 구간까지 잠가 커밋할 때까지 다른 사용자의 요청을 막는다.
 */
@Service
class CutsceneService(
    private val cutsceneBundleService: CutsceneBundleService,
    private val userCutsceneRepository: UserCutsceneRepository,
    private val clock: Clock,
    private val random: Random,
) {
    companion object {
        /** 튜토리얼을 마치면 도감에 남기는 기본 컷신. */
        const val TUTORIAL_CUTSCENE_ID = 1L
    }

    /**
     * 식사로 받을 컷신을 뽑고, 처음 만난 컷신이면 도감에 남긴다.
     *
     * 시각과 요일은 받은 때가 아니라 [recordedAt]을 [zone]의 시각으로 바꿔 구한다. 아침에 기록한 식사는 밤에 받아도 아침 규칙이다.
     *
     * @param recordedAt 식사를 기록한 시각
     * @param zone 시각과 요일을 구할 시간대
     * @return 컷신과 이번 것까지 포함한 진행 수
     * @throws IllegalStateException 목록 데이터가 틀려 뽑지 못한 경우
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun createMealCutscene(userId: Long, mealId: Long, recordedAt: Instant, zone: ZoneId): MealCutsceneResponse {
        val zonedRecordedAt = recordedAt.atZone(zone)
        val cutscene = pickCutscene(
            cutsceneBundleService.getCutsceneBundles(),
            zonedRecordedAt.hour,
            zonedRecordedAt.dayOfWeek,
            random,
        )

        val userCutscenes = userCutsceneRepository.findAllByUserId(userId)
        if (userCutscenes.any { it.cutsceneId == cutscene.id }) {
            return createMealCutsceneResponse(mealId, cutscene.id, userCutscenes)
        }
        val userCutscene = createUserCutscene(userId, cutscene.id, mealId)
        return createMealCutsceneResponse(mealId, cutscene.id, userCutscenes + userCutscene)
    }

    /**
     * 식사로 이미 받은 컷신을 다시 준다. 뽑거나 저장하지 않는다.
     */
    fun getMealCutscene(userId: Long, mealId: Long, cutsceneId: Long): MealCutsceneResponse =
        createMealCutsceneResponse(mealId, cutsceneId, userCutsceneRepository.findAllByUserId(userId))

    /**
     * 튜토리얼의 기본 컷신을 도감에 남긴다. 이미 있으면 그대로 둔다.
     *
     * 새 앱은 튜토리얼에서 항상 1번을 재생한다. 옛 앱은 다른 컷신을 재생할 수 있지만 도감 화면이 없어 가르지 않는다.
     * 튜토리얼은 meals 행이 없어 처음 만난 식사는 null이다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun createTutorialUserCutscene(userId: Long) {
        if (userCutsceneRepository.findByUserIdAndCutsceneId(userId, TUTORIAL_CUTSCENE_ID) != null) return

        createUserCutscene(userId, TUTORIAL_CUTSCENE_ID, firstMealId = null)
    }

    /**
     * 처음 만난 시각은 컬럼(TIMESTAMP)에 맞춰 초 단위로 자른다. 자르지 않으면 MySQL이 반올림해 실제보다 늦은 시각이 남을 수 있다.
     */
    private fun createUserCutscene(userId: Long, cutsceneId: Long, firstMealId: Long?): UserCutscene =
        userCutsceneRepository.save(
            UserCutscene(
                userId,
                cutsceneId,
                firstMetAt = Instant.now(clock).truncatedTo(ChronoUnit.SECONDS),
                firstMealId = firstMealId,
            ),
        )

    /**
     * 처음 받을 때와 다시 줄 때 같은 방법으로 응답을 만든다.
     *
     * 이 식사로 처음 만난 컷신이면 진행 수를 그때까지 만난 것만 센다. 한 사용자의 도감 저장은 프로필 잠금으로 줄을 서므로
     * [UserCutscene.id] 순서가 만난 순서다. 이미 가진 컷신이었으면 그때의 수를 알 수 없어 지금 수를 준다.
     */
    private fun createMealCutsceneResponse(
        mealId: Long,
        cutsceneId: Long,
        userCutscenes: List<UserCutscene>,
    ): MealCutsceneResponse {
        val firstMet = userCutscenes.find { it.cutsceneId == cutsceneId && it.firstMealId == mealId }
        val collectedIds = userCutscenes
            .filter { firstMet == null || it.id <= firstMet.id }
            .map { it.cutsceneId }
            .toSet()
        val bundles = cutsceneBundleService.getCutsceneBundles()
        val cutscenes = bundles.flatMap { it.cutscenes }
        val bundle = bundles.single { it.cutscenes.any { cutscene -> cutscene.id == cutsceneId } }
        val bundleCollectedCount = bundle.cutscenes.count { it.id in collectedIds }

        return MealCutsceneResponse(
            cutsceneId = cutsceneId,
            bundleId = bundle.id,
            isFirst = firstMet != null,
            isBundleCompleted = firstMet != null && bundleCollectedCount == bundle.cutscenes.size,
            bundleCollectedCount = bundleCollectedCount,
            bundleTotalCount = bundle.cutscenes.size,
            collectedCount = cutscenes.count { it.id in collectedIds },
            totalCount = cutscenes.size,
        )
    }
}
