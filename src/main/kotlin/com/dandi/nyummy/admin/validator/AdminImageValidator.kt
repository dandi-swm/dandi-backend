package com.dandi.nyummy.admin.validator

import com.dandi.nyummy.admin.config.ConditionalOnAdminEnabled
import com.dandi.nyummy.admin.enum.AdminImagePurpose
import com.dandi.nyummy.exception.BusinessException
import com.dandi.nyummy.exception.errorcode.S3ErrorCode
import org.apache.tika.Tika
import org.springframework.stereotype.Component

/**
 * 어드민이 올리는 이미지 검증. 객체 키의 확장자가 용도마다 정해져 있어 그 형식만 받는다([AdminImagePurpose.contentType]).
 *
 * 브라우저가 보낸 Content-Type이나 파일 이름은 믿지 않고 실제 내용에서 형식을 감지한다
 * ([com.dandi.nyummy.image.service.ImageService.confirmUpload]와 같은 방식).
 */
@Component
@ConditionalOnAdminEnabled
class AdminImageValidator {

    private val tika = Tika()

    /**
     * @param bytes 업로드된 파일 내용
     * @param purpose 허용하는 형식과 최대 크기를 정하는 용도
     * @throws BusinessException [S3ErrorCode.FILE_SIZE_EXCEEDED] 비었거나 [AdminImagePurpose.maxFileSizeBytes]를 넘을 경우
     * @throws BusinessException [S3ErrorCode.UNSUPPORTED_CONTENT_TYPE] 실제 내용이 [AdminImagePurpose.contentType]이 아닐 경우
     */
    fun validateImage(bytes: ByteArray, purpose: AdminImagePurpose) {
        if (bytes.isEmpty() || bytes.size > purpose.maxFileSizeBytes) {
            throw BusinessException(S3ErrorCode.FILE_SIZE_EXCEEDED)
        }

        if (tika.detect(bytes) != purpose.contentType) {
            throw BusinessException(S3ErrorCode.UNSUPPORTED_CONTENT_TYPE)
        }
    }
}
