package com.matteo.spese.data

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File
import java.time.ZoneId
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Leggere il backup di Monefy, per portarsi dietro gli anni gia' registrati la'.
 *
 * Il file `monefy_backup_...` **non e' un CSV**: e' un database SQLite intero,
 * cifrato con AES. Non c'e' niente di segreto da scoprire — la chiave sta
 * dentro l'APK di Monefy, che ce l'ha per forza: un'app che deve rileggere da
 * sola i propri backup non puo' che portarsi dietro il modo di aprirli. Serve
 * qui perche' i dati sono di chi usa l'app, e portarli via da un programma che
 * si smette di usare e' l'unica alternativa a riscrivere tre anni di spese a
 * mano.
 *
 * **Non e' un ripristino, e' un'importazione.** Un ripristino sostituisce tutto
 * (vedi DatiViewModel.ripristinaBackup); qui si fondono le operazioni con
 * quelle che ci sono gia', passando dallo stesso `importaOperazioni` del CSV.
 * Cosi' l'import e' ripetibile senza raddoppiare niente (regola 17) e le
 * categorie e le ricorrenze di PiggySave restano dove sono. Sostituire sarebbe
 * anche impossibile da fare bene: Monefy le ricorrenze le tiene in una forma
 * sua.
 *
 * **I conti arrivano come conti.** Ogni operazione va nel conto di Monefy che
 * ha lo stesso nome, creandolo se manca, e i trasferimenti arrivano come
 * trasferimenti. I saldi di partenza valgono solo per i conti che l'import
 * crea (vedi ContoDichiarato): chi aveva gia' importato questo backup quando i
 * conti non esistevano ha quei saldi sommati nel principale, e riscriverli sui
 * conti li conterebbe due volte.
 *
 * **Cosa resta fuori, e perche':**
 * - le **ricorrenze**: le operazioni che hanno gia' generato stanno in
 *   `transactions` e arrivano; la regola in se' no;
 * - le **valute diverse da quella base**: Monefy salva gli importi nella valuta
 *   del conto, e qui c'e' un solo tipo di soldi. Un backup con piu' valute
 *   verrebbe importato sommando mele e pere, quindi quelle righe si contano e
 *   si scartano invece di mentire.
 */

/**
 * La chiave con cui Monefy cifra i suoi backup, trovata dentro il suo dex.
 *
 * Sedici byte = AES-128. E' fissa e uguale per tutte le installazioni: non
 * protegge il file da chi lo trova, serve solo a impedire di aprirlo per sbaglio
 * con un editor di testo.
 */
private const val CHIAVE_MONEFY = "MyDifficultPassw"

/**
 * `Cipher.getInstance("AES")` in Java vuol dire **AES/ECB/PKCS5Padding**: e' il
 * valore predefinito, ed e' quello che usa Monefy. Scriverlo per esteso invece
 * di affidarsi al default e' l'unico modo di sapere che modo si sta usando
 * leggendo il codice.
 *
 * ECB e' una scelta di Monefy e non nostra, e non e' buona: blocchi di dati
 * identici danno blocchi cifrati identici, e su un file SQLite pieno di zeri si
 * vede benissimo. Qui non si sta pero' proteggendo niente, si sta solo
 * riaprendo un file gia' scritto, e per farlo bisogna usare il modo con cui e'
 * stato chiuso.
 */
private const val ALGORITMO = "AES/ECB/PKCS5Padding"

/** Come comincia ogni file SQLite: 16 byte, l'ultimo dei quali e' uno zero. */
private val FIRMA_SQLITE = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

/** Cosa e' venuto fuori dal file scelto. */
sealed interface EsitoMonefy {
    data class Letto(
        val lettura: LetturaCsv,
        /**
         * I conti di Monefy, con il loro saldo di partenza.
         *
         * Il saldo non viene importato da solo: e' quello che la schermata
         * **propone**, con una spunta. Applicarlo d'ufficio cambierebbe il
         * saldo di chi voleva solo le operazioni.
         */
        val conti: List<ContoDichiarato> = emptyList()
    ) : EsitoMonefy {
        /** Quanto fanno in tutto i saldi di partenza: e' la cifra della spunta. */
        val saldoInizialeCentesimi: Long get() = conti.sumOf { it.saldoInizialeCentesimi }
    }

    /** Non si e' decifrato, o dentro non c'era un database Monefy. */
    data object NonEUnBackup : EsitoMonefy
}

