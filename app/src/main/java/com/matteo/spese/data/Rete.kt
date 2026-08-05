package com.matteo.spese.data

import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * L'unico punto dell'app che parla con la rete.
 *
 * E' un'interfaccia, come i DAO, per lo stesso motivo: cosi'
 * `AggiornamentiViewModel` si prova sulla JVM con una rete finta che
 * restituisce il testo che decide il test, senza un server acceso ne' un
 * telefono. Chi la implementa davvero e' [ReteHttp], qui sotto.
 *
 * Le spese non escono mai da qui: passano solo il file che annuncia le versioni
 * e l'APK. Il resto dell'app non conosce questa interfaccia.
 */
interface Rete {

    /** Scarica un file di testo breve (l'annuncio). */
    suspend fun testo(indirizzo: String): String

    /**
     * Scarica un file in [destinazione] e restituisce l'impronta SHA-256 dei
     * byte che ha scritto.
     *
     * L'impronta la calcola chi scarica, non chi legge dopo: i byte passano una
     * volta sola, e rileggere da disco un file da venti megabyte per fare un
     * conto che si poteva fare mentre scorrevano e' lavoro doppio.
     *
     * [onProgresso] riceve un valore fra 0 e 1, oppure -1 quando il server non
     * dichiara quanto e' lungo il file e non c'e' modo di saperlo.
     */
    suspend fun scarica(
        indirizzo: String,
        destinazione: File,
        onProgresso: (Float) -> Unit
    ): String
}

/**
 * La rete vera, con `HttpURLConnection`.
 *
 * Senza librerie: sono due chiamate in tutto e OkHttp o Ktor porterebbero
 * dentro l'APK qualche centinaio di kilobyte per risparmiare venti righe. La
 * differenza si vede proprio qui, in un'app che l'aggiornamento se lo scarica
 * da sola.
 */
class ReteHttp : Rete {

    override suspend fun testo(indirizzo: String): String {
        val connessione = apri(indirizzo)
        try {
            val byte = connessione.inputStream.use { it.leggiAlMassimo(MASSIMO_ANNUNCIO) }
            return byte.decodeToString()
        } finally {
            connessione.disconnect()
        }
    }

    override suspend fun scarica(
        indirizzo: String,
        destinazione: File,
        onProgresso: (Float) -> Unit
    ): String {
        val connessione = apri(indirizzo)
        val impronta = Impronta()
        try {
            // contentLengthLong e non contentLength: un Int si ferma a 2 GB, e
            // anche se un APK non ci arriva, il campo puo' contenere qualunque
            // cosa dica il server.
            val totale = connessione.contentLengthLong
            var scritti = 0L

            // -1 subito: se il server non dice la lunghezza, la UI deve saperlo
            // prima che il download finisca, non dopo.
            onProgresso(if (totale > 0) 0f else INDETERMINATO)

            destinazione.parentFile?.mkdirs()
            connessione.inputStream.use { entrata ->
                destinazione.outputStream().use { uscita ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        // Se l'utente ha chiuso la schermata o annullato, la
                        // coroutine e' gia' morta: senza questo controllo il
                        // download continuerebbe a scrivere su disco per conto
                        // suo fino alla fine del file.
                        coroutineContext.ensureActive()

                        val letti = entrata.read(buffer)
                        if (letti < 0) break

                        scritti += letti
                        if (scritti > MASSIMO_APK) {
                            throw IOException("file troppo grande: $scritti byte")
                        }

                        uscita.write(buffer, 0, letti)
                        impronta.aggiungi(buffer, letti)

                        if (totale > 0) {
                            // coerceIn perche' il totale dichiarato puo' non
                            // corrispondere ai byte che arrivano davvero, e una
                            // barra al 130% e' peggio di una barra ferma.
                            onProgresso((scritti.toFloat() / totale).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            return impronta.risultato()
        } finally {
            connessione.disconnect()
        }
    }

    /**
     * Apre la connessione e si assicura che il server abbia risposto "va bene".
     *
     * Senza il controllo sul codice, una pagina di errore — il 404 di GitHub
     * quando la release non c'e' — verrebbe scaricata e salvata come se fosse
     * l'APK: un file da poche centinaia di byte, con l'impronta sbagliata, e
     * un messaggio che parla di impronta invece che di file inesistente.
     */
    private fun apri(indirizzo: String): HttpURLConnection {
        require(indirizzo.startsWith("https://")) { "solo https: $indirizzo" }

        val connessione = URL(indirizzo).openConnection() as HttpURLConnection
        connessione.connectTimeout = ATTESA_CONNESSIONE
        connessione.readTimeout = ATTESA_LETTURA
        // Vale per i rimandi fra https e https, che e' il caso di GitHub:
        // /releases/latest/download/ rimanda al file vero su un altro dominio.
        // Un rimando da https a http non lo segue mai, per scelta della JVM, ed
        // e' esattamente cio' che vogliamo.
        connessione.instanceFollowRedirects = true

        val codice = connessione.responseCode
        if (codice !in 200..299) {
            connessione.disconnect()
            throw IOException("il server ha risposto $codice")
        }
        return connessione
    }
}

/**
 * Legge tutto, ma non oltre [tetto].
 *
 * `readBytes()` di Kotlin legge fino alla fine e basta: la sua vecchia versione
 * con un numero prendeva una *stima* per dimensionare il buffer, non un limite,
 * e usarla come tetto e' un errore che non da' nessun segno finche' dall'altra
 * parte non c'e' un flusso che non finisce mai.
 */
private fun java.io.InputStream.leggiAlMassimo(tetto: Int): ByteArray {
    val raccolto = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (true) {
        val letti = read(buffer)
        if (letti < 0) break
        if (raccolto.size() + letti > tetto) throw IOException("risposta troppo lunga")
        raccolto.write(buffer, 0, letti)
    }
    return raccolto.toByteArray()
}

/** Il valore di progresso che significa "non si sa quanto manca". */
const val INDETERMINATO = -1f

/**
 * Quanto si accetta di leggere.
 *
 * Non e' pignoleria: sono due file presi da un indirizzo, e un indirizzo puo'
 * rispondere con un flusso infinito. Senza un tetto, l'annuncio riempirebbe la
 * memoria e l'APK il disco del telefono.
 */
private const val MASSIMO_ANNUNCIO = 64 * 1024
private const val MASSIMO_APK = 200L * 1024 * 1024

private const val BUFFER = 16 * 1024
private const val ATTESA_CONNESSIONE = 15_000
private const val ATTESA_LETTURA = 30_000
