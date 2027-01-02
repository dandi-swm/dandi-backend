package com.dandi.nyummy.cutscene.dto

import com.dandi.nyummy.cutscene.enum.CutsceneBundleRewardStatus
import java.time.DayOfWeek
import java.time.Instant

/**
 * 도감 조회 응답. 못 만난 컷신까지 모든 묶음과 컷신을 준다.
 *
 * @property hasNew 만났고 상세를 아직 열지 않은 컷신이 하나라도 있다
 * @property bundles 묶음 순서대로
 * @property cutscenes 묶음 순서 → 묶음 안 순서대로
 */
data class CutsceneCollectionResponse(
    val totalCount: Int,
    val collectedCount: Int,
    val hasNew: Boolean,
    val bundles: List<CutsceneCollectionBundleResponse>,
    val cutscenes: List<CutsceneCollectionCutsceneResponse>,
)

/**
 * @property isRare 희귀 묶음이다
 * @property rewardCoinQuantity 다 모으면 받을 코인. 이미 받은 묶음은 받을 때 준 코인
 * @property lockedDescription 못 만난 칸에 보여 줄 안내 글(요청 언어)
 */
data class CutsceneCollectionBundleResponse(
    val bundleId: String,
    val displayOrder: Int,
    val isRare: Boolean,
    val totalCount: Int,
    val collectedCount: Int,
    val rewardCoinQuantity: Int,
    val rewardStatus: CutsceneBundleRewardStatus,
    val hasNew: Boolean,
    val lockedDescription: String,
)

/**
 * @property name 요청 언어의 이름
 * @property firstMetAt 처음 만난 시각. 못 만났으면 null
 * @property isNew 만났고 상세를 아직 열지 않았다
 */
data class CutsceneCollectionCutsceneResponse(
    val cutsceneId: Long,
    val bundleId: String,
    val displayOrder: Int,
    val name: String,
    val isCollected: Boolean,
    val firstMetAt: Instant?,
    val isNew: Boolean,
)

/**
 * 묶음 보상 받기 응답. 이미 받은 묶음이면 처음 받을 때의 [coinQuantity]·[claimedAt]과 지금 [balance]를 준다.
 */
data class CutsceneBundleRewardResponse(
    val bundleId: String,
    val coinQuantity: Int,
    val balance: Int,
    val claimedAt: Instant,
)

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
    val rewardCoinQuantity: Int,
    val lockedDescription: String,
    val lockedDescriptionTranslations: Map<String, String>,
    val cutscenes: List<CutsceneResult>,
)

data class CutsceneResult(
    val id: Long,
    val bundleId: String,
    val displayOrder: Int,
    val name: String,
    val nameTranslations: Map<String, String>,
    val daysOfWeek: List<DayOfWeek>?,
    val startHour: Int?,
    val endHour: Int?,
)