/**
 * Da byte cifrati a byte in chiaro, o null se non sono un backup di Monefy.
 *
 * **Non lancia mai**, per la stessa ragione di `leggiAnnuncio` (regola 30): il
 * file arriva da fuori, l'ha scelto l'utente da un selettore che accetta
 * qualunque cosa, e "hai scelto il file sbagliato" e' un caso normale, non
 * eccezionale. Un'eccezione qui sarebbe l'app che cade perche' qualcuno ha
 * toccato una foto invece di un backup.
 *
 * Il controllo sulla firma SQLite non e' un di piu': con AES *qualunque* file
 * si "decifra" in qualcosa: se il padding per caso torna, si otterrebbe un
 * blocco di byte a caso che verrebbe passato a SQLite. Meglio riconoscerlo qui,
 * dove si puo' ancora dire perche'.
 */
fun decifraMonefy(cifrato: ByteArray): ByteArray? {
    // Un backup vero e' grande decine di kB; sotto un blocco non c'e' niente da
    // decifrare, e Cipher lancerebbe invece di dire di no.
    if (cifrato.isEmpty() || cifrato.size % 16 != 0) return null

    val chiaro = try {
        Cipher.getInstance(ALGORITMO)
            .apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(CHIAVE_MONEFY.toByteArray(), "AES")) }
            .doFinal(cifrato)
    } catch (_: Exception) {
        // BadPaddingException se la chiave non e' quella, IllegalBlockSize se la
        // lunghezza non torna, e qualunque cosa lanci il provider di turno.
        // Sono tutte lo stesso fatto: non e' un backup di Monefy.
        return null
    }

    if (chiaro.size < FIRMA_SQLITE.size) return null
    for (i in FIRMA_SQLITE.indices) {
        if (chiaro[i] != FIRMA_SQLITE[i]) return null
    }
    return chiaro
}

/** Una categoria come la scrive Monefy. */
data class CategoriaMonefy(
    val id: String,
    val titolo: String,
    /** "Expense" o "Income". E' qui che Monefy tiene il verso, non sull'importo. */
    val tipo: String
)

/**
 * Quanti millesimi stanno in un centesimo.
 *
 * **La colonna di Monefy si chiama `amountCents` e non contiene centesimi.**
 * Contiene millesimi: un caffe' da 1,20 e' 1200, non 120. Non e' un dettaglio
 * da poco — crederci sulla parola moltiplica per dieci ogni importo importato,
 * ed e' successo davvero: il primo import ha messo in archivio una piadina da
 * 83 euro senza che niente desse errore, perche' 8300 e' un numero
 * perfettamente valido.
 *
 * Come ci si accorge, visto che nessun test lo puo' sapere da solo: si guardano
 * i dati veri accanto alle loro note. Su 65 operazioni erano **tutte e 65**
 * divisibili per dieci, e i prezzi finivano per ",99" solo dividendo per mille
 * ("Brawl pass" 7990 = 7,99 e non 79,90). Un listino che finisce tre volte per
 * ",90" non esiste.
 *
 * Non ci si fida nemmeno di `Currency.minorUnits`, che per l'euro dice 2: e'
 * la valuta a dirlo, non il modo in cui Monefy scrive i suoi numeri.
 */
private const val MILLESIMI_PER_CENTESIMO = 10L

/**
 * Da millesimi di Monefy a centesimi nostri, arrotondando.
 *
 * Arrotonda invece di troncare perche' un troncamento perde sempre nella stessa
 * direzione: su mille operazioni sarebbe un saldo piu' basso di qualche euro
 * senza una riga che lo spieghi. Nei dati veri non capita mai — il millesimo e'
 * sempre zero — ma "non capita mai" non e' una garanzia scritta da nessuna
 * parte, e qui il costo di essere prudenti e' una riga.
 *
 * Aritmetica intera e non `/ 10.0`: sui soldi i Double non si usano (regola 2).
 */
internal fun centesimiDaMonefy(millesimi: Long): Long {
    val assoluto = kotlin.math.abs(millesimi)
    val arrotondato = (assoluto + MILLESIMI_PER_CENTESIMO / 2) / MILLESIMI_PER_CENTESIMO
    return if (millesimi < 0) -arrotondato else arrotondato
}

