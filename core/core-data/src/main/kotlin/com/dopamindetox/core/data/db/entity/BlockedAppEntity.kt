package com.dopamindetox.core.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.dopamindetox.core.data.model.ChallengeType
import com.dopamindetox.core.data.model.Difficulty

/**
 * Eine geblockte App.
 *
 *  - `packageName` ist Primärschlüssel — eine App ist entweder geblockt
 *    oder nicht, doppelte Einträge ergeben keinen Sinn.
 *  - `addedAt` als epoch-millis. Wir brauchen kein TimeZone-Awareness in
 *    der DB; UI rendert in lokaler Zeit.
 *  - `enabledChallengeTypes` defaultet zu `{MATH}` in Phase 2A. In 2B
 *    pflegen wir hier {MATH, BREATHING, REFLECTION, WAIT} ein.
 *  - `grantDurationSeconds` überschreibt den globalen Default (Settings).
 *    Phase 2A schreibt diesen Wert nicht aktiv — kommt mit der UI für
 *    Per-App-Konfiguration in Phase 2B.
 */
@Entity(tableName = "blocked_apps")
data class BlockedAppEntity(
    @PrimaryKey val packageName: String,
    val addedAt: Long,
    val baseDifficulty: Difficulty = Difficulty.MEDIUM,
    val enabledChallengeTypes: Set<ChallengeType> = setOf(ChallengeType.MATH),
    val grantDurationSeconds: Int = 300,
)
