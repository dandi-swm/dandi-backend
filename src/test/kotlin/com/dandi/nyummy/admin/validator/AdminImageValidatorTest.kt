package com.dandi.nyummy.admin.validator

import com.dandi.nyummy.admin.enum.AdminImagePurpose
import com.dandi.nyummy.exception.BusinessException
import com.dandi.nyummy.exception.errorcode.ErrorCode
import com.dandi.nyummy.exception.errorcode.S3ErrorCode
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AdminImageValidatorTest {

    private val adminImageValidator = AdminImageValidator()

    private val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(16)
    private val webpBytes = "RIFF".toByteArray() + byteArrayOf(16, 0, 0, 0) + "WEBPVP8L".toByteArray() + ByteArray(8)

    private fun assertBusinessException(expected: ErrorCode, block: () -> Unit) {
        val exception = assertFailsWith<BusinessException>(block = block)
        assertEquals(expected, exception.errorCode)
    }

    @Test
    fun `마이룸 아이템과 상점 배너는 WebP만 받는다`() {
        listOf(AdminImagePurpose.ROOM_ITEM, AdminImagePurpose.SHOP_BANNER).forEach { purpose ->
            adminImageValidator.validateImage(webpBytes, purpose)
            assertBusinessException(S3ErrorCode.UNSUPPORTED_CONTENT_TYPE) {
                adminImageValidator.validateImage(pngBytes, purpose)
            }
        }
    }

    @Test
    fun `음식 아이콘은 PNG만 받는다`() {
        adminImageValidator.validateImage(pngBytes, AdminImagePurpose.ICON)
        assertBusinessException(S3ErrorCode.UNSUPPORTED_CONTENT_TYPE) {
            adminImageValidator.validateImage(webpBytes, AdminImagePurpose.ICON)
        }
    }

    @Test
    fun `비었거나 용도의 최대 크기를 넘으면 거부한다`() {
        val oversizedBytes = webpBytes + ByteArray(AdminImagePurpose.ROOM_ITEM.maxFileSizeBytes.toInt())

        listOf(ByteArray(0), oversizedBytes).forEach { bytes ->
            assertBusinessException(S3ErrorCode.FILE_SIZE_EXCEEDED) {
                adminImageValidator.validateImage(bytes, AdminImagePurpose.ROOM_ITEM)
            }
        }
    }
}
