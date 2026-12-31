package com.dandi.nyummy.admin.service

import com.dandi.nyummy.admin.config.AdminProperties
import com.dandi.nyummy.admin.config.ConditionalOnAdminEnabled
import com.dandi.nyummy.admin.dto.AdminIconResponse
import com.dandi.nyummy.admin.dto.AdminIconsResponse
import com.dandi.nyummy.admin.dto.UpdateIconNameRequest
import com.dandi.nyummy.admin.enum.AdminImagePurpose
import com.dandi.nyummy.admin.mapper.toAdminIconResponse
import com.dandi.nyummy.admin.validator.AdminImageValidator
import com.dandi.nyummy.exception.BusinessException
import com.dandi.nyummy.exception.errorcode.AdminErrorCode
import com.dandi.nyummy.exception.errorcode.CdnErrorCode
import com.dandi.nyummy.exception.errorcode.S3ErrorCode
import com.dandi.nyummy.infra.cdn.CdnClient
import com.dandi.nyummy.infra.storage.s3.S3StorageClient
import com.dandi.nyummy.meal.repository.IconRepository
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import org.springframework.data.domain.Sort
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.multipart.MultipartFile

/**
 * 어드민의 음식 아이콘 관리.
 *
 * 이미지는 `icons/{iconId}.png`에 두고, 앱은 CDN 주소에 이 경로를 붙여 URL을 조립한다.
 * 어드민 미리보기도 같은 규칙으로 만들어 어드민에서 보이는 그림이 앱에서 보이는 그림과 같게 한다.
 */
