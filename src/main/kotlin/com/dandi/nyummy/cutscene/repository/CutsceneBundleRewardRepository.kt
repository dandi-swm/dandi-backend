package com.dandi.nyummy.cutscene.repository

import com.dandi.nyummy.cutscene.entity.CutsceneBundleReward
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface CutsceneBundleRewardRepository : JpaRepository<CutsceneBundleReward, Long> {
    fun findAllByUserId(userId: Long): List<CutsceneBundleReward>

    fun findByUserIdAndBundleId(userId: Long, bundleId: String): CutsceneBundleReward?

    /**
     * 사용자가 묶음 보상을 받은 기록을 전부 물리 삭제한다. 회원 탈퇴에서 호출한다.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from CutsceneBundleReward e where e.userId = :userId")
    fun deleteByUserId(@Param("userId") userId: Long): Int
}
