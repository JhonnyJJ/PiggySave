package com.matteo.spese.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Che cosa e' successo a dei soldi: sono entrati, sono usciti, o hanno
 * cambiato tasca.
 *
 * TRASFERIMENTO e' un prelievo al bancomat, una ricarica della prepagata: gli
 * stessi soldi che passano da un conto all'altro. Non e' ne' un'entrata ne'
 * un'uscita, e non entra in nessun totale del periodo ne' nell'anello: il
 * saldo di tutti i conti insieme non cambia. Registrarlo come un'uscita piu'
 * un'entrata gonfierebbe le spese del mese, e cancellandone meta' il saldo non
 * tornerebbe piu'.
 *
 * ATTENZIONE, chi aggiunge un valore qui: molto codice scriveva
 * `if (tipo == ENTRATA) ... else ...`, e un valore nuovo finisce in silenzio
 * nel ramo "else", cioe' fra le uscite. I punti che contano sono stati
 * riscritti come `when` esaustivi, perche' sia il compilatore a trovare quelli
 * dimenticati.
 *
 * I nomi finiscono scritti tali e quali nel database (vedi Convertitori in
 * AppDatabase.kt): rinominarli significa che i dati gia' salvati non li
 * troveranno piu'.
 */
enum class Tipo {
    ENTRATA,
    USCITA,
    TRASFERIMENTO,

    /**
     * La correzione del saldo di un conto: "sul conto c'e' X, l'app dice Y".
     *
     * Serve quando per un po' non si sono segnate le spese. Prima l'unico modo
     * era fare la differenza a mano e registrarla come una spesa inventata,
     * che finiva nei totali del mese e nell'anello come se in quel mese si
     * fossero spesi davvero quei soldi in quella categoria.
     *
     * Come un trasferimento, non entra in nessun totale del periodo ne'
     * nell'anello: non si sa in cosa siano andati quei soldi, ne' quando. Ma a
     * differenza del trasferimento cambia il saldo, ed e' tutto il suo scopo.
     *
     * *Perche' un'operazione con una data e non un ritocco al saldo iniziale*
     * (che pure non ha data, regola 36): il saldo iniziale e' quanto c'era
     * **prima** di cominciare a contare, e correggerlo sposterebbe all'indietro
     * anche tutti i saldi dei mesi in cui i conti tornavano. La rettifica dice
     * invece "da qui in poi", si vede nell'elenco, e si toglie come qualunque
     * altra operazione.
     *
     * L'importo, solo qui, ha il segno: vedi Movimento.importoCentesimi.
     */
    RETTIFICA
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
        ),
        ForeignKey(
            entity = Conto::class,
            parentColumns = ["id"],
            childColumns = ["contoId"],
            // Qui invece il contrario: un conto con delle operazioni non si
            // puo' eliminare, lo rifiuta il database. SET NULL lascerebbe dei
            // soldi che non stanno in nessun conto, CASCADE li farebbe sparire
            // dal saldo totale. Un conto che non si usa piu' si archivia.
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = Conto::class,
            parentColumns = ["id"],
            childColumns = ["contoDestinazioneId"],
            // Stessa ragione di contoId: un conto in cui sono arrivati dei
            // soldi da un trasferimento ha una storia, e non si elimina.
            onDelete = ForeignKey.RESTRICT
        )
    ],
    // Senza indice, ogni lettura dei movimenti di una categoria scorrerebbe
    // tutta la tabella. Room lo pretende comunque quando c'e' una foreign key.
    indices = [Index("categoriaId"), Index("contoId"), Index("contoDestinazioneId")]
)
data class Movimento(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /**
     * Sempre positivo, e il verso lo dice 'tipo'. Con un'eccezione: la
     * RETTIFICA, dove e' positivo se il conto aveva piu' soldi di quanto
     * credeva l'app, negativo se ne aveva meno.
     *
     * *Perche' l'eccezione invece di due tipi (rettifica in piu', in meno).*
     * Il verso di una rettifica non e' una scelta dell'utente: e' il segno di
     * una differenza, e due tipi vorrebbero dire scrivere ogni `when` con un
     * ramo in piu' per dire due volte la stessa cosa. Il prezzo e' che chi
     * mostra l'importo di una rettifica deve prenderne il valore assoluto:
     * per questo i posti che lo scrivono passano da `importoDi` (ui) e non
     * leggono questo campo da soli.
     */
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
    val ricorrenzaId: Long? = null,

    /**
     * Il conto da cui sono usciti, o in cui sono entrati, questi soldi.
     *
     * Il `defaultValue` e' per le righe scritte in SQL senza nominare questa
     * colonna: la MIGRAZIONE_1_2 fa un INSERT nella tabella com'era nella
     * versione 2, dove `contoId` non esisteva (regola 33). Deve combaciare alla
     * lettera con il DEFAULT della MIGRAZIONE_5_6.
     *
     * Il default Kotlin serve a non dover toccare ogni punto che crea un
     * movimento finche' esiste un conto solo. Chi crea un movimento a partire
     * da qualcos'altro che ha gia' un conto (una ricorrenza) lo deve passare.
     */
    @ColumnInfo(defaultValue = "1")
    val contoId: Long = ID_CONTO_PRINCIPALE,

    /**
     * Solo per un TRASFERIMENTO: il conto in cui arrivano i soldi. `contoId` e'
     * quello da cui partono. Null per tutto il resto.
     *
     * Una riga sola con due conti, e non due righe (un'uscita da una parte e
     * un'entrata dall'altra) legate fra loro: con due righe si potrebbe
     * cancellarne o modificarne una sola, e i soldi comparirebbero o
     * sparirebbero dal totale. Con una riga, il trasferimento esiste intero o
     * non esiste: l'invariante sta nella forma dei dati.
     */
    val contoDestinazioneId: Long? = null
)

