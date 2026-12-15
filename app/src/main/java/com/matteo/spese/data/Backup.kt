package com.matteo.spese.data

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Il backup completo: tutto quello che serve a rimettere l'app com'era.
 *
 * Serve a una cosa diversa dal CSV. Il CSV porta le operazioni **fuori**, in un
 * foglio di calcolo o in un'altra app, e per farlo rinuncia a icone, colori e
 * ricorrenze, che fuori non vorrebbero dire niente. Il backup non va da
 * nessuna parte: torna qui, e allora deve portare tutto.
 *
 * *E' gia' esistito una volta* ed era stato tolto (commit 20de7d2), con la
 * motivazione che il CSV faceva gia' tutto. Non era vero: chi cambiava
 * telefono si ritrovava le operazioni e basta, con le categorie ricreate a
 * icona fissa e le ricorrenze sparite. Torna insieme al suo ripristino, che e'
 * la condizione che ci si era dati per riaverlo.
 *
 * **Perche' un formato a parte e non il file del database.** Copiare
 * `spese.db` sarebbe piu' semplice e sarebbe la scelta sbagliata: quel file e'
 * legato alla versione dello schema, quindi un backup di oggi non si
 * rileggerebbe piu' dopo la prossima migrazione, cioe' proprio quando serve.
 * Un JSON con un numero di versione dentro si puo' leggere anche fra cinque
 * schemi, decidendo caso per caso cosa fare dei campi nuovi.
 */

/**
 * Cambia quando il formato cambia in modo che le versioni vecchie non lo
 * capirebbero.
 *
 * 2 da quando ci sono i conti. Un'app ferma alla versione 1 leggerebbe un file
 * nuovo ignorando i conti, e rimetterebbe ogni operazione sul principale: i
 * totali tornerebbero, i saldi per conto no, senza che nessuno se ne accorga.
 * Meglio che lo rifiuti dicendo che e' troppo nuovo.
 */
const val VERSIONE_BACKUP = 2

@Serializable
data class BackupConto(
    val id: Long,
    val nome: String,
    val icona: String,
    val coloreArgb: Int,
    val saldoInizialeCentesimi: Long = 0,
    val ordine: Int = 0,
    val archiviato: Boolean = false
)

@Serializable
data class BackupCategoria(
    val id: Long,
    val nome: String,
    val icona: String,
    val coloreArgb: Int,
    val ordine: Int,
    /**
     * "USCITA", "ENTRATA" o "ENTRAMBI". Il default e' quello che avevano tutte
     * le categorie prima che il campo esistesse, cosi' un backup vecchio si
     * rilegge ancora.
     */
    val verso: String = Verso.USCITA.name,
    /**
     * Con un default, come `verso`: un backup scritto prima che le categorie
     * si potessero archiviare si rilegge con tutte le categorie in uso, che e'
     * quello che erano. Non serve alzare VERSIONE_BACKUP: un'app vecchia
     * ignora il campo (ignoreUnknownKeys) e ritrova la categoria attiva.
     */
    val archiviata: Boolean = false
)

@Serializable
data class BackupMovimento(
    /**
     * Sempre positivo, tranne per una RETTIFICA (vedi Movimento): si conserva
     * il numero cosi' com'e', e se e' accettabile lo decide `coerente()`.
     */
    val importoCentesimi: Long,
    /** Gli stessi nomi che stanno nel database. */
    val tipo: String,
    val categoriaId: Long?,
    val nota: String,
    /** Millisecondi, come nel database: qui non si traduce, si conserva. */
    val data: Long,
    val ricorrenzaId: Long?,
    /** Il principale per i backup della versione 1, scritti prima dei conti. */
    val contoId: Long = ID_CONTO_PRINCIPALE,
    val contoDestinazioneId: Long? = null
)

@Serializable
data class BackupRicorrenza(
    val id: Long,
    val importoCentesimi: Long,
    val tipo: String,
    val categoriaId: Long?,
    val nota: String,
    val frequenza: String,
    val prossimoGiorno: Long,
    val attiva: Boolean,
    val contoId: Long = ID_CONTO_PRINCIPALE
)

/**
 * Il file intero.
 *
 * Gli id di conti, categorie e ricorrenze **si conservano**, quelli delle
 * operazioni no. Non e' una svista: le operazioni puntano al loro conto, alla
 * loro categoria e alla regola che le ha generate, quindi quegli id sono
 * informazione. L'id di un'operazione invece non lo guarda nessuno, e
 * riscriverlo al reinserimento evita di fare i conti con quelli occupati.
 */
