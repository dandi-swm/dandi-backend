package com.dandi.nyummy.header

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class CommonHeaderMapperTest {

    private fun createCommonHeader(timezoneId: String?) = CommonHeader(
        appVersion = null,
        deviceModel = null,
        osVersion = null,
        language = null,
        region = null,
        timezoneId = timezoneId,
    )

    @Test
    fun `앱이 보낸 시간대를 그대로 쓴다`() {
        assertEquals(ZoneId.of("America/New_York"), createCommonHeader("America/New_York").toZoneId())
    }

    @Test
    fun `시간대가 없거나 비었거나 잘못됐으면 서울 시간대를 쓴다`() {
        listOf(null, "", " ", "Seoul", "Asia/Nowhere", "한국").forEach { timezoneId ->
            assertEquals(ZoneId.of("Asia/Seoul"), createCommonHeader(timezoneId).toZoneId(), "timezoneId=$timezoneId")
        }
    }
}
