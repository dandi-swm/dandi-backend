package com.dandi.nyummy.header

import jakarta.servlet.http.HttpServletRequest
import java.time.DateTimeException
import java.time.ZoneId

private val DEFAULT_ZONE: ZoneId = ZoneId.of("Asia/Seoul")

fun HttpServletRequest.toCommonHeader(): CommonHeader = CommonHeader(
    appVersion = getHeaderOrNull(CommonHeader.APP_VERSION),
    deviceModel = getHeaderOrNull(CommonHeader.DEVICE_MODEL),
    osVersion = getHeaderOrNull(CommonHeader.OS_VERSION),
    language = getHeaderOrNull(CommonHeader.LANGUAGE),
    region = getHeaderOrNull(CommonHeader.REGION),
    timezoneId = getHeaderOrNull(CommonHeader.TIMEZONE_ID),
)

/**
 * 앱이 보낸 `X-Timezone-Id`를 시각·요일·날짜를 구할 시간대로 바꾼다.
 *
 * @return 값이 없거나 비었거나 시간대로 읽을 수 없으면 Asia/Seoul. 헤더 때문에 요청이 실패하지 않게 예외를 던지지 않는다
 */
fun CommonHeader.toZoneId(): ZoneId {
    if (timezoneId.isNullOrBlank()) return DEFAULT_ZONE

    return try {
        ZoneId.of(timezoneId)
    } catch (_: DateTimeException) {
        DEFAULT_ZONE
    }
}

// 빈 문자열도 보내지 않은 것으로 본다.
private fun HttpServletRequest.getHeaderOrNull(name: String): String? = getHeader(name)?.takeIf { it.isNotBlank() }