/** Un'operazione come la scrive Monefy. */
data class TransazioneMonefy(
    val categoriaId: String?,
    /**
     * Sempre **positivo**, anche per le spese: il verso lo da' la categoria.
     * E' lo stesso schema di PiggySave (vedi Movimento.kt), per una volta.
     *
     * In **millesimi**, non in centesimi: vedi MILLESIMI_PER_CENTESIMO. Il campo
     * si chiama cosi' apposta, perche' la colonna da cui viene ha un nome che
     * dice un'altra cosa e non deve poter trarre in inganno due volte.
     */
    val millesimi: Long,
    /** Millisecondi dall'epoca. Non e' un giorno: e' un istante. */
    val quandoMillis: Long,
    val nota: String,
    /** Valorizzato se l'operazione e' stata cancellata: allora non esiste piu'. */
    val cancellata: Boolean,
    /**
     * Se il conto su cui sta e' in una valuta diversa da quella base.
     *
     * Monefy salva gli importi nella valuta del conto: 5000 su un conto in yen
     * sono cinquanta yen, non cinquanta euro. PiggySave conosce un solo tipo di
     * soldi, quindi importarle insieme sommerebbe numeri che non si sommano.
     */
    val valutaDiversa: Boolean = false,
    /** L'id del conto di Monefy su cui sta. */
    val contoId: String? = null
)

/** Un conto come lo scrive Monefy. */
data class ContoMonefy(
    val id: String,
    val nome: String,
    /** In millesimi, come tutto in Monefy: vedi MILLESIMI_PER_CENTESIMO. */
    val millesimiIniziali: Long,
    /** Cancellato: Monefy lo ha tolto, ma le sue operazioni possono essere ancora vive. */
    val cancellato: Boolean = false,
    /** Disattivato: il suo "archiviato". */
    val disattivato: Boolean = false,
    val valutaDiversa: Boolean = false
)

/** Un trasferimento come lo scrive Monefy, in una tabella sua. */
data class TrasferimentoMonefy(
    val daContoId: String?,
    val aContoId: String?,
    /**
     * In millesimi, per analogia con le operazioni. **Non e' verificato sui
     * dati veri**: il backup su cui e' stato scritto questo codice non aveva
     * nessun trasferimento (regola 37). Se un giorno un import desse importi
     * dieci volte troppo grandi solo sui trasferimenti, il posto e' questo.
     */
    val millesimi: Long,
    val quandoMillis: Long,
    val nota: String,
    val cancellato: Boolean,
    val valutaDiversa: Boolean = false
)

/**
 * I conti di Monefy come li deve conoscere l'import.
 *
 * Quelli in un'altra valuta restano fuori: le loro operazioni si scartano (vedi
 * righeDaMonefy), e un saldo di partenza in yen sommato agli euro sarebbe un
 * numero sbagliato. Un conto cancellato perde il saldo di partenza, come prima
 * che i conti esistessero: e' il conto di un viaggio finito. Resta pero' come
 * conto archiviato, perche' le sue operazioni possono essere ancora vive e
 * devono stare da qualche parte che abbia il suo nome.
 */
fun contiDaMonefy(conti: List<ContoMonefy>): List<ContoDichiarato> =
    conti.filterNot { it.valutaDiversa }.map { conto ->
        ContoDichiarato(
            nome = conto.nome.trim(),
            saldoInizialeCentesimi = if (conto.cancellato) 0L else centesimiDaMonefy(conto.millesimiIniziali),
            archiviato = conto.cancellato || conto.disattivato
        )
    }

/**
 * Da righe di Monefy a righe pronte per `importaOperazioni`.
 *
 * E' una funzione pura e sta separata dalla lettura del database apposta: aprire
 * un SQLite passa da `android.database`, che in un test JVM e' un guscio vuoto
 * (regola 26). Cosi' la parte che decide — verso, giorno, categoria — si prova
 * sul PC, e quella che non si puo' provare si riduce a tre query.
 *
 * **Il giorno si ricava nel fuso locale** (regola 29). Monefy salva un istante;
 * "la spesa di martedi'" vuol dire martedi' dove stava chi l'ha fatta. Con
 * l'emulatore su GMT uno sbaglio qui sarebbe invisibile, ed e' esattamente il
 * genere di errore che sposta una spesa di un giorno per sempre.
 */
