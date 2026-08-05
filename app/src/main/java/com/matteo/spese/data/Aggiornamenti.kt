package com.matteo.spese.data

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/**
 * Sapere se e' uscita una versione nuova, senza passare dal Play Store.
 *
 * L'app chiede a un solo indirizzo (`BuildConfig.URL_AGGIORNAMENTI`) un file
 * JSON che descrive l'ultima versione pubblicata. Se il numero e' piu' alto di
 * quello installato, scarica l'APK indicato li' dentro e lo passa
 * all'installer di sistema.
 *
 * Il file dell'annuncio e' fatto cosi':
 *
 * ```json
 * {
 *   "versionCode": 2,
 *   "versionName": "1.1",
 *   "apk": "https://github.com/utente/spese/releases/download/v1.1/spese-1.1.apk",
 *   "sha256": "3f786850e387550fdab836ed7e6dc881de23001b...",
 *   "note": "Il calendario non apre piu' sul giorno prima."
 * }
 * ```
 *
 * **Perche' l'impronta.** Senza Play Store non c'e' nessuno che garantisca che
 * il file arrivato sia quello pubblicato. HTTPS protegge il trasporto, ma non
 * dice niente sul contenuto: un mirror sbagliato, una release rifatta a meta',
 * un download troncato passano lo stesso. Lo `sha256` sta nell'annuncio, viene
 * calcolato sui byte davvero scritti su disco e se non combacia l'APK si butta
 * senza nemmeno proporlo.
 *
 * Non e' una protezione contro chi controlla il server — quello potrebbe
 * cambiare annuncio e impronta insieme. Contro quello vale la firma: Android
 * installa l'aggiornamento solo se e' firmato con la stessa chiave dell'app
 * gia' presente, e quella chiave non sta sul server.
 */
@Serializable
data class Aggiornamento(
    val versionCode: Int,
    val versionName: String,
    val apk: String,
    val sha256: String,
    val note: String = ""
)

/** Cosa si e' capito dall'annuncio. */
sealed interface EsitoControllo {
    /** C'e' una versione piu' recente, e l'annuncio e' sensato. */
    data class Disponibile(val aggiornamento: Aggiornamento) : EsitoControllo

    /** L'annuncio parla di una versione che abbiamo gia', o piu' vecchia. */
    data object GiaAggiornata : EsitoControllo

    /** Non e' un annuncio: JSON rotto, campi mancanti, impronta malformata. */
    data object Illeggibile : EsitoControllo

    /** L'annuncio c'e' ma manda a prendere l'APK da un indirizzo non cifrato. */
    data object NonSicuro : EsitoControllo
}

/**
 * `ignoreUnknownKeys`: un'app vecchia deve poter leggere un annuncio scritto da
 * una versione futura che ha aggiunto un campo. Senza, il giorno in cui
 * all'annuncio si aggiunge una riga, tutte le installazioni in giro
 * smetterebbero di vedere gli aggiornamenti — cioe' proprio quelle che ne hanno
 * piu' bisogno, e senza nessun modo di rimediare a distanza.
 */
private val JSON = Json { ignoreUnknownKeys = true }

/**
 * Legge l'annuncio e decide se c'e' qualcosa da fare.
 *
 * Non lancia mai: qualunque cosa arrivi dalla rete e' testo di provenienza
 * ignota, e un'eccezione qui diventerebbe un crash all'avvio dell'app per colpa
 * di un file scritto male su un server.
 */
fun leggiAnnuncio(testo: String, versioneInstallata: Int): EsitoControllo {
    val annuncio = try {
        JSON.decodeFromString<Aggiornamento>(testo.senzaBom())
    } catch (e: SerializationException) {
        return EsitoControllo.Illeggibile
    } catch (e: IllegalArgumentException) {
        return EsitoControllo.Illeggibile
    }

    // Prima il confronto: se e' una versione che abbiamo gia', com'e' scritto il
    // resto non ci riguarda, e non ha senso lamentarsi di un indirizzo che non
    // andremo comunque a chiedere.
    if (annuncio.versionCode <= versioneInstallata) return EsitoControllo.GiaAggiornata

    // http:// vorrebbe dire scaricare da chiunque stia sulla stessa rete wi-fi
    // un file che poi si chiede all'utente di installare. Si rifiuta e basta.
    if (!annuncio.apk.startsWith("https://")) return EsitoControllo.NonSicuro

    if (!annuncio.sha256.matches(IMPRONTA_VALIDA)) return EsitoControllo.Illeggibile
    if (annuncio.versionName.isBlank()) return EsitoControllo.Illeggibile

    return EsitoControllo.Disponibile(annuncio)
}

