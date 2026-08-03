package com.matteo.spese.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

/**
 * Ogni quanto si ripete una ricorrenza.
 *
 * I nomi finiscono scritti tali e quali nel database: rinominarli significa che
 * le regole gia' salvate non li riconosceranno piu'.
 */
enum class Frequenza {
    SETTIMANALE,
    MENSILE,
    ANNUALE
}

/**
 * Una regola che genera operazioni da sola: l'affitto, lo stipendio, l'abbonamento.
 *
 * NON e' un'operazione. E' lo stampo da cui le operazioni nascono, e vive in una
 * tabella sua: se fosse un flag sui movimenti, cancellare l'operazione di questo
 * mese cancellerebbe anche la regola, e cambiare l'importo dell'affitto
 * riscriverebbe la storia dei mesi passati.
 *
 * `prossimaData` e' il cuore del meccanismo. E' la prima scadenza non ancora
 * generata, e viene fatta avanzare nella stessa transazione che inserisce
 * l'operazione: e' cosi' che riaprire l'app dieci volte lo stesso giorno non
 * produce dieci addebiti. L'idempotenza viene dalla struttura, non
 * dall'attenzione di chi scrive il codice.
 */
@Entity(
    tableName = "ricorrenze",
    foreignKeys = [
        ForeignKey(
            entity = Categoria::class,
            parentColumns = ["id"],
            childColumns = ["categoriaId"],
            // Come per i movimenti: cancellare una categoria non deve far
            // sparire la regola, che continua a valere senza categoria.
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("categoriaId")]
)
data class Ricorrenza(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /** Sempre positivo, come nei movimenti: il verso lo dice 'tipo'. */
    val importoCentesimi: Long,

    val tipo: Tipo,

    /** Null per gli accrediti, che non hanno una categoria di spesa. */
    val categoriaId: Long? = null,

    val nota: String = "",

    val frequenza: Frequenza,

    /**
     * La prossima scadenza da generare, come giorno (non come istante).
     *
     * E' un numero di giorni dall'epoca e non epoch millis come `Movimento.data`,
     * perche' qui conta il giorno e basta: salvare un istante significherebbe
     * portarsi dietro un orario che non vuol dire niente e che al cambio di fuso
     * sposterebbe la scadenza al giorno prima.
     */
    val prossimoGiorno: Long,

    /**
     * Una regola spenta non genera piu' niente, ma resta.
     *
     * Serve perche' cancellarla e' irreversibile e perde la storia: un
     * abbonamento sospeso per l'estate si riaccende, non si riscrive.
     */
    val attiva: Boolean = true
)

/** Il giorno da cui ripartire dopo aver generato questa scadenza. */
fun Frequenza.prossimaDopo(giorno: LocalDate): LocalDate = when (this) {
    Frequenza.SETTIMANALE -> giorno.plusWeeks(1)
    // plusMonths sa gia' cosa fare col 31 gennaio: il 28 (o 29) di febbraio.
    // Attenzione pero': da li' in poi la regola resta agganciata al 28, perche'
    // partiamo sempre dall'ultima data generata. E' il compromesso accettato,
    // ed e' anche il motivo per cui il form suggerisce di non usare il 29, 30
    // o 31 come giorno di partenza di una regola mensile.
    Frequenza.MENSILE -> giorno.plusMonths(1)
    Frequenza.ANNUALE -> giorno.plusYears(1)
}
