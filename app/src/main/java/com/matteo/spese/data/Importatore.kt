package com.matteo.spese.data

import java.time.ZoneId

/** Cosa e' successo importando, da raccontare all'utente. */
data class EsitoImportazione(
    val aggiunte: Int = 0,
    /** Righe riconosciute come gia' presenti. Non sono un errore: sono il lavoro fatto. */
    val saltate: Int = 0,
    val categorieCreate: List<String> = emptyList(),
    /**
     * Categorie che c'erano gia' e sono passate a ENTRAMBI perche' il file
     * chiedeva loro anche l'altro verso.
     *
     * Si raccontano separate dalle create: e' l'unica cosa che un import fa a
     * dei dati **preesistenti**, e chi importa ha il diritto di sapere che
     * qualcosa che aveva e' cambiato, non solo che qualcosa e' comparso.
     */
    val categorieAllargate: List<String> = emptyList(),
    /** Righe che non si e' riusciti a leggere, col numero e il motivo. */
    val scartate: List<String> = emptyList()
)

/**
 * Mette dentro le righe lette da un file.
 *
 * **Reimportare lo stesso file non raddoppia niente.** E' la stessa
 * preoccupazione della regola 17, su una strada nuova: le ricorrenze scrivono da
 * sole, l'import scrive in blocco, e in tutti e due i casi il guasto non e' che
 * non funzioni — e' che funzioni due volte, e che il doppione si noti fra tre
 * mesi davanti a un saldo che non torna.
 *
 * Il confronto guarda giorno, verso, importo, categoria e nota
 * (`chiaveDiConfronto`), e vale anche **dentro lo stesso file**: un estratto
 * conto che contiene due volte la stessa riga ne inserisce una.
 *
 * *La tavolozza arriva da fuori* invece di stare qui: i colori sono roba della
 * UI (regola 1). Ma soprattutto e' cosi' che le categorie create qui prendono
 * colori che esistono davvero in `TAVOLOZZA` — se ne inventassimo uno, aprendo
 * quella categoria non risulterebbe selezionata nessuna casella e l'utente
 * vedrebbe una scelta mai fatta (regola 16).
 */
