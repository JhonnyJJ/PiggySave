package com.matteo.spese.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A quale verso serve una categoria.
 *
 * Esiste ENTRAMBI perche' alcune categorie stanno davvero su tutti e due i lati
 * — "Regali" se ne fanno e se ne ricevono — e costringere a crearne due con lo
 * stesso nome vorrebbe dire due colori, due icone e due voci nella schermata per
 * una cosa sola.
 *
 * ATTENZIONE: non e' `Tipo` con un valore in piu', ed e' bene che siano due enum
 * distinti. `Tipo` dice cos'e' successo a dei soldi veri, e li' "entrambi" non
 * significherebbe niente; questo dice a cosa una categoria e' buona. Fonderli
 * porterebbe prima o poi a un movimento con tipo ENTRAMBI, che non e' una cosa
 * che possa esistere.
 *
 * I nomi finiscono scritti tali e quali nel database (vedi Convertitori in
 * AppDatabase.kt): rinominarne uno significa che le categorie gia' salvate non
 * lo riconoscerebbero piu'.
 */
enum class Verso { USCITA, ENTRATA, ENTRAMBI }

/** Se una categoria di questo verso si puo' usare su un movimento di quel tipo. */
fun Verso.vaBenePer(tipo: Tipo): Boolean = when (this) {
    // Non "true" e nemmeno "tipo != TRASFERIMENTO", com'era prima: ENTRAMBI
    // vuol dire "entrate e uscite", non "tutto tranne i trasferimenti", e con
    // la negazione la rettifica, arrivata dopo, ci sarebbe finita dentro.
    Verso.ENTRAMBI -> tipo == Tipo.ENTRATA || tipo == Tipo.USCITA
    Verso.USCITA -> tipo == Tipo.USCITA
    Verso.ENTRATA -> tipo == Tipo.ENTRATA
}

/**
 * Una categoria, con il suo aspetto e il verso a cui serve.
 *
 * Fino alla versione 1 del database questo era un enum scritto nel codice: sei
 * valori fissi decisi a tempo di compilazione. Da quando l'utente puo' crearne,
 * rinominarle e ricolorarle, le categorie sono dati come tutto il resto, e
 * quindi vivono in una tabella.
 *
 * Fino alla versione 4 era una categoria **di spesa** e basta: le entrate
 * avevano `categoriaId` forzato a null in quattro punti diversi. Adesso hanno
 * anche loro un dove, ma l'anello resta roba delle sole uscite — chi filtra
 * guarda il `Tipo` del movimento, non il verso della categoria, perche' e' il
 * movimento a dire dove sono andati i soldi.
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
    val ordine: Int = 0,

    /**
     * Se serve alle uscite, alle entrate o a tutte e due.
     *
     * `defaultValue` non e' un dettaglio: e' quello che permette a
     * `seminaCategorie()` di continuare a scrivere le sole colonne che
     * esistevano nella versione 2 dello schema. Quella funzione la chiama anche
     * MIGRAZIONE_1_2, dove la colonna `verso` **non esiste ancora**, e
     * aggiungerla all'INSERT romperebbe l'aggiornamento di chi viene dalla
     * versione 1. Con il default lo scrive SQLite, in tutti e due i casi.
     *
     * Deve combaciare alla lettera con il DEFAULT della MIGRAZIONE_4_5: Room
     * confronta lo schema vero con quello atteso a ogni apertura, e una
     * differenza di virgolette basta a farlo lamentare.
     */
    @ColumnInfo(defaultValue = "USCITA")
    val verso: Verso = Verso.USCITA,

    /**
     * Una categoria che non si usa piu', ma che le operazioni passate tengono.
     *
     * E' il modo di "eliminare" una categoria in uso. Cancellarla davvero
     * (ON DELETE SET NULL) manderebbe in "Senza categoria" anche i mesi gia'
     * chiusi, e l'anello di marzo cambierebbe faccia per una scelta fatta a
     * dicembre. Archiviata resta nel database: i mesi vecchi la mostrano col
     * suo nome e il suo colore, e smette solo di essere proposta nei form e
     * nella riga delle categorie non usate.
     *
     * `defaultValue` per la stessa ragione di `verso` (regola 33):
     * `seminaCategorie()` scrive le colonne della versione 2 e non deve
     * nominare questa. Deve combaciare alla lettera con il DEFAULT della
     * MIGRAZIONE_7_8.
     */
    @ColumnInfo(defaultValue = "0")
    val archiviata: Boolean = false
)
