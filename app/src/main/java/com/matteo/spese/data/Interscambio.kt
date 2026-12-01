package com.matteo.spese.data

import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * Portare le operazioni fuori dall'app e riportarcele dentro, anche da app
 * diverse.
 *
 * Il CSV e' il minimo comune denominatore: lo apre un foglio di calcolo, lo
 * legge un'altra app di spese, e fra dieci anni sara' ancora leggibile. Non
 * porta pero' con se' icone, colori e ricorrenze: per quelle c'e' il backup
 * completo, che e' un'altra cosa e serve a un altro scopo.
 */

/**
 * L'intestazione dei file che scriviamo noi. In italiano, come tutto il resto.
 *
 * Le colonne dei conti stanno in fondo e non accanto al tipo: cosi' un file
 * scritto prima che esistessero ha le stesse colonne nello stesso ordine,
 * solo due di meno, e chi lo legge a occhio in un foglio di calcolo ritrova le
 * cose dove le aveva lasciate. In lettura comunque non conta l'ordine (vedi
 * indiceDi).
 */
internal val COLONNE = listOf("data", "tipo", "categoria", "importo", "nota", "conto", "conto_arrivo")

private val ISO = DateTimeFormatter.ISO_LOCAL_DATE

/**
 * I formati di data che accettiamo leggendo.
 *
 * ISO per primo, che e' l'unico non ambiguo. Poi quelli che usano le altre app:
 * `dd/MM/yyyy` prima di `MM/dd/yyyy` perche' qui si esporta da un telefono
 * italiano, e fra i due non esiste modo di distinguerli guardando "05/08/2026".
 * L'ordine e' quindi una scelta, non un dettaglio: sbagliarlo sposta le spese
 * di mesi interi senza dare errore.
 */
private val FORMATI_DATA = listOf(
    ISO,
    DateTimeFormatter.ofPattern("dd/MM/yyyy"),
    DateTimeFormatter.ofPattern("d/M/yyyy"),
    DateTimeFormatter.ofPattern("dd-MM-yyyy"),
    DateTimeFormatter.ofPattern("dd.MM.yyyy")
)

/**
 * Come si scrive un importo in una riga: con il punto, e positivo tranne che
 * per una rettifica, che il segno ce l'ha nel database e lo porta anche qui.
 */
private fun importoPerCsv(centesimi: Long): String =
    BigDecimal.valueOf(centesimi, 2).toPlainString()

/**
 * Tutte le operazioni in un CSV.
 *
 * La data e' in ISO e non nel formato italiano: "2026-08-05" non si puo'
 * fraintendere, "05/08/2026" si', e chi riapre il file fra due anni in un'altra
 * app non ha modo di sapere quale dei due era.
 */
fun esportaCsv(
    movimenti: List<Movimento>,
    categorie: List<Categoria>,
    conti: List<Conto>,
    zona: java.time.ZoneId = java.time.ZoneId.systemDefault()
): String {
    val nomePerId = categorie.associate { it.id to it.nome }
    // Il conto per nome e non per id, come la categoria: l'id non vuol dire
    // niente fuori da questo database, e reimportando altrove si ritroverebbe
    // appiccicato al conto sbagliato.
    val contoPerId = conti.associate { it.id to it.nome }
    return buildString {
        append(rigaCsv(COLONNE)).append('\n')
        movimenti
            .sortedWith(compareBy({ it.data }, { it.id }))
            .forEach { m ->
                append(
                    rigaCsv(
                        listOf(
                            m.data.giornoLocale(zona).format(ISO),
                            // when e non if/else: un trasferimento scritto
                            // come "accredito" rientrerebbe come soldi
                            // arrivati da fuori.
                            when (m.tipo) {
                                Tipo.USCITA -> "addebito"
                                Tipo.ENTRATA -> "accredito"
                                Tipo.TRASFERIMENTO -> "trasferimento"
                                // "rettifica" e non "accredito" o "addebito":
                                // un'altra app la leggerebbe come una spesa o
                                // un'entrata vera, e reimportata qui finirebbe
                                // nei totali del mese, cioe' proprio dove la
                                // rettifica esiste per non stare.
                                Tipo.RETTIFICA -> "rettifica"
                            },
                            m.categoriaId?.let { nomePerId[it] } ?: "",
                            importoPerCsv(m.importoCentesimi),
                            m.nota,
                            contoPerId[m.contoId].orEmpty(),
                            m.contoDestinazioneId?.let { contoPerId[it] }.orEmpty()
                        )
                    )
                ).append('\n')
            }
    }
}