fun righeDaMonefy(
    categorie: List<CategoriaMonefy>,
    transazioni: List<TransazioneMonefy>,
    zona: ZoneId = ZoneId.systemDefault(),
    conti: List<ContoMonefy> = emptyList(),
    trasferimenti: List<TrasferimentoMonefy> = emptyList()
): LetturaCsv {
    val perId = categorie.associateBy { it.id }
    // Un conto che non si trova da' un nome vuoto, cioe' il conto principale:
    // e' l'operazione che conta, e perderla perche' manca il suo conto
    // sarebbe peggio che metterla nel posto di tutti.
    val nomeConto = conti.associate { it.id to it.nome.trim() }
    val righe = mutableListOf<RigaImportata>()
    val scartate = mutableListOf<String>()

    transazioni.forEachIndexed { indice, t ->
        // Le cancellate restano nel file con una data di cancellazione: e' cosi'
        // che Monefy si sincronizza. Per noi sono operazioni che l'utente ha
        // gia' deciso di non avere, e reimportarle sarebbe resuscitarle.
        if (t.cancellata) return@forEachIndexed

        val categoria = t.categoriaId?.let { perId[it] }
        val centesimi = centesimiDaMonefy(t.millesimi)
        when {
            // Dopo la conversione e non prima: un importo di pochi millesimi
            // arrotonda a zero, e zero centesimi non e' un'operazione.
            centesimi <= 0L ->
                scartate.add("operazione ${indice + 1}: importo a zero")
            // Si scarta e si dice, invece di importarla come se fossero euro:
            // un importo in un'altra valuta trattato come questa non e' un dato
            // impreciso, e' un numero sbagliato che nessuno potra' piu'
            // riconoscere guardando l'elenco.
            t.valutaDiversa ->
                scartate.add("operazione ${indice + 1}: valuta diversa da quella base")
            // Senza categoria non si sa nemmeno se erano soldi entrati o usciti:
            // indovinarlo vorrebbe dire, una volta su due, un saldo sbagliato
            // del doppio dell'importo.
            categoria == null ->
                scartate.add("operazione ${indice + 1}: categoria sconosciuta")
            else -> righe.add(
                RigaImportata(
                    giorno = t.quandoMillis.giornoLocale(zona),
                    tipo = if (categoria.tipo.equals("Income", ignoreCase = true)) {
                        Tipo.ENTRATA
                    } else {
                        // Tutto il resto e' un'uscita. Non e' pigrizia: se un
                        // giorno Monefy aggiungesse un tipo nuovo, contarlo per
                        // uscita al massimo mostra una spesa di troppo, che si
                        // nota; contarlo per entrata gonfierebbe il saldo di
                        // soldi mai visti, che non si nota (vedi Backup.kt).
                        Tipo.USCITA
                    },
                    categoria = categoria.titolo.trim(),
                    importoCentesimi = centesimi,
                    nota = t.nota.trim(),
                    conto = t.contoId?.let { nomeConto[it] }.orEmpty()
                )
            )
        }
    }

    trasferimenti.forEachIndexed { indice, t ->
        if (t.cancellato) return@forEachIndexed

        // abs(): il segno di un trasferimento non e' verificato sui dati veri
        // (vedi TrasferimentoMonefy), e il verso lo dicono comunque i due conti.
        val centesimi = kotlin.math.abs(centesimiDaMonefy(t.millesimi))
        val da = t.daContoId?.let { nomeConto[it] }
        val a = t.aContoId?.let { nomeConto[it] }
        when {
            centesimi == 0L ->
                scartate.add("trasferimento ${indice + 1}: importo a zero")
            t.valutaDiversa ->
                scartate.add("trasferimento ${indice + 1}: valuta diversa da quella base")
            // Qui non si ripiega sul principale come per le operazioni: un
            // trasferimento con un capo sbagliato sposterebbe soldi da o verso
            // un conto che non c'entra.
            da.isNullOrBlank() || a.isNullOrBlank() ->
                scartate.add("trasferimento ${indice + 1}: conto sconosciuto")
            da.equals(a, ignoreCase = true) ->
                scartate.add("trasferimento ${indice + 1}: dallo stesso conto allo stesso conto")
            else -> righe.add(
                RigaImportata(
                    giorno = t.quandoMillis.giornoLocale(zona),
                    tipo = Tipo.TRASFERIMENTO,
                    categoria = "",
                    importoCentesimi = centesimi,
                    nota = t.nota.trim(),
                    conto = da,
                    contoDestinazione = a
                )
            )
        }
    }

    return LetturaCsv(righe, scartate)
}

/**
 * Apre il file scelto e ne tira fuori le righe.
 *
 * **Questa e' la parte che non si prova sulla JVM**, ed e' ridotta al minimo
 * apposta: decifra, scrive, interroga, cancella. Tutte le decisioni stanno in
 * `righeDaMonefy`, che e' pura.
 *
 * *Perche' un file temporaneo:* SQLite apre percorsi, non array di byte. Non
 * esiste modo di dargli un database che sta in memoria e basta.
 *
 * *Perche' va cancellato subito:* quel file e' la storia finanziaria completa
 * dell'utente **in chiaro**. Lasciarlo nella cache vorrebbe dire che il backup,
 * che Monefy aveva cifrato, resta in giro decifrato per sempre. Il `finally`
 * c'e' perche' vale anche quando qualcosa va storto a meta'.
 */
