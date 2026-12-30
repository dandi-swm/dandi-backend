package com.dandi.nyummy.cutscene.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes

/**
 * 컷신 묶음과 그 묶음을 뽑는 조건. 행은 마이그레이션으로만 넣는다.
 *
 * 시각은 사용자 시간대의 시(0~23)이고 [[startHour], [endHour]) 반개구간이다. [endHour]가 [startHour]보다 작으면 자정을 넘는다.
 *
 * @property id 묶음 id(`EVERYDAY`, `RARE` 등). 앱과 주고받는 값이다
 * @property name 관리용 한국어 이름
 * @property pickRate 시간대 묶음보다 먼저 이 확률(0~100)로 뽑는다(희귀 10, 요일 20).
 *   평소, 아침, 점심, 저녁, 야식은 확률을 따지지 않아 null이다.
 *   확률 묶음이 뽑히지 않으면 식사를 기록한 시각으로 묶음을 정한다(예: 아침 8시는 아침, 맞는 시간대가 없으면 평소).
 * @property isEverydayMixed 이 시간대에 기본 묶음과 섞어 고른다
 * @property rewardCoinQuantity 묶음을 다 모으면 주는 코인
 * @property lockedDescription 아직 못 만난 칸에 보여 줄 한국어(원본 언어) 안내 글
 * @property lockedDescriptionTranslations [lockedDescription]의 번역. 키는 언어 코드이고 원본(한국어)은 넣지 않는다
 */
@Entity
@Table(name = "cutscene_bundles")
class CutsceneBundle(
    @Id
    @Column(name = "id", nullable = false, length = 20)
    val id: String,

    @Column(name = "display_order", nullable = false)
    val displayOrder: Int,

    @Column(name = "name", nullable = false, length = 30)
    val name: String,

    @Column(name = "start_hour")
    val startHour: Int?,

    @Column(name = "end_hour")
    val endHour: Int?,

    @Column(name = "pick_rate")
    val pickRate: Int?,

    @Column(name = "is_everyday_mixed", nullable = false)
    val isEverydayMixed: Boolean,

    @Column(name = "reward_coin_quantity", nullable = false)
    val rewardCoinQuantity: Int,

    @Column(name = "locked_description", nullable = false, length = 200)
    val lockedDescription: String,

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "locked_description_translations", nullable = false)
    val lockedDescriptionTranslations: Map<String, String>,
)
