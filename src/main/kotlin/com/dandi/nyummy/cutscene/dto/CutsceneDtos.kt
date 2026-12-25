package com.dandi.nyummy.cutscene.dto

import java.time.DayOfWeek

/**
 * 묶음과 그 묶음의 컷신. 목록 캐시에 담는 값이다.
 *
 * @property cutscenes 묶음 안 순서([CutsceneResult.displayOrder])대로
 */
data class CutsceneBundleResult(
    val id: String,
    val displayOrder: Int,
    val startHour: Int?,
    val endHour: Int?,
    val pickRate: Int?,
    val isEverydayMixed: Boolean,
    val cutscenes: List<CutsceneResult>,
)

data class CutsceneResult(
    val id: Long,
    val bundleId: String,
    val displayOrder: Int,
    val daysOfWeek: List<DayOfWeek>?,
    val startHour: Int?,
    val endHour: Int?,
)
