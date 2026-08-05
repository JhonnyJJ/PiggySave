package com.matteo.spese.data

import java.time.ZoneId

/** Cosa e' successo importando, da raccontare all'utente. */
data class EsitoImportazione(
    val aggiunte: Int = 0,
    /** Righe riconosciute come gia' presenti. Non sono un errore: sono il lavoro fatto. */
    val saltate: Int = 0,
    val categorieCreate: List<String> = emptyList(),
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
    val idPerNome = categorieEsistenti.associate { it.nome.trim().lowercase() to it.id }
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

            // Un accredito non ha categoria: e' la stessa regola di registra() e
            // di modifica(). Anche se il file ne portasse una, va lasciata fuori
            // o l'operazione comparirebbe nell'anello delle uscite.
            val categoriaId = if (riga.tipo == Tipo.USCITA && riga.categoria.isNotBlank()) {
                val chiaveNome = riga.categoria.trim().lowercase()
                idPerNome[chiaveNome] ?: run {
                    val nuova = Categoria(
                        nome = riga.categoria.trim(),
                        icona = iconaPerNuove,
                        coloreArgb = tavolozza[quanteCategorie % tavolozza.size],
                        ordine = prossimoOrdine++
                    )
                    val id = categoriaDao.inserisci(nuova)
                    idPerNome[chiaveNome] = id
                    create.add(nuova.nome)
                    quanteCategorie++
                    id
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
        scartate = lettura.scartate
    )
}