@Service
@ConditionalOnAdminEnabled
class AdminIconService(
    private val iconRepository: IconRepository,
    private val adminIconTransactionService: AdminIconTransactionService,
    private val adminImageValidator: AdminImageValidator,
    private val s3StorageClient: S3StorageClient,
    private val cdnClient: CdnClient,
    private val adminProperties: AdminProperties,
) {

    companion object {
        private val logger = LoggerFactory.getLogger(AdminIconService::class.java)

        private val IMAGE_PURPOSE = AdminImagePurpose.ICON
    }

    /**
     * 음식 아이콘 전체를 id 순서로 조회한다.
     *
     * Gemini 프롬프트용 [com.dandi.nyummy.meal.service.IconService.getIcons]는 캐시를 거치므로 쓰지 않는다.
     * 어드민에서는 방금 만든 음식 아이콘도 바로 보여야 한다.
     */
    @Transactional(readOnly = true)
    fun getIcons(): AdminIconsResponse = AdminIconsResponse(
        icons = iconRepository.findAll(Sort.by(Sort.Direction.ASC, "id"))
            .map { it.toAdminIconResponse(createImageUrl(it.id)) },
    )

    /**
     * 음식 아이콘 행을 만들고 이미지를 `icons/{iconId}.png`에 올린다.
     *
     * 행을 먼저 만들어 id를 받아야 객체 키가 정해진다. 업로드가 실패하면 만든 행을 지워 이미지 없는 음식 아이콘이
     * 남지 않게 한다. 새 키라 CDN 무효화는 필요 없다(첫 요청 때 CloudFront가 S3에서 가져간다).
     *
     * Gemini 프롬프트에는 [com.dandi.nyummy.meal.service.IconService]의 캐시가 만료된 뒤(최대 1시간) 들어간다.
     *
     * @param name 음식 아이콘 이름. 앞뒤 공백을 다듬어 저장하고 중복도 다듬은 값으로 검사한다
     * @throws BusinessException [S3ErrorCode.FILE_SIZE_EXCEEDED] 비었거나 512KB를 넘을 경우
     * @throws BusinessException [S3ErrorCode.UNSUPPORTED_CONTENT_TYPE] PNG가 아닐 경우
     * @throws BusinessException [AdminErrorCode.DUPLICATE_ICON_NAME] 같은 이름이 이미 있을 경우
     * @throws BusinessException [S3ErrorCode.OBJECT_UPLOAD_FAILED] S3 업로드에 실패한 경우
     */
    fun createIcon(name: String, image: MultipartFile): AdminIconResponse {
        val bytes = image.bytes
        adminImageValidator.validateImage(bytes, IMAGE_PURPOSE)

        val icon = adminIconTransactionService.createIcon(name.trim(), ::createImageUrl)

        try {
            runBlocking {
                s3StorageClient.uploadObject(
                    IMAGE_PURPOSE.createObjectKey(icon.id),
                    bytes,
                    IMAGE_PURPOSE.contentType,
                    AdminImagePurpose.CACHE_CONTROL,
                )
            }
        } catch (e: Exception) {
            deleteIconAfterUploadFailure(icon.id)
            throw e
        }

        return icon.toAdminIconResponse(icon.imageUrl)
    }

    /**
     * 음식 아이콘 이름을 바꾼다. id·이미지·`image_url`은 그대로라 지난 식사에는 영향이 없다
     * (식사는 icon_id로 가리키고 음식 이름은 meals.name에 따로 있다).
     *
     * Gemini 프롬프트에는 [com.dandi.nyummy.meal.service.IconService]의 캐시가 만료된 뒤(최대 1시간) 반영된다.
     *
     * @throws BusinessException [AdminErrorCode.ICON_NOT_FOUND] 음식 아이콘이 없을 경우
     * @throws BusinessException [AdminErrorCode.DUPLICATE_ICON_NAME] 다른 음식 아이콘이 같은 이름을 쓸 경우.
     *   자기 이름 그대로는 허용한다
     */
    @Transactional
    fun updateIconName(iconId: Long, request: UpdateIconNameRequest): AdminIconResponse {
        val icon = iconRepository.findByIdOrNull(iconId)
            ?: throw BusinessException(AdminErrorCode.ICON_NOT_FOUND)

        val name = request.name.trim()
        if (iconRepository.existsByNameAndIdNot(name, iconId)) {
            throw BusinessException(AdminErrorCode.DUPLICATE_ICON_NAME)
        }

        icon.updateName(name)

        return icon.toAdminIconResponse(createImageUrl(icon.id))
    }

    /**
     * 음식 아이콘 이미지를 바꾼다. 같은 키(`icons/{iconId}.png`)에 덮어쓰고 CDN 캐시를 버린다.
     *
     * DB는 바뀌지 않는다(`image_url`도 같은 주소). 옛 이미지는 버킷 버전 관리로 이전 버전에 남는다.
     * CDN은 무효화가 엣지에 반영되면(보통 수 초~수 분) 새 이미지를 내려주지만, 이미 받아 둔 기기는
     * Cache-Control max-age(1시간)가 지나야 다시 받는다.
     *
     * 무효화가 실패하면 S3는 이미 바뀐 상태다. 같은 파일로 다시 부르면 덮어쓰기와 무효화를 다시 하므로 안전하다.
     *
     * @throws BusinessException [AdminErrorCode.ICON_NOT_FOUND] 음식 아이콘이 없을 경우
     * @throws BusinessException [S3ErrorCode.FILE_SIZE_EXCEEDED] 비었거나 512KB를 넘을 경우
     * @throws BusinessException [S3ErrorCode.UNSUPPORTED_CONTENT_TYPE] PNG가 아닐 경우
     * @throws BusinessException [S3ErrorCode.OBJECT_UPLOAD_FAILED] S3 업로드에 실패한 경우(아무것도 바뀌지 않음)
     * @throws BusinessException [CdnErrorCode.INVALIDATION_FAILED] CDN 무효화에 실패한 경우(S3는 바뀜)
     */
    fun updateIconImage(iconId: Long, image: MultipartFile): AdminIconResponse {
        val icon = iconRepository.findByIdOrNull(iconId)
            ?: throw BusinessException(AdminErrorCode.ICON_NOT_FOUND)

        val bytes = image.bytes
        adminImageValidator.validateImage(bytes, IMAGE_PURPOSE)

        val objectKey = IMAGE_PURPOSE.createObjectKey(iconId)
        runBlocking {
            s3StorageClient.uploadObject(
                objectKey,
                bytes,
                IMAGE_PURPOSE.contentType,
                AdminImagePurpose.CACHE_CONTROL,
            )
            cdnClient.createInvalidation(listOf("/$objectKey"))
        }

        return icon.toAdminIconResponse(createImageUrl(iconId))
    }

    // 보상 삭제까지 실패하면 업로드 실패를 그대로 알리고 남은 행은 로그로 남긴다. 아무도 참조하지 않는 행이다.
    private fun deleteIconAfterUploadFailure(iconId: Long) {
        try {
            adminIconTransactionService.deleteIcon(iconId)
        } catch (e: Exception) {
            logger.error("이미지 업로드에 실패한 음식 아이콘 행을 지우지 못했습니다: iconId={}", iconId, e)
        }
    }

    private fun createImageUrl(iconId: Long): String = IMAGE_PURPOSE.createImageUrl(adminProperties.cdnBaseUrl, iconId)
}
