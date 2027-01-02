package com.dandi.nyummy.cutscene.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

/**
 * 사용자가 만난 컷신. 사용자와 컷신마다 한 행이고 처음 만났을 때만 넣는다.
 *
 * @property firstMealId 처음 만난 식사. 식사를 지워도 기록은 남는다. 튜토리얼에서 만났으면 null(튜토리얼은 식사 기록을 만들지 않는다)
 * @property viewedAt 도감에서 상세를 처음 연 시각. null이면 NEW로 보인다
 */
@Entity
@Table(name = "user_cutscenes")
class UserCutscene(
    @Column(name = "user_id", nullable = false)
    val userId: Long,

    @Column(name = "cutscene_id", nullable = false)
    val cutsceneId: Long,

    @Column(name = "first_met_at", nullable = false)
    val firstMetAt: Instant,

    @Column(name = "first_meal_id")
    val firstMealId: Long?,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    val id: Long = 0L

    @Column(name = "viewed_at")
    var viewedAt: Instant? = null

    val isNew: Boolean
        get() = viewedAt == null

    /** 상세를 처음 연 시각을 남긴다. 이미 열었으면 처음 시각을 그대로 둔다. */
    fun updateViewedAt(now: Instant) {
        if (viewedAt == null) viewedAt = now
    }
}
