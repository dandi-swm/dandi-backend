package com.dandi.nyummy.cutscene.mapper

import com.dandi.nyummy.cutscene.dto.CutsceneBundleResult
import com.dandi.nyummy.cutscene.dto.CutsceneBundleRewardResponse
import com.dandi.nyummy.cutscene.dto.CutsceneCollectionBundleResponse
import com.dandi.nyummy.cutscene.dto.CutsceneCollectionCutsceneResponse
import com.dandi.nyummy.cutscene.dto.CutsceneResult
import com.dandi.nyummy.cutscene.entity.Cutscene
import com.dandi.nyummy.cutscene.entity.CutsceneBundle
import com.dandi.nyummy.cutscene.entity.CutsceneBundleReward
import com.dandi.nyummy.cutscene.entity.UserCutscene
import com.dandi.nyummy.cutscene.enum.CutsceneBundleRewardStatus
import com.dandi.nyummy.language.enum.Language
import com.dandi.nyummy.language.pickTranslation

private const val RARE_BUNDLE_ID = "RARE"

fun CutsceneBundle.toCutsceneBundleResult(cutscenes: List<Cutscene>) = CutsceneBundleResult(
    id = id,
    displayOrder = displayOrder,
    startHour = startHour,
    endHour = endHour,
    pickRate = pickRate,
    isEverydayMixed = isEverydayMixed,
    rewardCoinQuantity = rewardCoinQuantity,
    lockedDescription = lockedDescription,
    lockedDescriptionTranslations = lockedDescriptionTranslations,
    cutscenes = cutscenes.sortedBy { it.displayOrder }.map { it.toCutsceneResult() },
)

fun Cutscene.toCutsceneResult() = CutsceneResult(
    id = id,
    bundleId = bundleId,
    displayOrder = displayOrder,
    name = name,
    nameTranslations = nameTranslations,
    daysOfWeek = daysOfWeek,
    startHour = startHour,
    endHour = endHour,
)

/** @param userCutscene 이 컷신을 만난 기록. 못 만났으면 null */
fun CutsceneResult.toCutsceneCollectionCutsceneResponse(userCutscene: UserCutscene?, language: Language) =
    CutsceneCollectionCutsceneResponse(
        cutsceneId = id,
        bundleId = bundleId,
        displayOrder = displayOrder,
        name = nameTranslations.pickTranslation(language, name),
        isCollected = userCutscene != null,
        firstMetAt = userCutscene?.firstMetAt,
        isNew = userCutscene?.isNew ?: false,
    )

/**
 * @param cutsceneResponses 이 묶음의 모든 컷신
 * @param reward 이 묶음의 보상을 받은 기록. 받지 않았으면 null
 */
fun CutsceneBundleResult.toCutsceneCollectionBundleResponse(
    cutsceneResponses: List<CutsceneCollectionCutsceneResponse>,
    reward: CutsceneBundleReward?,
    language: Language,
): CutsceneCollectionBundleResponse {
    val collectedCount = cutsceneResponses.count { it.isCollected }
    return CutsceneCollectionBundleResponse(
        bundleId = id,
        displayOrder = displayOrder,
        isRare = id == RARE_BUNDLE_ID,
        totalCount = cutsceneResponses.size,
        collectedCount = collectedCount,
        rewardCoinQuantity = reward?.coinQuantity ?: rewardCoinQuantity,
        rewardStatus = when {
            reward != null -> CutsceneBundleRewardStatus.CLAIMED
            collectedCount == cutsceneResponses.size -> CutsceneBundleRewardStatus.CLAIMABLE
            else -> CutsceneBundleRewardStatus.LOCKED
        },
        hasNew = cutsceneResponses.any { it.isNew },
        lockedDescription = lockedDescriptionTranslations.pickTranslation(language, lockedDescription),
    )
}

fun CutsceneBundleReward.toCutsceneBundleRewardResponse(balance: Int) = CutsceneBundleRewardResponse(
    bundleId = bundleId,
    coinQuantity = coinQuantity,
    balance = balance,
    claimedAt = claimedAt,
)