/**
 * Toglie il segno invisibile che Windows mette in testa ai file di testo.
 *
 * Il BOM (U+FEFF) e' tre byte che non si vedono e che non fanno parte del JSON:
 * un parser trova un carattere inatteso alla posizione 0 e rifiuta tutto. Non
 * e' un caso teorico — e' successo con il primo annuncio prodotto da
 * `rilascia.ps1`, perche' `Set-Content -Encoding utf8` di PowerShell 5.1 lo
 * scrive sempre.
 *
 * Lo script adesso non lo mette piu', ma il perdono resta qui lo stesso: il
 * file dell'annuncio puo' essere scritto a mano, da un altro editor o da un
 * altro sistema, e un aggiornamento che non parte per un carattere invisibile
 * e' un pomeriggio buttato via.
 */
private fun String.senzaBom(): String = trimStart(BOM).trim()

/**
 * Il carattere U+FEFF, scritto come numero e non come carattere.
 *
 * Messo nel sorgente per quello che e' — un carattere invisibile — sarebbe una
 * riga in cui non si vede niente fra le virgolette, e prima o poi qualcuno lo
 * cancellerebbe pulendo gli spazi senza accorgersene.
 */
private val BOM = 0xFEFF.toChar()

/** 64 cifre esadecimali: la forma di uno SHA-256. Maiuscole o minuscole. */
private val IMPRONTA_VALIDA = Regex("[0-9a-fA-F]{64}")

/**
 * Confronta due impronte.
 *
 * `equals` non basta: una arriva da un file scritto a mano, e "3F78..." e
 * "3f78..." sono la stessa impronta. Farlo a mano nel punto dove si decide se
 * installare e' il genere di riga che si sbaglia una volta sola.
 */
fun impronteUguali(attesa: String, trovata: String): Boolean =
    attesa.equals(trovata, ignoreCase = true)

/**
 * Il nome con cui l'APK scaricato si ferma nella cache.
 *
 * Col versionCode dentro, e non un "aggiornamento.apk" fisso: cosi' due
 * versioni diverse non possono finire nello stesso file, e un download
 * interrotto non lascia in giro un file che sembra quello nuovo.
 */
fun nomeFileApk(versionCode: Int): String = "piggysave-$versionCode.apk"

/**
 * Un calcolatore di SHA-256 che si alimenta un pezzo per volta.
 *
 * Serve cosi' e non come `impronta(byte: ByteArray)` perche' l'APK si scrive su
 * disco mentre lo si scarica: tenerlo tutto in memoria per poi passarlo intero
 * a una funzione vorrebbe dire caricare qualche decina di megabyte nella
 * heap dell'app, quando invece i byte passano di qui una volta sola, mentre
 * scorrono.
 */
class Impronta {
    private val digest = MessageDigest.getInstance("SHA-256")

    /**
     * [quanti] e non tutto il buffer: l'ultima lettura di un download ne riempie
     * solo l'inizio, e il resto sono gli avanzi del giro precedente. Contarli
     * darebbe un'impronta diversa da quella del file scritto su disco, e ogni
     * aggiornamento verrebbe rifiutato per un errore che non esiste.
     */
    fun aggiungi(byte: ByteArray, quanti: Int) = digest.update(byte, 0, quanti)

    /**
     * Il risultato si calcola una volta e resta.
     *
     * `MessageDigest.digest()` **azzera** l'oggetto: chiamandolo due volte, la
     * seconda risposta e' l'impronta di zero byte. Sarebbe un guasto silenzioso
     * e di quelli che non si spiegano — un APK scaricato bene verrebbe scartato
     * per impronta sbagliata solo perche' qualcuno ha letto il valore due volte,
     * magari solo per scriverlo in un log.
     */
    private val calcolata: String by lazy {
        digest.digest().joinToString("") { b ->
            // toString(16) su un Byte negativo darebbe "-3a": il byte va prima
            // riportato a 0..255, e poi imbottito a due cifre.
            (b.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
    }

    /** In esadecimale minuscolo, la forma in cui la scrivono sha256sum e certutil. */
    fun risultato(): String = calcolata
}
