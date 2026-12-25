package com.dandi.nyummy.cutscene.repository

import com.dandi.nyummy.cutscene.entity.UserCutscene
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface UserCutsceneRepository : JpaRepository<UserCutscene, Long> {
    fun findAllByUserId(userId: Long): List<UserCutscene>

    fun findByUserIdAndCutsceneId(userId: Long, cutsceneId: Long): UserCutscene?

    /**
     * 사용자가 만난 컷신을 전부 물리 삭제한다. 회원 탈퇴에서 호출한다.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from UserCutscene e where e.userId = :userId")
    fun deleteByUserId(@Param("userId") userId: Long): Int
}
