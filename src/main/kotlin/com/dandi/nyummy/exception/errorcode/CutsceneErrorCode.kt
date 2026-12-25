package com.dandi.nyummy.exception.errorcode

import org.springframework.http.HttpStatus

enum class CutsceneErrorCode(override val status: HttpStatus, override val code: String, override val message: String) :
    ErrorCode {
    CUTSCENE_NOT_FOUND(HttpStatus.NOT_FOUND, "api.cutscene.notFound", "요청한 cutsceneId가 데이터베이스에 존재하지 않습니다."),
    CUTSCENE_NOT_COLLECTED(HttpStatus.NOT_FOUND, "api.cutscene.notCollected", "아직 만나지 않은 컷신입니다."),
    BUNDLE_NOT_FOUND(HttpStatus.NOT_FOUND, "api.cutscene.bundleNotFound", "요청한 bundleId가 데이터베이스에 존재하지 않습니다."),
    BUNDLE_NOT_COMPLETED(HttpStatus.CONFLICT, "api.cutscene.bundleNotCompleted", "아직 다 모으지 않은 묶음입니다."),
    CUTSCENE_NOT_CLAIMABLE(HttpStatus.CONFLICT, "api.cutscene.notClaimable", "컷신을 받을 수 없는 식사입니다."),
}