fun leggiBackupMonefy(
    cifrato: ByteArray,
    cartellaTemporanea: File,
    zona: ZoneId = ZoneId.systemDefault()
): EsitoMonefy {
    val chiaro = decifraMonefy(cifrato) ?: return EsitoMonefy.NonEUnBackup

    val temporaneo = File.createTempFile("monefy", ".db", cartellaTemporanea)
    return try {
        temporaneo.writeBytes(chiaro)
        val db = SQLiteDatabase.openDatabase(
            temporaneo.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        db.use { leggiDa(it, zona) }
    } catch (_: SQLiteException) {
        // Decifrato bene ma dentro non c'e' lo schema che ci aspettiamo: un
        // backup di un'app diversa, o di una versione di Monefy troppo lontana.
        EsitoMonefy.NonEUnBackup
    } finally {
        temporaneo.delete()
    }
}

private fun leggiDa(db: SQLiteDatabase, zona: ZoneId): EsitoMonefy {
    val categorie = db.rawQuery(
        "SELECT _id, title, categoryType FROM categories",
        null
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(CategoriaMonefy(c.getString(0), c.getString(1) ?: "", c.getString(2) ?: ""))
            }
        }
    }

    // I conti che NON sono nella valuta base. Quasi sempre e' un insieme vuoto,
    // e allora il controllo piu' sotto non toglie niente a nessuno.
    val contiInAltraValuta = db.rawQuery(
        """
        SELECT a._id FROM accounts a
        JOIN Currency c ON c._id = a.currencyId
        WHERE c.isBase = 0
        """.trimIndent(),
        null
    ).use { c ->
        buildSet {
            while (c.moveToNext()) add(c.getString(0))
        }
    }

    val transazioni = db.rawQuery(
        // ORDER BY createdOn: i numeri di riga negli scarti devono corrispondere
        // a un ordine che l'utente possa ritrovare, e "in ordine di data" e'
        // l'unico che significhi qualcosa fuori dal database.
        "SELECT category_id, amountCents, createdOn, note, deletedOn, account_id " +
            "FROM transactions ORDER BY createdOn",
        null
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    TransazioneMonefy(
                        categoriaId = c.getString(0),
                        millesimi = c.getLong(1),
                        quandoMillis = c.getLong(2),
                        nota = c.getString(3) ?: "",
                        // isNull e non "== 0": Monefy ci scrive un istante, e
                        // una riga cancellata a mezzanotte del 1970 non esiste.
                        cancellata = !c.isNull(4),
                        valutaDiversa = c.getString(5) in contiInAltraValuta,
                        contoId = c.getString(5)
                    )
                )
            }
        }
    }

    val conti = db.rawQuery(
        "SELECT _id, title, initialAmountCents, deletedOn, disabledOn FROM accounts",
        null
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                add(
                    ContoMonefy(
                        id = c.getString(0),
                        nome = c.getString(1) ?: "",
                        // Anche qui la colonna dice "Cents" e contiene millesimi.
                        millesimiIniziali = c.getLong(2),
                        cancellato = !c.isNull(3),
                        disattivato = !c.isNull(4),
                        valutaDiversa = c.getString(0) in contiInAltraValuta
                    )
                )
            }
        }
    }

    // Colonne provate sul file vero prima di scriverle (regola 34): accountFrom,
    // accountTo, amountCents, createdOn, note, deletedOn.
    val trasferimenti = db.rawQuery(
        "SELECT accountFrom, accountTo, amountCents, createdOn, note, deletedOn " +
            "FROM transfers ORDER BY createdOn",
        null
    ).use { c ->
        buildList {
            while (c.moveToNext()) {
                val da = c.getString(0)
                val a = c.getString(1)
                add(
                    TrasferimentoMonefy(
                        daContoId = da,
                        aContoId = a,
                        millesimi = c.getLong(2),
                        quandoMillis = c.getLong(3),
                        nota = c.getString(4) ?: "",
                        cancellato = !c.isNull(5),
                        valutaDiversa = da in contiInAltraValuta || a in contiInAltraValuta
                    )
                )
            }
        }
    }

    return EsitoMonefy.Letto(
        lettura = righeDaMonefy(categorie, transazioni, zona, conti, trasferimenti),
        conti = contiDaMonefy(conti)
    )
}
