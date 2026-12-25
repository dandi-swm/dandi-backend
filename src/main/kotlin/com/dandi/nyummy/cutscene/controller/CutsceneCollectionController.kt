package com.dandi.nyummy.cutscene.controller

import com.dandi.nyummy.config.openapi.ApiErrorCodes
import com.dandi.nyummy.cutscene.dto.CutsceneBundleRewardResponse
import com.dandi.nyummy.cutscene.dto.CutsceneCollectionResponse
import com.dandi.nyummy.cutscene.service.CutsceneCollectionService
import com.dandi.nyummy.exception.errorcode.CommonErrorCode
import com.dandi.nyummy.exception.errorcode.CutsceneErrorCode
import com.dandi.nyummy.language.CurrentLanguage
import com.dandi.nyummy.language.enum.Language
import com.dandi.nyummy.security.AuthUser
import com.dandi.nyummy.security.CurrentUser
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "CutsceneCollection", description = "컷신 도감 조회 · 상세 열람 표시 · 묶음 보상 받기 API")
@RestController
@RequestMapping("/api/v1/cutscene-collection")
class CutsceneCollectionController(private val cutsceneCollectionService: CutsceneCollectionService) {

    @Operation(
        summary = "컷신 도감 조회",
        description = "못 만난 컷신까지 모든 묶음과 컷신을 준다. bundles는 묶음 순서, cutscenes는 묶음 순서 → 묶음 안 순서다. " +
            "name과 lockedDescription은 X-Language에 맞춘 문구다. " +
            "rewardStatus는 LOCKED(모으는 중)·CLAIMABLE(다 모음, 받기 전)·CLAIMED(받음)이고, " +
            "rewardCoinQuantity는 받은 묶음이면 받을 때 준 코인, 아니면 다 모으면 받을 코인이다. " +
            "isNew는 만났고 상세를 아직 열지 않은 컷신이고, hasNew는 그런 컷신이 하나라도 있는지다. 빈 도감도 200이다.",
    )
    @GetMapping
    fun getCutsceneCollection(
        @CurrentUser user: AuthUser,
        @CurrentLanguage language: Language,
    ): CutsceneCollectionResponse = cutsceneCollectionService.getCutsceneCollection(user.userId, language)

    @Operation(
        summary = "컷신 상세 열람 표시",
        description = "도감에서 컷신 상세를 열었다고 남겨 NEW를 끈다. 여러 번 불러도 같다.",
    )
    @ApiResponse(responseCode = "204", description = "열람 표시 성공")
    @ApiErrorCodes(cutscene = [CutsceneErrorCode.CUTSCENE_NOT_FOUND, CutsceneErrorCode.CUTSCENE_NOT_COLLECTED])
    @PostMapping("/cutscenes/{cutsceneId}/view")
    fun updateCutsceneViewedAt(
        @CurrentUser user: AuthUser,
        @Parameter(description = "컷신 id(숫자)") @PathVariable("cutsceneId") cutsceneId: Long,
    ): ResponseEntity<Void> {
        cutsceneCollectionService.updateCutsceneViewedAt(user.userId, cutsceneId)
        return ResponseEntity.noContent().build()
    }

    @Operation(
        summary = "컷신 묶음 보상 받기",
        description = "다 모은 묶음의 보상 코인을 받는다. 코인 내역에 도감 보상 한 줄이 생긴다. " +
            "이미 받았으면 코인을 다시 주지 않고 처음과 같은 coinQuantity·claimedAt과 지금 balance를 준다. " +
            "claimedAt은 초 단위다.",
    )
    @ApiErrorCodes(
        cutscene = [CutsceneErrorCode.BUNDLE_NOT_FOUND, CutsceneErrorCode.BUNDLE_NOT_COMPLETED],
        common = [CommonErrorCode.REQUEST_CONFLICT],
    )
    @PostMapping("/bundles/{bundleId}/reward")
    fun claimCutsceneBundleReward(
        @CurrentUser user: AuthUser,
        @Parameter(description = "묶음 id(EVERYDAY, RARE 등)") @PathVariable("bundleId") bundleId: String,
    ): CutsceneBundleRewardResponse = cutsceneCollectionService.claimCutsceneBundleReward(user.userId, bundleId)
}