suspend fun importaOperazioni(
    lettura: LetturaCsv,
    movimentoDao: MovimentoDao,
    categoriaDao: CategoriaDao,
    categorieEsistenti: List<Categoria>,
    movimentiEsistenti: List<Movimento>,
    /** I colori fra cui pescare per le categorie nuove. Vedi sopra. */
    tavolozza: List<Int>,
    /** L'icona delle categorie nuove: una chiave che deve esistere in ICONE. */
    iconaPerNuove: String,
    inTransazione: InTransazione,
    zona: ZoneId = ZoneId.systemDefault()
): EsitoImportazione {
    if (lettura.righe.isEmpty()) {
        return EsitoImportazione(scartate = lettura.scartate)
    }

    val nomePerId = categorieEsistenti.associate { it.id to it.nome }
    // Il confronto sui nomi non distingue maiuscole: "Casa" e "casa" sono la
    // stessa categoria per chiunque tranne che per un confronto fra stringhe.
    //
    // La mappa porta la categoria intera e non il solo id perche' serve anche
    // il suo verso: una riga puo' chiedere a una categoria di ospitare un
    // movimento del lato che quella non prevede.
    val perNome = categorieEsistenti
        .associateBy { it.nome.trim().lowercase() }
        .toMutableMap()

    val chiaviViste = movimentiEsistenti.map { m ->
        chiaveDiConfronto(
            giorno = m.data.giornoLocale(zona),
            tipo = m.tipo,
            importoCentesimi = m.importoCentesimi,
            categoria = m.categoriaId?.let { nomePerId[it] } ?: "",
            nota = m.nota
        )
    }.toMutableSet()

    var aggiunte = 0
    var saltate = 0
    val create = mutableListOf<String>()
    val allargate = mutableListOf<String>()
    var prossimoOrdine = (categorieEsistenti.maxOfOrNull { it.ordine } ?: -1) + 1
    var quanteCategorie = categorieEsistenti.size

    // Tutto dentro una transazione: se il processo morisse a meta', si
    // resterebbe con mezzo file importato e nessun modo di sapere quale meta'.
    // Rifarlo da capo e' sicuro proprio perche' il confronto salta i doppioni,
    // ma solo se la prima volta non ha lasciato le cose a meta'.
    inTransazione {
        for (riga in lettura.righe) {
            val chiave = chiaveDiConfronto(
                giorno = riga.giorno,
                tipo = riga.tipo,
                importoCentesimi = riga.importoCentesimi,
                categoria = riga.categoria,
                nota = riga.nota
            )
            if (!chiaviViste.add(chiave)) {
                saltate++
                continue
            }

            // Anche gli accrediti portano la loro categoria, da quando le
            // categorie hanno un verso. Prima qui c'era un
            // `riga.tipo == Tipo.USCITA &&`, che le buttava via.
            val categoriaId = if (riga.categoria.isNotBlank()) {
                val chiaveNome = riga.categoria.trim().lowercase()
                when (val gia = perNome[chiaveNome]) {
                    null -> {
                        val nuova = Categoria(
                            nome = riga.categoria.trim(),
                            icona = iconaPerNuove,
                            coloreArgb = tavolozza[quanteCategorie % tavolozza.size],
                            ordine = prossimoOrdine++,
                            // Del verso il file non dice niente: si deduce dalla
                            // riga che ha fatto nascere la categoria.
                            verso = if (riga.tipo == Tipo.USCITA) Verso.USCITA
                            else Verso.ENTRATA
                        )
                        val id = categoriaDao.inserisci(nuova)
                        perNome[chiaveNome] = nuova.copy(id = id)
                        create.add(nuova.nome)
                        quanteCategorie++
                        id
                    }
                    // La categoria c'e' gia' ma non prevede questo lato:
                    // "Regali" nata da un'uscita, e nel file c'e' anche un
                    // regalo ricevuto. Si allarga a ENTRAMBI, che e' l'unica
                    // cosa che le permette di ospitarli tutti e due.
                    //
                    // L'alternativa — crearne una seconda con lo stesso nome —
                    // darebbe due voci indistinguibili nella legenda e nella
                    // lista, dove del colore non c'e' traccia. E lasciar stare
                    // sarebbe peggio ancora: l'operazione resterebbe attaccata
                    // a una categoria che il form non le propone, e aprirla per
                    // modificarla gliela toglierebbe.
                    else -> {
                        if (!gia.verso.vaBenePer(riga.tipo)) {
                            val allargata = gia.copy(verso = Verso.ENTRAMBI)
                            categoriaDao.aggiorna(allargata)
                            perNome[chiaveNome] = allargata
                            allargate.add(allargata.nome)
                        }
                        gia.id
                    }
                }
            } else {
                null
            }

            movimentoDao.inserisci(
                Movimento(
                    importoCentesimi = riga.importoCentesimi,
                    tipo = riga.tipo,
                    categoriaId = categoriaId,
                    nota = riga.nota,
                    // Mezzanotte locale, come tutte le date salvate: vedi Giorni.kt.
                    data = riga.giorno.aMezzanotteLocale(zona),
                    // Scritta a mano, non generata: non viene da una ricorrenza
                    // di quest'app, e attribuirgliene una sarebbe una bugia.
                    ricorrenzaId = null
                )
            )
            aggiunte++
        }
    }

    return EsitoImportazione(
        aggiunte = aggiunte,
        saltate = saltate,
        categorieCreate = create,
        // distinct(): due righe di seguito possono chiedere lo stesso
        // allargamento, ma la categoria e' allargata una volta sola.
        categorieAllargate = allargate.distinct(),
        scartate = lettura.scartate
    )
}
