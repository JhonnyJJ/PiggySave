package com.matteo.spese.data

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Il backup completo: tutto quello che serve a rimettere l'app com'era.
 *
 * E' l'altra meta' dell'esportazione, e serve a un'altra cosa dal CSV. Il CSV
 * porta le operazioni **fuori** — in un foglio di calcolo, in un'altra app — e
 * per farlo rinuncia a icone, colori e ricorrenze, che fuori non
 * significherebbero niente. Il backup invece non va da nessuna parte: torna
 * qui, e allora deve portare tutto.
 *
 * **Perche' un formato a parte e non il file del database.** Copiare
 * `spese.db` sarebbe piu' semplice e sarebbe la scelta sbagliata: quel file e'
 * legato alla versione dello schema, quindi un backup di oggi non si
 * rileggerebbe piu' dopo la prossima migrazione — cioe' proprio quando serve.
 * Un JSON con un numero di versione dentro invece si puo' leggere anche fra
 * cinque schemi, decidendo caso per caso cosa fare dei campi nuovi.
 */

/** Cambia quando il formato cambia in modo che le versioni vecchie non capirebbero. */
const val VERSIONE_BACKUP = 1

@Serializable
data class BackupCategoria(
    val id: Long,
    val nome: String,
    val icona: String,
    val coloreArgb: Int,
    val ordine: Int,
    /**
     * "USCITA", "ENTRATA" o "ENTRAMBI". Comparso con lo schema 5.
     *
     * Ha un valore predefinito, e per questo VERSIONE_BACKUP resta 1: un backup
     * scritto prima che questo campo esistesse si rilegge ancora, e le sue
     * categorie tornano quello che erano, cioe' di sola uscita. Alzare la
     * versione avrebbe voluto dire rifiutare i backup vecchi proprio nel giorno
     * in cui uno di quelli serve.
     */
    val verso: String = Verso.USCITA.name
)

@Serializable
data class BackupMovimento(
    val importoCentesimi: Long,
    /** "USCITA" o "ENTRATA", gli stessi nomi che stanno nel database. */
    val tipo: String,
    val categoriaId: Long?,
    val nota: String,
    /** Millisecondi, come nel database: qui non si traduce, si conserva. */
    val data: Long,
    val ricorrenzaId: Long?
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
    val attiva: Boolean
)

/**
 * Il file intero.
 *
 * Gli id delle categorie e delle ricorrenze **si conservano**, quelli delle
 * operazioni no. Non e' una svista: le operazioni puntano alla loro categoria e
 * alla regola che le ha generate, quindi quei due id sono informazione; l'id di
 * un'operazione invece non lo guarda nessuno, e riscriverlo al reinserimento
 * evita di dover fare i conti con quelli gia' occupati.
 */
@Serializable
data class Backup(
    val versione: Int = VERSIONE_BACKUP,
    /** Quando e' stato fatto, in millisecondi. Serve solo a chi lo guarda. */
    val creatoIl: Long = 0,
    val categorie: List<BackupCategoria> = emptyList(),
    val movimenti: List<BackupMovimento> = emptyList(),
    val ricorrenze: List<BackupRicorrenza> = emptyList()
)

/**
 * `prettyPrint` perche' un backup e' un file che l'utente puo' aprire, e uno
 * che si puo' leggere e' uno di cui ci si fida. `ignoreUnknownKeys` perche' un
 * file scritto da una versione futura, con campi che qui non esistono ancora,
 * e' meglio leggerlo a meta' che rifiutarlo del tutto.
 */
private val json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun Backup.scrivi(): String = json.encodeToString(this)

/** Cos'e' andato storto leggendo un backup, in modo che si possa dirlo. */
sealed interface EsitoBackup {
    data class Letto(val backup: Backup) : EsitoBackup
    data object NonEUnBackup : EsitoBackup
    data class VersioneTroppoNuova(val versione: Int) : EsitoBackup
}

