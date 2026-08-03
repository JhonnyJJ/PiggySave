package com.matteo.spese.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Verso di un movimento: soldi che entrano nel conto o che ne escono.
 *
 * I nomi finiscono scritti tali e quali nel database (vedi Convertitori in
 * AppDatabase.kt): rinominarli significa che i dati gia' salvati non li
 * troveranno piu'.
 */
enum class Tipo {
    ENTRATA,
    USCITA
}

/**
 * Un movimento di denaro sul conto. Prima si chiamava Spesa e andava in una
 * direzione sola.
 *
 * L'importo e' sempre POSITIVO: il verso lo dice 'tipo'. L'alternativa sarebbe
 * salvare le uscite come numeri negativi, e renderebbe il saldo una somma
 * secca; il problema e' che a quel punto un segno sbagliato passerebbe
 * inosservato, mentre un Tipo sbagliato salta all'occhio leggendo il codice.
 * Il saldo lo calcola comunque il ViewModel, quindi non si risparmia nulla.
 *
 * IMPORTANTE - l'importo e' in CENTESIMI, come Long, non in euro come Double.
 * I Double non rappresentano esattamente i decimali: 0.1 + 0.2 fa
 * 0.30000000000000004. Su un'app di soldi questo produce totali sbagliati di
 * qualche centesimo che poi non riesci piu' a spiegare.
 */
@Entity(
    tableName = "movimenti",
    foreignKeys = [
        ForeignKey(
            entity = Categoria::class,
            parentColumns = ["id"],
            childColumns = ["categoriaId"],
            // Cancellando una categoria i suoi movimenti restano, senza
            // categoria. Il contrario (ON DELETE CASCADE) farebbe sparire mesi
            // di spese per un tocco sbagliato.
            onDelete = ForeignKey.SET_NULL
        )
    ],
    // Senza indice, ogni lettura dei movimenti di una categoria scorrerebbe
    // tutta la tabella. Room lo pretende comunque quando c'e' una foreign key.
    indices = [Index("categoriaId")]
)
data class Movimento(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /** Sempre positivo. Il verso lo dice 'tipo'. */
    val importoCentesimi: Long,

    val tipo: Tipo,

    /** Null per le entrate, che di solito non hanno una categoria di spesa. */
    val categoriaId: Long? = null,

    val nota: String = "",

    /** Data del movimento come epoch millis. */
    val data: Long = System.currentTimeMillis(),

    /**
     * La regola che ha generato questa operazione, se non l'ha scritta l'utente.
     *
     * DELIBERATAMENTE senza foreign key, a differenza di categoriaId. Con
     * ON DELETE SET NULL, eliminare la ricorrenza azzererebbe questo campo su
     * tutte le operazioni gia' generate, cioe' cancellerebbe esattamente
     * l'informazione che serve tenere: che quei soldi non li hai scritti tu.
     * Meglio un id che punta a una regola non piu' esistente, che il dettaglio
     * sa gestire dicendo "generata da una ricorrenza" senza nominarla.
     */
    val ricorrenzaId: Long? = null
)
