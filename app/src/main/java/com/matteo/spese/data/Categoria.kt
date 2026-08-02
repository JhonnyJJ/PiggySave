package com.matteo.spese.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Una categoria di spesa, con il suo aspetto.
 *
 * Fino alla versione 1 del database questo era un enum scritto nel codice: sei
 * valori fissi decisi a tempo di compilazione. Da quando l'utente puo' crearne,
 * rinominarle e ricolorarle, le categorie sono dati come tutto il resto, e
 * quindi vivono in una tabella.
 */
@Entity(tableName = "categorie")
data class Categoria(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val nome: String,

    /**
     * Chiave stabile dell'icona, per esempio "bicchiere". La traduzione da
     * chiave a disegno avviene in ui/Icone.kt.
     *
     * ATTENZIONE: qui non va mai salvato un R.drawable. Quelli sono numeri
     * generati a ogni build e cambiano quando aggiungi o togli una risorsa:
     * dopo un aggiornamento l'utente si ritroverebbe icone a caso sulle proprie
     * categorie. Una stringa non cambia mai da sola.
     */
    val icona: String,

    /**
     * Colore in formato ARGB come Int, non come Color di Compose: il layer data
     * non deve dipendere dalla UI. La conversione sta in ui/Categorie.kt.
     */
    val coloreArgb: Int,

    /** Posizione attorno al grafico. Piu' basso = piu' vicino all'inizio. */
    val ordine: Int = 0
)
