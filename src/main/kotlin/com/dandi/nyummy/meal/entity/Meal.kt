package com.dandi.nyummy.meal.entity

import com.dandi.nyummy.exception.BusinessException
import com.dandi.nyummy.exception.errorcode.AuthErrorCode
import com.dandi.nyummy.meal.dto.Nutrition
import com.dandi.nyummy.meal.dto.NutritionAnalysisResult
import com.dandi.nyummy.meal.enum.MealAnalysisVersion
import com.dandi.nyummy.meal.enum.MealInputCategory
import com.dandi.nyummy.meal.enum.MealStatus
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityListeners
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.annotation.CreatedDate
import org.springframework.data.annotation.LastModifiedDate
import org.springframework.data.jpa.domain.support.AuditingEntityListener
import java.time.Instant

@Entity
@EntityListeners(AuditingEntityListener::class)
@Table(name = "meals")
class Meal(

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    var status: MealStatus,

    @Column(name = "image_key", nullable = false, length = 512)
    val imageKey: String,

    @Column(name = "meal_at", nullable = false)
    val mealAt: Instant,

    @Column(name = "user_id", nullable = false)
    val userId: Long,

    // 어느 분석으로 만든 식사인지. null은 V1이다(v1 API로 만든 식사와 V0.55 전에 만든 식사).
    @Enumerated(EnumType.STRING)
    @Column(name = "analysis_version", length = 10)
    val analysisVersion: MealAnalysisVersion? = null,

    // 컷신을 받을 수 있는 식사로 기록했는지. v2 식사를 만들 때만 true다. v1 식사와 V0.66 전에 만든 식사는 false.
    @Column(name = "is_cutscene_eligible", nullable = false)
    val isCutsceneEligible: Boolean = false,
) {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    val id: Long = 0L

    @Column(name = "name", nullable = false, length = 100)
    var name: String = ""

    @Column(name = "carbs")
    var carbs: Int? = null

    @Column(name = "protein")
    var protein: Int? = null

    @Column(name = "fat")
    var fat: Int? = null

    @Column(name = "score")
    var score: Int? = null

    @Column(name = "calory")
    var calory: Int? = null

    @Column(name = "cat_comment", length = 255)
    var catComment: String? = null

    // 분석이 완료되어야 정해진다. 분석 전이거나 실패한 식사는 null.
    @Column(name = "icon_id")
    var iconId: Long? = null

    // 인식이 판정한 입력 유형. 다시 인식하면 바뀐다. v1 식사와 아직 인식하지 않은 식사는 null.
    @Enumerated(EnumType.STRING)
    @Column(name = "input_category", length = 30)
    var inputCategory: MealInputCategory? = null

    // 이 식사로 받은 컷신. 한 식사에 한 번만 받으므로 재분석해도 지우지 않는다. 받지 않았으면 null.
    @Column(name = "cutscene_id")
    var cutsceneId: Long? = null

    @CreatedDate
    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = Instant.now()

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now()

    @Column(name = "deleted_at")
    var deletedAt: Instant? = null

    /** 지금 컷신을 새로 받을 수 있는지. 상세 응답과 받기 API가 같이 쓴다. */
    val canClaimCutscene: Boolean
        get() = isCutsceneEligible && cutsceneId == null && status in MealStatus.CUTSCENE_CLAIMABLE_STATUSES

    fun updateAnalysisResult(analysisResult: NutritionAnalysisResult) {
        this.name = analysisResult.name
        this.iconId = analysisResult.iconId
        this.calory = analysisResult.nutrition.calory
        this.carbs = analysisResult.nutrition.carbs
        this.protein = analysisResult.nutrition.protein
        this.fat = analysisResult.nutrition.fat
        this.catComment = analysisResult.catComment
    }

    fun updateStatus(status: MealStatus) {
        this.status = status
    }

    fun updateName(name: String) {
        this.name = name
    }

    fun updateInputCategory(inputCategory: MealInputCategory) {
        this.inputCategory = inputCategory
    }

    fun updateNutrition(nutrition: Nutrition) {
        this.calory = nutrition.calory
        this.carbs = nutrition.carbs
        this.protein = nutrition.protein
        this.fat = nutrition.fat
    }

    /**
     * 식사 합계와 아이콘을 비운다. 음식 목록이 바뀌어 다시 계산해야 할 때 쓴다.
     * 계산이 끝나지 않은 식사는 영양이 없어야 하루 목록과 합계에 옛 값이 섞이지 않는다.
     * 대표 이름과 고양이 코멘트는 그대로 둔다.
     */
    fun resetNutrition() {
        this.calory = null
        this.carbs = null
        this.protein = null
        this.fat = null
        this.iconId = null
    }

    fun updateIconId(iconId: Long) {
        this.iconId = iconId
    }

    fun updateCatComment(catComment: String) {
        this.catComment = catComment
    }

    fun updateCutsceneId(cutsceneId: Long) {
        this.cutsceneId = cutsceneId
    }

    fun updateDeletedAt(deletedAt: Instant) {
        this.deletedAt = deletedAt
    }

    fun validateOwnership(requestUserId: Long) {
        if (userId != requestUserId) {
            throw BusinessException(AuthErrorCode.FORBIDDEN)
        }
    }

    companion object {
        /** v2 식사의 대표 이름 최대 길이. AI가 추천하는 이름과 v2 이름 수정에 쓴다. 컬럼은 100자이고 v1은 길이를 검사하지 않는다. */
        const val NAME_MAX_LENGTH = 20

        /** 고양이 코멘트 컬럼의 길이 */
        const val CAT_COMMENT_MAX_LENGTH = 255
    }
}
