package com.dandi.nyummy.cutscene.service

import com.dandi.nyummy.cutscene.dto.CutsceneBundleResult
import com.dandi.nyummy.cutscene.mapper.toCutsceneBundleResult
import com.dandi.nyummy.cutscene.repository.CutsceneBundleRepository
import com.dandi.nyummy.cutscene.repository.CutsceneRepository
import org.springframework.cache.annotation.Cacheable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 컷신 목록을 읽는다. 목록은 마이그레이션으로만 바뀌므로 캐시해 두고 쓴다(캐시는 1시간 뒤 만료).
 *
 * 목록을 쓰는 서비스와 다른 빈으로 둔다. 같은 클래스 안에서 부르면 캐시 프록시를 거치지 않는다.
 */
@Service
class CutsceneBundleService(
    private val cutsceneBundleRepository: CutsceneBundleRepository,
    private val cutsceneRepository: CutsceneRepository,
) {
    /**
     * @return 묶음 순서대로, 묶음마다 그 묶음의 컷신을 묶음 안 순서대로
     */
    @Cacheable(cacheNames = ["cutscenes"])
    @Transactional(readOnly = true)
    fun getCutsceneBundles(): List<CutsceneBundleResult> {
        val cutscenesByBundleId = cutsceneRepository.findAll().groupBy { it.bundleId }
        return cutsceneBundleRepository.findAll()
            .sortedBy { it.displayOrder }
            .map { it.toCutsceneBundleResult(cutscenesByBundleId[it.id].orEmpty()) }
    }
}