/** Una riga letta da un file, prima di diventare un'operazione vera. */
data class RigaImportata(
    val giorno: LocalDate,
    val tipo: Tipo,
    /** Il nome scritto nel file, non un id: la categoria potrebbe non esistere. */
    val categoria: String,
    val importoCentesimi: Long,
    val nota: String,
    /**
     * Il nome del conto come scritto nel file, non un id: come la categoria,
     * potrebbe non esistere ancora. Vuoto vuol dire "non lo dice", e finisce
     * nel conto principale: e' il caso di ogni file scritto prima che i conti
     * esistessero, e di quelli di altre app che i conti non li hanno.
     *
     * Per un trasferimento e' il conto da cui partono i soldi.
     */
    val conto: String = "",
    /** Solo per un trasferimento: il conto in cui arrivano. */
    val contoDestinazione: String = ""
)

/** Cosa e' venuto fuori dalla lettura di un file. */
data class LetturaCsv(
    val righe: List<RigaImportata> = emptyList(),
    /** Le righe che non si e' riusciti a leggere, col numero e il motivo. */
    val scartate: List<String> = emptyList()
)

/**
 * Riconosce le colonne dall'intestazione.
 *
 * Non si va per posizione: le app mettono le colonne in ordini diversi, e una
 * colonna in piu' in mezzo sposterebbe tutto senza che nessuno se ne accorga.
 * I nomi accettati comprendono quelli italiani (i nostri) e quelli inglesi
 * usati da Monefy e simili.
 */
private fun indiceDi(intestazione: List<String>, vararg nomi: String): Int =
    intestazione.indexOfFirst { colonna ->
        nomi.any { it.equals(colonna.trim(), ignoreCase = true) }
    }

/**
 * Legge un importo scritto in uno qualunque dei modi in cui la gente scrive i
 * soldi: `12.50`, `12,50`, `-12,50`, `1.234,56`, `1,234.56`, `€ 12,50`.
 *
 * Restituisce il valore assoluto e, a parte, se era negativo: il segno lo
 * useremo per capire il verso, perche' molte app (Monefy fra queste) non hanno
 * una colonna "tipo" e scrivono le uscite col meno davanti.
 */
internal fun leggiImporto(testo: String): Pair<Long, Boolean>? {
    val ripulito = testo.trim()
        .replace(" ", "")   // spazio unificatore, arriva dai fogli di calcolo
        .replace(" ", "")
        .filter { it.isDigit() || it == ',' || it == '.' || it == '-' || it == '+' }
    if (ripulito.isBlank()) return null

    val negativo = ripulito.startsWith("-")
    var n = ripulito.removePrefix("-").removePrefix("+")

    // Quale fra punto e virgola e' il separatore dei decimali: l'ULTIMO dei due
    // che compare. "1.234,56" e "1,234.56" valgono lo stesso numero e si
    // distinguono solo cosi'; guardare il primo darebbe milleduecento volte
    // l'importo giusto.
    val ultimaVirgola = n.lastIndexOf(',')
    val ultimoPunto = n.lastIndexOf('.')
    n = when {
        ultimaVirgola > ultimoPunto -> n.replace(".", "").replace(',', '.')
        ultimoPunto > ultimaVirgola -> n.replace(",", "")
        else -> n
    }

    val centesimi = parseImportoInCentesimi(n) ?: return null
    return centesimi to negativo
}

private fun leggiGiorno(testo: String): LocalDate? {
    val t = testo.trim().substringBefore(' ')   // alcune app aggiungono l'ora
    for (f in FORMATI_DATA) {
        try {
            return LocalDate.parse(t, f)
        } catch (_: DateTimeParseException) {
            // Formato successivo: non e' un errore, e' un tentativo.
        }
    }
    return null
}

/**
 * Da testo CSV a righe pronte da importare.
 *
 * Non lancia mai: un file storto e' la normalita', non un caso eccezionale, e
 * far cadere l'app perche' una riga su duecento ha una data illeggibile sarebbe
 * il modo peggiore di dirlo. Le righe che non si leggono finiscono in
 * `scartate` con il loro numero, cosi' si puo' mostrare all'utente **quali**.
 */
