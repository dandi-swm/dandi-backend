package com.dandi.nyummy.cutscene.mapper

import com.dandi.nyummy.cutscene.dto.CutsceneBundleResult
import com.dandi.nyummy.cutscene.dto.CutsceneResult
import com.dandi.nyummy.cutscene.entity.Cutscene
import com.dandi.nyummy.cutscene.entity.CutsceneBundle

fun CutsceneBundle.toCutsceneBundleResult(cutscenes: List<Cutscene>) = CutsceneBundleResult(
    id = id,
    displayOrder = displayOrder,
    startHour = startHour,
    endHour = endHour,
    pickRate = pickRate,
    isEverydayMixed = isEverydayMixed,
    cutscenes = cutscenes.sortedBy { it.displayOrder }.map { it.toCutsceneResult() },
)

fun Cutscene.toCutsceneResult() = CutsceneResult(
    id = id,
    bundleId = bundleId,
    displayOrder = displayOrder,
    daysOfWeek = daysOfWeek,
    startHour = startHour,
    endHour = endHour,
)
