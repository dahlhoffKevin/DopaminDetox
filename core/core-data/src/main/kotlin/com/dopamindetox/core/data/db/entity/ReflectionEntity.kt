package com.dopamindetox.core.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Eine schriftliche Reflexion.
 *
 * Phase 2A legt die Tabelle nur an — Schreibzugriff kommt mit der
 * Reflection-Challenge in Phase 2B. Sortierung im Journal Mode wird
 * meistens chronologisch sein, daher Index auf `timestamp`.
 *
 * `prompt` wird gespeichert, weil sich die Prompt-Bibliothek über die Zeit
 * verändert und wir den damaligen Kontext rekonstruieren wollen.
 *
 * Phase 3: `response` wird via SQLCipher verschlüsselt; die Verschlüsselung
 * gilt auf DB-Ebene, das Schema bleibt gleich.
 */
@Entity(
    tableName = "reflection_entries",
    indices = [
        Index("timestamp"),
        Index("packageName"),
    ],
)
data class ReflectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val prompt: String,
    val response: String,
    val timestamp: Long,
)
