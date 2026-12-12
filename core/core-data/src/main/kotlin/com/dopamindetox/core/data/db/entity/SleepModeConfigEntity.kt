package com.dopamindetox.core.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Sleep-Mode-Konfiguration. Single-Row-Tabelle (`id = 0` immer).
 *
 * Warum Room und nicht DataStore: DESIGN.md §13 Phase 2 listet Sleep Mode
 * explizit unter den Room-Tabellen, und Phase 3 will Cooldown-Audit-Logs
 * sehen ("wann wurde Sleep Mode zuletzt verkürzt?"). Audit-Verkettung mit
 * `attempts` und `pending_changes` ist einfacher, wenn alles in der
 * gleichen DB lebt.
 *
 * Zeit als Minuten-seit-Mitternacht (0..1439). Vermeidet:
 *  - LocalTime-TypeConverter (eine Stelle weniger Boilerplate)
 *  - Zeitzonenfragen — Sleep Mode ist lokal-zonen-bezogen
 *  - Sub-Minuten-Genauigkeit, die wir hier nicht brauchen
 *
 * Über-Mitternacht-Fenster (z.B. Standard 22:00→06:00) wird in der Logik
 * gehandhabt, nicht im Schema: `startMinutes > endMinutes` ⇒ über Mitternacht.
 */
@Entity(tableName = "sleep_mode_config")
data class SleepModeConfigEntity(
    @PrimaryKey val id: Int = SINGLE_ROW_ID,
    val enabled: Boolean = true,
    val startMinutes: Int = 22 * 60,
    val endMinutes: Int = 6 * 60,
) {
    companion object {
        const val SINGLE_ROW_ID: Int = 0

        val Default: SleepModeConfigEntity = SleepModeConfigEntity()
    }
}
