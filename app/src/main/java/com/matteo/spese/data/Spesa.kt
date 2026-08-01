package com.matteo.spese.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Una singola spesa salvata nel database.
 *
 * IMPORTANTE - l'importo e' in CENTESIMI, come Long, non in euro come Double.
 * I Double non rappresentano esattamente i decimali: 0.1 + 0.2 fa 0.30000000000000004.
 * Su un'app di soldi questo produce totali sbagliati di qualche centesimo che poi
 * non riesci piu' a spiegare. Regola generale: il denaro si tiene in interi.
 */
@Entity(tableName = "spese")
data class Spesa(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val importoCentesimi: Long,

    val categoria: Categoria,

    val nota: String = "",

    /** Data della spesa come epoch millis. */
    val data: Long = System.currentTimeMillis()
)

/**
 * Nota: qui c'e' solo l'etichetta, nessun colore. I colori sono un fatto di
 * interfaccia e stanno nel package ui (vedi Colori.kt). Tenere il layer dati
 * libero da dipendenze su Compose ti permette un domani di riusarlo altrove
 * (un widget, un test, un backup su file) senza trascinarti dietro la UI.
 */
enum class Categoria(val etichetta: String) {
    SPESA("Spesa"),
    CASA("Casa"),
    TRASPORTI("Trasporti"),
    SVAGO("Svago"),
    SALUTE("Salute"),
    ALTRO("Altro")
}
