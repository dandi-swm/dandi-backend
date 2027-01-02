package com.dandi.nyummy.cutscene.repository

import com.dandi.nyummy.cutscene.entity.Cutscene
import org.springframework.data.jpa.repository.JpaRepository

interface CutsceneRepository : JpaRepository<Cutscene, Long>