@Serializable
data class Backup(
    /**
     * Senza default, ed e' l'unico campo cosi'. Con un default, `{}` (o
     * qualunque JSON di un'altra app che per caso non usa i nostri nomi)
     * diventerebbe un backup vuoto perfettamente valido, e ripristinarlo
     * cancellerebbe tutto in cambio di niente. Il numero di versione e' la
     * firma che dice "questo l'ha scritto PiggySave".
     */
    val versione: Int,
    /** Quando e' stato fatto, in millisecondi. Serve solo a chi lo guarda. */
    val creatoIl: Long = 0,
    val conti: List<BackupConto> = emptyList(),
    val categorie: List<BackupCategoria> = emptyList(),
    val movimenti: List<BackupMovimento> = emptyList(),
    val ricorrenze: List<BackupRicorrenza> = emptyList()
)

/**
 * `prettyPrint` perche' un backup e' un file che l'utente puo' aprire, e uno
 * che si puo' leggere e' uno di cui ci si fida. `ignoreUnknownKeys` per la
 * stessa ragione dell'annuncio degli aggiornamenti (regola 30): un campo
 * aggiunto domani non deve rendere illeggibile il file per chi non l'ha ancora.
 */
private val json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun Backup.scrivi(): String = json.encodeToString(this)

fun creaBackup(
    conti: List<Conto>,
    categorie: List<Categoria>,
    movimenti: List<Movimento>,
    ricorrenze: List<Ricorrenza>,
    creatoIl: Long
) = Backup(
    versione = VERSIONE_BACKUP,
    creatoIl = creatoIl,
    conti = conti.map {
        BackupConto(
            it.id, it.nome, it.icona, it.coloreArgb, it.saldoInizialeCentesimi, it.ordine,
            it.archiviato
        )
    },
    categorie = categorie.map {
        BackupCategoria(
            it.id, it.nome, it.icona, it.coloreArgb, it.ordine, it.verso.name, it.archiviata
        )
    },
    movimenti = movimenti.map {
        BackupMovimento(
            it.importoCentesimi, it.tipo.name, it.categoriaId, it.nota, it.data, it.ricorrenzaId,
            it.contoId, it.contoDestinazioneId
        )
    },
    ricorrenze = ricorrenze.map {
        BackupRicorrenza(
            it.id, it.importoCentesimi, it.tipo.name, it.categoriaId, it.nota,
            it.frequenza.name, it.prossimoGiorno, it.attiva, it.contoId
        )
    }
)

/** Tutto quello che va scritto nel database, gia' tradotto e controllato. */
data class Ripristino(
    val conti: List<Conto>,
    val categorie: List<Categoria>,
    val ricorrenze: List<Ricorrenza>,
    val movimenti: List<Movimento>
)

/** Cos'e' venuto fuori leggendo un backup, in modo che si possa dirlo. */
sealed interface EsitoBackup {
    data class Letto(val ripristino: Ripristino) : EsitoBackup
    data object NonEUnBackup : EsitoBackup
    data class VersioneTroppoNuova(val versione: Int) : EsitoBackup
}

/**
 * Legge un backup, senza mai lanciare.
 *
 * Un file scelto a mano da un selettore puo' essere qualunque cosa (una foto,
 * un CSV, un backup di un'altra app) e far cadere l'app perche' l'utente ha
 * toccato la riga sbagliata sarebbe il modo peggiore di dirglielo.
 *
 * Non si limita a leggere il JSON: controlla anche che i pezzi stiano insieme
 * (vedi `ripristinoDi`). Il ripristino **cancella** tutto quello che c'e'
 * prima di scrivere, e scoprire a meta' strada che un'operazione punta a un
 * conto che non esiste vorrebbe dire affidarsi al rollback della transazione.
 * Funzionerebbe, ma il messaggio sarebbe quello di SQLite. Cosi' il "no"
 * arriva prima di toccare qualunque cosa, e dice cosa c'e' che non va.
 */
fun leggiBackup(testo: String): EsitoBackup {
    val backup = try {
        // Il BOM, come per l'annuncio degli aggiornamenti (regola 30): un file
        // passato da un editor su Windows se lo porta dietro, e a occhio e'
        // perfetto.
        json.decodeFromString<Backup>(testo.removePrefix("\uFEFF"))
    } catch (_: SerializationException) {
        return EsitoBackup.NonEUnBackup
    } catch (_: IllegalArgumentException) {
        return EsitoBackup.NonEUnBackup
    }
    // Un file scritto da una versione futura potrebbe dare significati
    // diversi agli stessi campi: leggerlo lo stesso vorrebbe dire inventarsi
    // cosa fanno, e su dei soldi non si inventa.
    if (backup.versione > VERSIONE_BACKUP) return EsitoBackup.VersioneTroppoNuova(backup.versione)
    // Zero o meno non l'abbiamo mai scritto noi.
    if (backup.versione < 1) return EsitoBackup.NonEUnBackup
    return ripristinoDi(backup)?.let { EsitoBackup.Letto(it) } ?: EsitoBackup.NonEUnBackup
}

