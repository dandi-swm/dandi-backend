package com.dandi.nyummy.cutscene.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.DayOfWeek

/**
 * 컷신 한 편. 행은 마이그레이션으로만 넣는다.
 *
 * [id]는 앱 안의 그림과 CDN 경로(`cutscenes/{id}/`)를 맞추는 키라 한 번 정하면 바꾸지 않는다.
 *
 * @property bundleId 속한 묶음([CutsceneBundle.id])
 * @property displayOrder 묶음 안의 순서
 * @property name 앱에 보여 줄 한국어(원본 언어) 이름
 * @property nameTranslations [name]의 번역. 키는 언어 코드이고 원본(한국어)은 넣지 않는다
 * @property daysOfWeek 이 편만 나오는 요일. null이면 요일을 가리지 않는다
 * @property startHour 이 편만 나오는 시각의 시작(Asia/Seoul의 시). null이면 시각을 가리지 않는다
 * @property endHour 이 편만 나오는 시각의 끝(포함하지 않음)
 */
@Entity
@Table(name = "cutscenes")
class Cutscene(
    @Id
    @Column(name = "id", nullable = false)
    val id: Long,

    @Column(name = "bundle_id", nullable = false, length = 20)
    val bundleId: String,

    @Column(name = "display_order", nullable = false)
    val displayOrder: Int,

    @Column(name = "name", nullable = false, length = 30)
    val name: String,

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "name_translations", nullable = false)
    val nameTranslations: Map<String, String>,

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "days_of_week")
    val daysOfWeek: List<DayOfWeek>?,

    @Column(name = "start_hour")
    val startHour: Int?,

    @Column(name = "end_hour")
    val endHour: Int?,
)
