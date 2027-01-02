package com.dandi.nyummy.cutscene.service

import com.dandi.nyummy.coin.enum.CoinHistoryCategory
import com.dandi.nyummy.coin.service.CoinService
import com.dandi.nyummy.cutscene.dto.CutsceneBundleRewardResponse
import com.dandi.nyummy.cutscene.entity.CutsceneBundleReward
import com.dandi.nyummy.cutscene.mapper.toCutsceneBundleRewardResponse
import com.dandi.nyummy.cutscene.repository.CutsceneBundleRewardRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/**
 * 묶음 보상 지급 트랜잭션.
 *
 * [CutsceneCollectionService]가 잠그기 전에 묶음이 있는지 확인하고, 받은 기록이 없을 때만 다 모았는지 확인한다.
 * 중복 지급은 코인 행을 잠근 뒤 받은 기록을 다시 확인해 막는다.
 */
@Service
class CutsceneBundleRewardTransactionService(
    private val cutsceneBundleRewardRepository: CutsceneBundleRewardRepository,
    private val coinService: CoinService,
) {
    /**
     * 첫 문장에서 코인 행을 잠가 같은 사용자의 요청을 하나씩 처리한다([CoinService.lockCoin]).
     * 그래서 동시에 두 번 와도 뒤 요청은 앞 요청이 남긴 받은 기록을 보고 다시 주지 않는다.
     * 이미 받았으면 처음 받을 때의 코인·시각과 지금 잔액을 준다.
     */
    @Transactional
    fun claimCutsceneBundleReward(
        userId: Long,
        bundleId: String,
        coinQuantity: Int,
        claimedAt: Instant,
    ): CutsceneBundleRewardResponse {
        val coin = coinService.lockCoin(userId)

        cutsceneBundleRewardRepository.findByUserIdAndBundleId(userId, bundleId)?.let {
            return it.toCutsceneBundleRewardResponse(coin.balance)
        }

        val reward = cutsceneBundleRewardRepository.save(
            CutsceneBundleReward(userId, bundleId, coinQuantity, claimedAt),
        )
        val balance = coinService.increaseBalance(
            coin,
            coinQuantity,
            CoinHistoryCategory.CUTSCENE_BUNDLE_REWARD,
            reward.id,
        )
        return reward.toCutsceneBundleRewardResponse(balance)
    }
}