/**
 * L'importo con il segno: positivo se entra, negativo se esce.
 *
 * L'importo salvato e' sempre positivo e il verso lo da' il tipo (vedi sopra).
 * Sta qui e non dentro un ViewModel perche' lo usano sia la schermata
 * principale sia quella dei conti, e un saldo che si calcola in due modi
 * diversi prima o poi dice due cifre diverse.
 */
fun Movimento.conSegno(): Long = when (tipo) {
    Tipo.ENTRATA -> importoCentesimi
    Tipo.USCITA -> -importoCentesimi
    // Guardando tutti i conti insieme, un trasferimento non sposta niente:
    // esce da una tasca ed entra nell'altra.
    Tipo.TRASFERIMENTO -> 0L
    // Il segno ce l'ha gia'.
    Tipo.RETTIFICA -> importoCentesimi
}

/**
 * Di quanto questa operazione cambia il saldo di un conto preciso.
 *
 * E' conSegno visto da un conto solo. Per entrate e uscite e' lo stesso numero
 * se l'operazione e' di quel conto, zero se e' di un altro; per un
 * trasferimento e' meno dal conto da cui parte, piu' su quello in cui arriva.
 */
fun Movimento.effettoSu(conto: Long): Long = when (tipo) {
    Tipo.ENTRATA -> if (contoId == conto) importoCentesimi else 0L
    Tipo.USCITA -> if (contoId == conto) -importoCentesimi else 0L
    Tipo.TRASFERIMENTO -> when (conto) {
        contoId -> -importoCentesimi
        contoDestinazioneId -> importoCentesimi
        else -> 0L
    }
    Tipo.RETTIFICA -> if (contoId == conto) importoCentesimi else 0L
}

/**
 * Se questa operazione riguarda un conto: ne e' uscita, ci e' entrata, o ci
 * e' passata. Un trasferimento riguarda due conti, ed e' il motivo per cui
 * filtrare per `contoId` e basta perderebbe i soldi arrivati.
 */
fun Movimento.tocca(conto: Long): Boolean = contoId == conto || contoDestinazioneId == conto

/**
 * L'operazione rimessa in una forma coerente, o null se non puo' esserlo.
 *
 * Un trasferimento ha due conti diversi e nessuna categoria; un'entrata o
 * un'uscita ha un conto solo. Il form lo garantisce gia', ma e' un invariante
 * dei dati e va tenuto dove si scrive, non dove si disegna: un trasferimento
 * da un conto a se stesso sparirebbe da ogni saldo (meno e piu' sullo stesso
 * conto), e uno senza destinazione toglierebbe soldi senza darli a nessuno.
 */
fun Movimento.coerente(): Movimento? = when {
    // Una rettifica di zero non corregge niente: e' una riga in piu' nell'elenco
    // che dice "qui non e' successo niente".
    tipo == Tipo.RETTIFICA -> if (importoCentesimi == 0L) null else coerentePerTipo()
    // Un importo a zero o negativo non lo scrive il form, ma puo' arrivare da
    // un backup toccato a mano: il verso lo da' il tipo, e un'uscita di meno
    // dieci euro sarebbe un'entrata travestita.
    importoCentesimi <= 0 -> null
    else -> coerentePerTipo()
}

private fun Movimento.coerentePerTipo(): Movimento? = when (tipo) {
    Tipo.TRASFERIMENTO ->
        if (contoDestinazioneId == null || contoDestinazioneId == contoId) null
        else copy(categoriaId = null)
    Tipo.ENTRATA, Tipo.USCITA -> copy(contoDestinazioneId = null)
    // Niente categoria: non si sa dove siano andati quei soldi, ed e' proprio
    // il motivo per cui esiste. Niente ricorrenza: la scrive l'utente.
    Tipo.RETTIFICA -> copy(categoriaId = null, contoDestinazioneId = null, ricorrenzaId = null)
}

/**
 * Se questa operazione si corregge con il form delle operazioni.
 *
 * Una rettifica no: il form chiede un importo e un verso, mentre una rettifica
 * e' la differenza fra due saldi, e correggerla a mano romperebbe proprio
 * quello che garantisce, cioe' che dopo di lei il saldo e' quello vero. Se e'
 * sbagliata si elimina e si rifa' dal conto.
 */
fun Movimento.siModificaDalForm(): Boolean = when (tipo) {
    Tipo.ENTRATA, Tipo.USCITA, Tipo.TRASFERIMENTO -> true
    Tipo.RETTIFICA -> false
}
