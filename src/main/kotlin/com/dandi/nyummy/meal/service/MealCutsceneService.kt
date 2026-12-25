package com.dandi.nyummy.meal.service

import com.dandi.nyummy.cutscene.dto.MealCutsceneResponse
import com.dandi.nyummy.cutscene.service.CutsceneService
import com.dandi.nyummy.exception.BusinessException
import com.dandi.nyummy.exception.errorcode.AuthErrorCode
import com.dandi.nyummy.exception.errorcode.CutsceneErrorCode
import com.dandi.nyummy.exception.errorcode.MealErrorCode
import com.dandi.nyummy.exception.errorcode.UserErrorCode
import com.dandi.nyummy.meal.repository.MealRepository
import com.dandi.nyummy.user.repository.ProfileRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.ZoneId

/**
 * 식사로 컷신을 받는다. 서버가 컷신을 뽑는 곳은 여기뿐이다.
 *
 * 음식 목록 저장과 다른 요청·다른 트랜잭션이라, 여기서 실패해도 식사 기록과 영양 계산은 그대로다.
 */
@Service
class MealCutsceneService(
    private val profileRepository: ProfileRepository,
    private val mealRepository: MealRepository,
    private val cutsceneService: CutsceneService,
) {
    /**
     * 식사 하나로 컷신을 한 번만 받는다. 이미 받은 식사면 상태와 상관없이 처음 받은 컷신을 다시 준다.
     *
     * 프로필 행을 첫 조회로 잠근다. 까닭은 [CutsceneService]에 있다.
     * 그다음 식사 행을 잠가 Worker의 계산 확정·실패와 서로의 값을 덮지 않게 한다. Worker는 프로필을 잠그지 않아 서로 기다리지 않는다.
     *
     * 분석 작업 행은 건드리지 않는다. 음식 목록을 고칠 때처럼 작업을 지우면 계산을 기다리는(WAITING) 식사의 계산이 끝나지 않는다.
     *
     * @param zone 컷신을 뽑을 시각과 요일을 구할 시간대. 이미 받은 식사에는 쓰지 않는다
     * @throws BusinessException [UserErrorCode.PROFILE_NOT_FOUND] 프로필이 없는 경우
     * @throws BusinessException [MealErrorCode.MEAL_NOT_FOUND] mealId에 해당하는 식사가 없거나, 삭제된 경우
     * @throws BusinessException [AuthErrorCode.FORBIDDEN] mealId에 해당하는 userId가 아닌 경우
     * @throws BusinessException [CutsceneErrorCode.CUTSCENE_NOT_CLAIMABLE] 컷신을 받을 수 없는 식사인 경우
     */
    @Transactional
    fun claimMealCutscene(userId: Long, mealId: Long, zone: ZoneId): MealCutsceneResponse {
        profileRepository.findProfileWithLockByUserId(userId)
            ?: throw BusinessException(UserErrorCode.PROFILE_NOT_FOUND)
        val meal = mealRepository.findMealWithLockById(mealId)?.takeIf { it.deletedAt == null }
            ?: throw BusinessException(MealErrorCode.MEAL_NOT_FOUND)
        meal.validateOwnership(userId)

        meal.cutsceneId?.let { return cutsceneService.getMealCutscene(userId, meal.id, it) }
        if (!meal.canClaimCutscene) throw BusinessException(CutsceneErrorCode.CUTSCENE_NOT_CLAIMABLE)

        val cutscene = cutsceneService.createMealCutscene(userId, meal.id, meal.createdAt, zone)
        meal.updateCutsceneId(cutscene.cutsceneId)
        return cutscene
    }
}
