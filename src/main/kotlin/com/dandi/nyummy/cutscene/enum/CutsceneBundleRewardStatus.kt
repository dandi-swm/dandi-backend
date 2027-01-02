package com.dandi.nyummy.cutscene.enum

/**
 * 묶음 보상을 받을 수 있는지.
 */
enum class CutsceneBundleRewardStatus {
    /** 아직 다 모으지 않았다 */
    LOCKED,

    /** 다 모았고 아직 받지 않았다 */
    CLAIMABLE,

    /** 받았다 */
    CLAIMED,
}
