package com.dandi.nyummy.cutscene.repository

import com.dandi.nyummy.cutscene.entity.CutsceneBundle
import org.springframework.data.jpa.repository.JpaRepository

interface CutsceneBundleRepository : JpaRepository<CutsceneBundle, String>