/**
 * Legge un backup, senza mai lanciare.
 *
 * Un file scelto a mano da un selettore puo' essere qualunque cosa — una foto,
 * un CSV, un backup di un'altra app — e far cadere l'app perche' l'utente ha
 * toccato la riga sbagliata sarebbe il modo peggiore di dirglielo.
 */
fun leggiBackup(testo: String): EsitoBackup = try {
    val backup = json.decodeFromString<Backup>(testo)
    when {
        // Un file scritto da una versione futura potrebbe avere significati
        // diversi per gli stessi campi: leggerlo lo stesso vorrebbe dire
        // inventarsi cosa fanno, e su dei soldi non si inventa.
        backup.versione > VERSIONE_BACKUP -> EsitoBackup.VersioneTroppoNuova(backup.versione)
        else -> EsitoBackup.Letto(backup)
    }
} catch (_: SerializationException) {
    EsitoBackup.NonEUnBackup
} catch (_: IllegalArgumentException) {
    EsitoBackup.NonEUnBackup
}

// --- da e verso il modello vero ---

fun creaBackup(
    categorie: List<Categoria>,
    movimenti: List<Movimento>,
    ricorrenze: List<Ricorrenza>,
    creatoIl: Long
) = Backup(
    creatoIl = creatoIl,
    categorie = categorie.map {
        BackupCategoria(it.id, it.nome, it.icona, it.coloreArgb, it.ordine, it.verso.name)
    },
    movimenti = movimenti.map {
        BackupMovimento(
            it.importoCentesimi, it.tipo.name, it.categoriaId, it.nota, it.data, it.ricorrenzaId
        )
    },
    ricorrenze = ricorrenze.map {
        BackupRicorrenza(
            it.id, it.importoCentesimi, it.tipo.name, it.categoriaId, it.nota,
            it.frequenza.name, it.prossimoGiorno, it.attiva
        )
    }
)

/**
 * I nomi di `Tipo` e `Frequenza` arrivano da un file, quindi possono essere
 * qualunque cosa. Un valore sconosciuto non fa cadere niente: si sceglie il piu'
 * prudente. Per il verso e' USCITA, perche' inventare un'entrata gonfierebbe il
 * saldo di soldi mai esistiti, mentre un'uscita di troppo si nota subito.
 */
internal fun tipoDaBackup(nome: String): Tipo =
    Tipo.entries.firstOrNull { it.name == nome } ?: Tipo.USCITA

internal fun frequenzaDaBackup(nome: String): Frequenza =
    Frequenza.entries.firstOrNull { it.name == nome } ?: Frequenza.MENSILE

/**
 * Stessa prudenza: un verso illeggibile diventa USCITA, che e' quello che erano
 * tutte le categorie prima che questo campo esistesse. ENTRAMBI sarebbe il
 * ripiego permissivo, e proporrebbe nel form di un'entrata categorie che nessuno
 * ha mai messo li'.
 */
internal fun versoDaBackup(nome: String): Verso =
    Verso.entries.firstOrNull { it.name == nome } ?: Verso.USCITA

fun BackupCategoria.aCategoria() =
    Categoria(id, nome, icona, coloreArgb, ordine, versoDaBackup(verso))

fun BackupMovimento.aMovimento() = Movimento(
    importoCentesimi = importoCentesimi,
    tipo = tipoDaBackup(tipo),
    categoriaId = categoriaId,
    nota = nota,
    data = data,
    ricorrenzaId = ricorrenzaId
)

fun BackupRicorrenza.aRicorrenza() = Ricorrenza(
    id = id,
    importoCentesimi = importoCentesimi,
    tipo = tipoDaBackup(tipo),
    categoriaId = categoriaId,
    nota = nota,
    frequenza = frequenzaDaBackup(frequenza),
    prossimoGiorno = prossimoGiorno,
    attiva = attiva
)
