package com.matteo.spese.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.ZoneId

/**
 * Un posto in cui stanno dei soldi: il portafoglio, una carta, un conto in banca.
 *
 * Il saldo che l'app mostra in cima e' la somma di tutti i conti. Un conto non
 * e' un mondo a parte, e' un pezzo di "quanto ho".
 *
 * Il saldo iniziale sta qui e non in un movimento, per lo stesso motivo per cui
 * prima stava nelle impostazioni (regola 36): non ha un giorno in cui e'
 * successo, e come movimento finirebbe nei totali di un periodo a cui non
 * appartiene. Sta qui e non piu' nelle impostazioni perche' ogni conto parte
 * da una cifra sua: i contanti da quello che c'era nel portafoglio, la carta
 * da quello che diceva l'estratto conto.
 *
 * Colore e icona seguono le stesse regole delle categorie: ARGB come Int e una
 * chiave testuale, perche' il layer data non conosce Compose (regola 1).
 */
@Entity(tableName = "conti")
data class Conto(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val nome: String,

    /** Chiave di ui/Icone.kt, come per le categorie. */
    val icona: String,

    val coloreArgb: Int,

    /** Puo' essere negativo: si puo' cominciare a contare da un conto in rosso. */
    val saldoInizialeCentesimi: Long = 0,

    val ordine: Int = 0,

    /**
     * Un conto che non si usa piu' si archivia, non si cancella.
     *
     * Cancellarlo vorrebbe dire cancellare le sue operazioni, e con loro il
     * saldo totale cambierebbe senza che nessuno abbia speso niente. Archiviato
     * resta nei conti, e smette solo di essere proposto nel form.
     */
    val archiviato: Boolean = false
)

/**
 * L'id del conto che esiste da subito e in cui la migrazione mette tutte le
 * operazioni registrate prima che i conti esistessero.
 *
 * E' fisso e scritto qui, non letto dal database, perche' la migrazione e il
 * DEFAULT delle colonne `contoId` lo devono sapere in SQL, prima che qualunque
 * codice Kotlin possa chiedere.
 *
 * ATTENZIONE: da qui in poi questo conto non si deve poter eliminare. Il DEFAULT
 * delle colonne punta a lui, e una riga scritta senza nominare il conto
 * finirebbe su un id che non esiste piu', rifiutata dalla foreign key.
 */
const val ID_CONTO_PRINCIPALE = 1L

/**
 * Il conto di partenza, per un'installazione nuova e per "Cancella tutti i dati".
 *
 * Nome e aspetto sono dati e non testi dell'interfaccia, come i nomi delle
 * categorie di partenza: l'utente li puo' cambiare, e da quel momento sono suoi.
 * L'indaco sta nella TAVOLOZZA e "banca" in ICONE: lo controlla
 * CategorieViewModelTest, come per le categorie (regola 16).
 */
internal fun contoDiPartenza(): Conto = Conto(
    id = ID_CONTO_PRINCIPALE,
    nome = "Conto principale",
    icona = "banca",
    coloreArgb = 0xFF283593.toInt(),
    ordine = 0
)

/**
 * Porta il saldo iniziale dalle impostazioni, dove stava fino alla versione 5
 * del database, al conto principale.
 *
 * Non puo' farlo la migrazione: quella gira dentro SQLite, e il vecchio valore
 * sta in un file di DataStore che si legge solo in modo asincrono. Quindi lo
 * si fa all'avvio, una volta.
 *
 * E' idempotente per costruzione (regola 17), senza bisogno di una bandierina:
 * il valore si **imposta**, non si somma, e si dimentica solo dopo averlo
 * scritto. Se il processo morisse in mezzo, alla riapertura lo si reimposta
 * uguale; se tutto va bene, alla riapertura non c'e' piu' niente da leggere e
 * la funzione non fa niente. Sommarlo invece di impostarlo lo raddoppierebbe
 * proprio nel caso raro in cui si interrompe.
 *
 * Riceve lettura e cancellazione come funzioni, e non un oggetto Impostazioni,
 * per poterla provare sulla JVM senza un DataStore su disco.
 */
suspend fun traslocaSaldoIniziale(
    leggiVecchio: suspend () -> Long?,
    dimenticaVecchio: suspend () -> Unit,
    contoDao: ContoDao
) {
    val vecchio = leggiVecchio() ?: return
    contoDao.impostaSaldoIniziale(ID_CONTO_PRINCIPALE, vecchio)
    dimenticaVecchio()
}

/**
 * La rettifica che porta un conto da quanto dice l'app a quanto c'e' davvero,
 * o null se coincidono gia'.
 *
 * Si chiede il saldo **vero**, non la differenza: la differenza e' proprio il
 * conto che l'utente faceva a mano e che questa funzione esiste per togliergli.
 *
 * Ha un effetto utile in piu': e' idempotente per costruzione (regola 17).
 * "Il conto deve fare 812 euro" detto due volte di fila da' una rettifica la
 * prima volta e niente la seconda, perche' la seconda volta il saldo e' gia'
 * 812. Se invece si chiedesse "aggiungi -38 euro", un doppio tocco li
 * toglierebbe due volte.
 *
 * Cade sul giorno di oggi: e' il giorno in cui si e' guardato il conto, e da li'
 * in poi i numeri tornano. Metterla indietro, sul giorno in cui si e' smesso di
 * segnare, sembrerebbe piu' esatto ma e' un giorno che nessuno sa davvero.
 */
fun rettificaPer(
    contoId: Long,
    saldoSecondoLApp: Long,
    saldoVero: Long,
    oggi: LocalDate,
    zona: ZoneId = ZoneId.systemDefault()
): Movimento? = Movimento(
    importoCentesimi = saldoVero - saldoSecondoLApp,
    tipo = Tipo.RETTIFICA,
    data = oggi.aMezzanotteLocale(zona),
    contoId = contoId
).coerente()