/**
 * Dal file al modello vero, o null se i pezzi non stanno insieme.
 *
 * *Perche' rifiutare tutto invece di aggiustare.* Un nome di tipo che non
 * esiste, un'operazione che punta a un conto assente, un trasferimento verso
 * se stesso: niente di questo lo scrive l'app, quindi un file cosi' e' stato
 * toccato a mano o si e' rotto. Il backup vecchio di questa app aveva dei
 * ripieghi ("tipo sconosciuto = USCITA"), ma un ripristino sostituisce tutto,
 * e sostituire dati buoni con dati indovinati e' peggio che dire di no.
 */
internal fun ripristinoDi(backup: Backup): Ripristino? {
    val conti = backup.conti.map {
        Conto(
            id = it.id, nome = it.nome, icona = it.icona, coloreArgb = it.coloreArgb,
            saldoInizialeCentesimi = it.saldoInizialeCentesimi, ordine = it.ordine,
            archiviato = it.archiviato
        )
    }.let { letti ->
        // Il principale deve esistere sempre (vedi ID_CONTO_PRINCIPALE). Nei
        // backup della versione 1 i conti non c'erano, e tutte le operazioni
        // finiscono su di lui come e' successo con la migrazione del database.
        if (letti.any { it.id == ID_CONTO_PRINCIPALE }) letti else listOf(contoDiPartenza()) + letti
    }
    val idConti = conti.map { it.id }
    val idCategorie = backup.categorie.map { it.id }
    val idRicorrenze = backup.ricorrenze.map { it.id }

    // Due righe con lo stesso id: la seconda INSERT fallirebbe a meta'.
    if (idConti.toSet().size != idConti.size) return null
    if (idCategorie.toSet().size != idCategorie.size) return null
    if (idRicorrenze.toSet().size != idRicorrenze.size) return null
    // Room tratta l'id 0 come "inventane uno", e le operazioni che ci
    // puntavano resterebbero attaccate al nulla.
    if (0L in idConti || 0L in idCategorie || 0L in idRicorrenze) return null

    val contiNoti = idConti.toSet()
    val categorieNote = idCategorie.toSet()
    fun categoriaBuona(id: Long?) = id == null || id in categorieNote

    val categorie = backup.categorie.map {
        Categoria(
            id = it.id, nome = it.nome, icona = it.icona, coloreArgb = it.coloreArgb,
            ordine = it.ordine,
            verso = Verso.entries.firstOrNull { v -> v.name == it.verso } ?: return null,
            archiviata = it.archiviata
        )
    }

    val ricorrenze = backup.ricorrenze.map {
        val tipo = tipoDi(it.tipo) ?: return null
        // Una regola genera entrate o uscite: le altre cose non si ripetono.
        if (tipo != Tipo.ENTRATA && tipo != Tipo.USCITA) return null
        if (it.importoCentesimi <= 0 || it.contoId !in contiNoti || !categoriaBuona(it.categoriaId)) {
            return null
        }
        Ricorrenza(
            id = it.id, importoCentesimi = it.importoCentesimi, tipo = tipo,
            categoriaId = it.categoriaId, nota = it.nota,
            frequenza = Frequenza.entries.firstOrNull { f -> f.name == it.frequenza } ?: return null,
            prossimoGiorno = it.prossimoGiorno, attiva = it.attiva, contoId = it.contoId
        )
    }

    val movimenti = backup.movimenti.map {
        val tipo = tipoDi(it.tipo) ?: return null
        if (it.contoId !in contiNoti || !categoriaBuona(it.categoriaId)) return null
        val destinazione = it.contoDestinazioneId
        if (destinazione != null && destinazione !in contiNoti) return null
        Movimento(
            importoCentesimi = it.importoCentesimi,
            tipo = tipo,
            categoriaId = it.categoriaId,
            nota = it.nota,
            data = it.data,
            // Senza controllo, di proposito: e' l'unico riferimento senza
            // foreign key, e un id che punta a una regola sparita e' un dato
            // legittimo (regola 20).
            ricorrenzaId = it.ricorrenzaId,
            contoId = it.contoId,
            contoDestinazioneId = destinazione
        ).coerente() ?: return null
    }

    return Ripristino(conti, categorie, ricorrenze, movimenti)
}

private fun tipoDi(nome: String): Tipo? = Tipo.entries.firstOrNull { it.name == nome }
