package com.dandi.nyummy.e2e.cutscene

import com.dandi.nyummy.e2e.support.RequestSpecs
import io.restassured.module.kotlin.extensions.Extract
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import io.restassured.path.json.JsonPath
import org.hamcrest.Matchers.equalTo
import org.hamcrest.Matchers.everyItem
import org.hamcrest.Matchers.hasItems
import org.hamcrest.Matchers.oneOf
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

// 고정 계정의 도감에는 다른 테스트가 받은 컷신이 있을 수 있어, 모은 수를 정해 두지 않고 응답 안의 값끼리 맞는지 확인한다.
class CutsceneCollectionE2eTest {

    @Test
    fun `도감을 조회하면 못 만난 컷신까지 모든 묶음과 컷신이 온다`() {
        val collection = getCutsceneCollection()

        val bundles = collection.getList<Map<String, Any?>>("bundles")
        val cutscenes = collection.getList<Map<String, Any?>>("cutscenes")
        assertEquals(cutscenes.size, collection.getInt("totalCount"))
        assertEquals(cutscenes.count { it["isCollected"] == true }, collection.getInt("collectedCount"))
        assertEquals(cutscenes.any { it["isNew"] == true }, collection.getBoolean("hasNew"))
        assertEquals(listOf("RARE"), bundles.filter { it["isRare"] == true }.map { it["bundleId"] })
        assertEquals(bundles.map { it["bundleId"] }, cutscenes.map { it["bundleId"] }.distinct())
        bundles.forEach { bundle ->
            val bundleCutscenes = cutscenes.filter { it["bundleId"] == bundle["bundleId"] }
            assertEquals(bundleCutscenes.size, bundle["totalCount"], "bundleId=${bundle["bundleId"]}")
            assertEquals(
                bundleCutscenes.count { it["isCollected"] == true },
                bundle["collectedCount"],
                "bundleId=${bundle["bundleId"]}",
            )
        }
    }

    @Test
    fun `없는 묶음의 보상은 받을 수 없고 잔액과 도감은 그대로다`() {
        val balanceBefore = getBalance()
        val collectionBefore = getCutsceneCollection().get<Any>("")

        Given { spec(RequestSpecs.createAuthorizedSpec()) } When {
            post("/api/v1/cutscene-collection/bundles/NOT_EXISTING/reward")
        } Then {
            statusCode(404)
            body("code", equalTo("api.cutscene.bundleNotFound"))
        }

        assertEquals(balanceBefore, getBalance(), "거부된 요청이 잔액을 바꿨습니다")
        assertEquals(collectionBefore, getCutsceneCollection().get<Any>(""), "거부된 요청이 도감을 바꿨습니다")
    }

    @Test
    fun `없는 컷신은 열람 표시를 할 수 없고 도감은 그대로다`() {
        val collectionBefore = getCutsceneCollection().get<Any>("")

        Given { spec(RequestSpecs.createAuthorizedSpec()) } When {
            post("/api/v1/cutscene-collection/cutscenes/${Long.MAX_VALUE}/view")
        } Then {
            statusCode(404)
            body("code", equalTo("api.cutscene.notFound"))
        }

        assertEquals(collectionBefore, getCutsceneCollection().get<Any>(""), "거부된 요청이 도감을 바꿨습니다")
    }

    private fun getCutsceneCollection(): JsonPath = Given {
        spec(RequestSpecs.createAuthorizedSpec())
    } When {
        get("/api/v1/cutscene-collection")
    } Then {
        statusCode(200)
        body("keySet()", hasItems("totalCount", "collectedCount", "hasNew", "bundles", "cutscenes"))
        body(
            "bundles[0].keySet()",
            hasItems(
                "bundleId", "displayOrder", "isRare", "totalCount", "collectedCount",
                "rewardCoinQuantity", "rewardStatus", "hasNew", "lockedDescription",
            ),
        )
        body("bundles.rewardStatus", everyItem(oneOf("LOCKED", "CLAIMABLE", "CLAIMED")))
        body(
            "cutscenes[0].keySet()",
            hasItems("cutsceneId", "bundleId", "displayOrder", "name", "isCollected", "firstMetAt", "isNew"),
        )
    } Extract {
        jsonPath()
    }

    private fun getBalance(): Int = Given {
        spec(RequestSpecs.createAuthorizedSpec())
    } When {
        get("/api/v1/shop/me")
    } Then {
        statusCode(200)
    } Extract {
        path("balance")
    }
}