fun importaCsv(testo: String): LetturaCsv {
    val tabella = leggiCsv(testo)
    if (tabella.isEmpty()) return LetturaCsv()

    val intestazione = tabella.first()
    val iData = indiceDi(intestazione, "data", "date")
    val iTipo = indiceDi(intestazione, "tipo", "type")
    val iCategoria = indiceDi(intestazione, "categoria", "category")
    val iImporto = indiceDi(intestazione, "importo", "amount")
    val iNota = indiceDi(intestazione, "nota", "note", "description", "descrizione")
    val iConto = indiceDi(intestazione, "conto", "account")
    val iArrivo = indiceDi(intestazione, "conto_arrivo", "to_account")

    if (iData < 0 || iImporto < 0) {
        return LetturaCsv(
            scartate = listOf("intestazione: manca la colonna della data o dell'importo")
        )
    }

    val righe = mutableListOf<RigaImportata>()
    val scartate = mutableListOf<String>()

    tabella.drop(1).forEachIndexed { indice, riga ->
        val numero = indice + 2   // +1 per l'intestazione, +1 perche' si conta da 1
        fun campo(i: Int) = if (i in riga.indices) riga[i].trim() else ""

        val giorno = leggiGiorno(campo(iData))
        val importo = leggiImporto(campo(iImporto))

        val trasferimento = campo(iTipo).lowercase()
            .let { it.startsWith("trasferimento") || it.startsWith("transfer") }
        val rettifica = campo(iTipo).lowercase().startsWith("rettifica")

        when {
            giorno == null -> scartate.add("riga $numero: data illeggibile")
            importo == null -> scartate.add("riga $numero: importo illeggibile")
            importo.first == 0L -> scartate.add("riga $numero: importo a zero")
            // Un trasferimento senza i due conti non si sa da dove a dove sia
            // andato. Senza questo ramo cadrebbe nel "segno dell'importo" qui
            // sotto e rientrerebbe come un accredito, cioe' soldi arrivati da
            // fuori: scartarlo e dirlo e' meglio che inventarsi dove sono finiti.
            trasferimento && (campo(iConto).isBlank() || campo(iArrivo).isBlank()) ->
                scartate.add("riga $numero: trasferimento senza i due conti")
            // Il segno si tiene: e' l'unico tipo in cui dice qualcosa, ed e'
            // l'unico modo di sapere se il conto aveva soldi in piu' o in meno.
            rettifica -> righe.add(
                RigaImportata(
                    giorno = giorno,
                    tipo = Tipo.RETTIFICA,
                    categoria = "",
                    importoCentesimi = if (importo.second) -importo.first else importo.first,
                    nota = campo(iNota),
                    conto = campo(iConto)
                )
            )
            trasferimento -> righe.add(
                RigaImportata(
                    giorno = giorno,
                    tipo = Tipo.TRASFERIMENTO,
                    categoria = "",
                    importoCentesimi = importo.first,
                    nota = campo(iNota),
                    conto = campo(iConto),
                    contoDestinazione = campo(iArrivo)
                )
            )
            else -> {
                val (centesimi, negativo) = importo
                // Il verso: la colonna "tipo" se c'e', altrimenti il segno
                // dell'importo. Monefy e compagnia non hanno la colonna e
                // scrivono le uscite col meno.
                val testoTipo = campo(iTipo).lowercase()
                val uscita = when {
                    testoTipo.startsWith("addebito") || testoTipo.startsWith("uscita") ||
                        testoTipo.startsWith("expense") || testoTipo.startsWith("withdraw") -> true
                    testoTipo.startsWith("accredito") || testoTipo.startsWith("entrata") ||
                        testoTipo.startsWith("income") || testoTipo.startsWith("deposit") -> false
                    else -> negativo
                }
                righe.add(
                    RigaImportata(
                        giorno = giorno,
                        tipo = if (uscita) Tipo.USCITA else Tipo.ENTRATA,
                        categoria = campo(iCategoria),
                        importoCentesimi = centesimi,
                        nota = campo(iNota),
                        conto = campo(iConto)
                    )
                )
            }
        }
    }

    return LetturaCsv(righe, scartate)
}

/**
 * Come si riconosce che due operazioni sono la stessa.
 *
 * Giorno, verso, importo, categoria e nota. Non l'id, che nel file non c'e', e
 * non l'ora, che il file non porta.
 *
 * *Perche' serve:* reimportare due volte lo stesso estratto conto e' una cosa
 * che si fa per sbaglio in continuazione, e un doppione di tre mesi fa non si
 * nota il giorno stesso — si nota davanti a un saldo che non torna. E' la
 * stessa ragione della regola 17, applicata a una strada nuova.
 *
 * *Il rischio dichiarato:* due caffe' identici lo stesso giorno sono davvero
 * indistinguibili, e il secondo verrebbe scartato. E' il prezzo scelto: meglio
 * perdere un doppione vero, che l'utente puo' riscrivere in cinque secondi, che
 * inventarne uno falso che non si accorgera' mai di avere.
 */
fun chiaveDiConfronto(
    giorno: LocalDate,
    tipo: Tipo,
    importoCentesimi: Long,
    categoria: String,
    nota: String
): String = listOf(
    giorno.toString(),
    tipo.name,
    importoCentesimi.toString(),
    categoria.trim().lowercase(),
    nota.trim().lowercase()
).joinToString("|")
