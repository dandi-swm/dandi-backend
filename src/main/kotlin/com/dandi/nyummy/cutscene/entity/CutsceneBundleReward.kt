package com.dandi.nyummy.cutscene.entity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

/**
 * 묶음을 다 모아 보상을 받은 기록. 사용자와 묶음마다 한 행이다.
 *
 * @property coinQuantity 받을 때 준 코인. 묶음의 보상 코인이 바뀌어도 이 값을 보여 준다
 */
@Entity
@Table(name = "cutscene_bundle_rewards")
class CutsceneBundleReward(
    @Column(name = "user_id", nullable = false)
    val userId: Long,

    @Column(name = "bundle_id", nullable = false, length = 20)
    val bundleId: String,

    @Column(name = "coin_quantity", nullable = false)
    val coinQuantity: Int,

    @Column(name = "claimed_at", nullable = false)
    val claimedAt: Instant,
) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    val id: Long = 0L
}
