package com.matteo.spese.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * SQLite non sa cosa sia un enum Kotlin: sa solo testo, numeri e blob.
 * Questi due metodi insegnano a Room come convertire Tipo <-> String.
 */
class Convertitori {
    @TypeConverter
    fun tipoToString(t: Tipo): String = t.name

    @TypeConverter
    fun stringToTipo(s: String): Tipo =
        // Se un domani il valore nel DB non corrispondesse a nessun Tipo,
        // senza questo fallback l'app crasherebbe alla lettura invece di
        // degradare in modo pulito.
        runCatching { Tipo.valueOf(s) }.getOrDefault(Tipo.USCITA)

    @TypeConverter
    fun versoToString(v: Verso): String = v.name

    @TypeConverter
    fun stringToVerso(s: String): Verso =
        // Stesso ragionamento di Tipo. USCITA come ripiego perche' e' quello che
        // avevano tutte le categorie fino alla versione 4 dello schema: se un
        // valore diventasse illeggibile, la categoria torna a essere quello che
        // era, non sparisce e non cambia lato.
        runCatching { Verso.valueOf(s) }.getOrDefault(Verso.USCITA)

    @TypeConverter
    fun frequenzaToString(f: Frequenza): String = f.name

    @TypeConverter
    fun stringToFrequenza(s: String): Frequenza =
        // Stesso ragionamento di Tipo. MENSILE come ripiego perche' e' la
        // frequenza di quasi tutto cio' che si ripete: affitto, stipendio,
        // abbonamenti.
        runCatching { Frequenza.valueOf(s) }.getOrDefault(Frequenza.MENSILE)
}

/**
 * Le categorie con cui parte un'installazione nuova, e in cui si trasformano
 * i sei valori dell'enum che esisteva nella versione 1.
 *
 * Gli id sono espliciti perche' la migrazione ci deve mappare sopra le spese
 * gia' inserite: se cambiassero, i movimenti vecchi finirebbero nella categoria
 * sbagliata.
 *
 * 0xFF2E7D32 e' un Long in Kotlin (non entra in un Int con segno): il .toInt()
 * lo riporta all'ARGB corretto.
 */
internal data class CategoriaIniziale(
    val id: Long,
    val nome: String,
    val icona: String,
    val coloreArgb: Int
)

internal val CATEGORIE_INIZIALI = listOf(
    CategoriaIniziale(1, "Spesa", "carrello", 0xFF2E7D32.toInt()),
    CategoriaIniziale(2, "Casa", "casa", 0xFF1565C0.toInt()),
    CategoriaIniziale(3, "Trasporti", "auto", 0xFFEF6C00.toInt()),
    CategoriaIniziale(4, "Svago", "bicchiere", 0xFF6A1B9A.toInt()),
    CategoriaIniziale(5, "Salute", "salute", 0xFFC62828.toInt()),
    CategoriaIniziale(6, "Altro", "altro", 0xFF546E7A.toInt())
)

/**
 * Le stesse categorie di partenza, ma come entita' vere.
 *
 * Serve a "Cancella tutti i dati", che rimette l'app com'era appena installata
 * passando dai DAO invece che da SQL. La lista e' una sola — questa — proprio
 * perche' due elenchi da tenere allineati sono un elenco di troppo: chi aggiunge
 * una categoria iniziale la aggiunge in un posto e la vede in tutti e due.
 *
 * L'ordine e' la posizione nella lista, come in `seminaCategorie()`.
 */
internal fun categorieDiPartenza(): List<Categoria> =
    CATEGORIE_INIZIALI.mapIndexed { posizione, c ->
        Categoria(
            id = c.id,
            nome = c.nome,
            icona = c.icona,
            coloreArgb = c.coloreArgb,
            ordine = posizione,
            // Erano tutte di spesa quando sono nate, e restano tali: vedi la
            // MIGRAZIONE_4_5, che fa la stessa scelta per le categorie vere.
            verso = Verso.USCITA
        )
    }

private fun SupportSQLiteDatabase.seminaCategorie() {
    CATEGORIE_INIZIALI.forEachIndexed { posizione, c ->
        execSQL(
            "INSERT INTO `categorie` (`id`, `nome`, `icona`, `coloreArgb`, `ordine`) " +
                "VALUES (?, ?, ?, ?, ?)",
            // arrayOf<Any> esplicito: senza, Kotlin cerca un tipo comune fra
            // Long, String e Int e finisce su un'intersezione inutilizzabile.
            arrayOf<Any>(c.id, c.nome, c.icona, c.coloreArgb, posizione)
        )
    }
}

/**
 * Mette in tabella il conto di partenza.
 *
 * Nomina tutte le colonne, a differenza di `seminaCategorie()`, perche' oggi
 * la chiamano due posti che vedono lo stesso schema: `onCreate` e la
 * MIGRAZIONE_5_6, che crea la tabella nella forma di adesso. Il giorno in cui
 * `conti` avra' una colonna in piu', la migrazione che la aggiunge girera'
 * DOPO questa, e allora la colonna nuova va lasciata al suo DEFAULT e non
 * aggiunta qui (regola 33).
 */
private fun SupportSQLiteDatabase.seminaConto() {
    val c = contoDiPartenza()
    execSQL(
        "INSERT INTO `conti` (`id`, `nome`, `icona`, `coloreArgb`, " +
            "`saldoInizialeCentesimi`, `ordine`, `archiviato`) VALUES (?, ?, ?, ?, ?, ?, ?)",
        arrayOf<Any>(
            c.id, c.nome, c.icona, c.coloreArgb, c.saldoInizialeCentesimi, c.ordine,
            if (c.archiviato) 1 else 0
        )
    )
}

/**
 * Versione 1 -> 2: le categorie diventano una tabella e le spese diventano
 * movimenti con un verso.
 *
 * Senza questa migrazione l'app crasherebbe all'avvio del primo aggiornamento
 * con IllegalStateException, e tutte le spese gia' inserite dall'utente
 * sarebbero perse. Il SQL qui sotto deve produrre esattamente lo schema che
 * Room si aspetta dalle entita': se una colonna o un indice non combaciano,
 * Room se ne accorge alla prima apertura e lancia lo stesso.
 */
val MIGRAZIONE_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `categorie` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `nome` TEXT NOT NULL,
                `icona` TEXT NOT NULL,
                `coloreArgb` INTEGER NOT NULL,
                `ordine` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.seminaCategorie()

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `movimenti` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `importoCentesimi` INTEGER NOT NULL,
                `tipo` TEXT NOT NULL,
                `categoriaId` INTEGER,
                `nota` TEXT NOT NULL,
                `data` INTEGER NOT NULL,
                FOREIGN KEY(`categoriaId`) REFERENCES `categorie`(`id`)
                    ON UPDATE NO ACTION ON DELETE SET NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_movimenti_categoriaId` " +
                "ON `movimenti` (`categoriaId`)"
        )

        // Le spese di prima erano tutte uscite. Il CASE traduce il nome
        // dell'enum nell'id della categoria corrispondente; qualunque valore
        // non riconosciuto finisce in "Altro" invece di diventare NULL.
        db.execSQL(
            """
            INSERT INTO `movimenti` (`id`, `importoCentesimi`, `tipo`, `categoriaId`, `nota`, `data`)
            SELECT `id`, `importoCentesimi`, 'USCITA',
                CASE `categoria`
                    WHEN 'SPESA'     THEN 1
                    WHEN 'CASA'      THEN 2
                    WHEN 'TRASPORTI' THEN 3
                    WHEN 'SVAGO'     THEN 4
                    WHEN 'SALUTE'    THEN 5
                    ELSE 6
                END,
                `nota`, `data`
            FROM `spese`
            """.trimIndent()
        )

        db.execSQL("DROP TABLE `spese`")
    }
}

/**
 * Versione 2 -> 3: arrivano le ricorrenze.
 *
 * Aggiunge una tabella e non tocca niente di esistente, quindi qui non c'e'
 * nulla da travasare: le operazioni gia' registrate restano dove sono. Il SQL
 * deve pero' produrre esattamente lo schema che Room si aspetta dall'entita'
 * Ricorrenza, indice compreso, o Room se ne accorge alla prima apertura e
 * lancia lo stesso.
 */
val MIGRAZIONE_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `ricorrenze` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `importoCentesimi` INTEGER NOT NULL,
                `tipo` TEXT NOT NULL,
                `categoriaId` INTEGER,
                `nota` TEXT NOT NULL,
                `frequenza` TEXT NOT NULL,
                `prossimoGiorno` INTEGER NOT NULL,
                `attiva` INTEGER NOT NULL,
                FOREIGN KEY(`categoriaId`) REFERENCES `categorie`(`id`)
                    ON UPDATE NO ACTION ON DELETE SET NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_ricorrenze_categoriaId` " +
                "ON `ricorrenze` (`categoriaId`)"
        )
    }
}

/**
 * Versione 3 -> 4: un movimento ricorda da quale ricorrenza e' nato.
 *
 * ALTER TABLE ADD COLUMN e non la ricostruzione della tabella: aggiungere una
 * colonna nullable in fondo e' l'unico caso in cui SQLite lo permette davvero,
 * ed e' anche l'unico modo di non toccare le righe esistenti.
 *
 * Quelle restano con NULL, cioe' "scritta a mano". Per le operazioni nate
 * davvero a mano e' esatto; per le poche generate mentre esisteva la versione 3
 * e' una piccola bugia, ma il collegamento non era registrato da nessuna parte
 * e ricostruirlo a indovinare (stesso importo, stessa categoria) attribuirebbe
 * origini sbagliate. Meglio dire "non lo so" che dire una cosa falsa con
 * sicurezza.
 */
val MIGRAZIONE_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `movimenti` ADD COLUMN `ricorrenzaId` INTEGER")
    }
}

/**
 * Versione 4 -> 5: le categorie sanno a quale verso servono.
 *
 * Fino a qui una categoria era per forza di spesa, e le entrate avevano il
 * campo forzato a null. Le categorie gia' esistenti restano tutte USCITA, che
 * e' esattamente quello che erano: sono nate quando l'altro lato non c'era, e
 * dichiararle ENTRAMBI d'ufficio le farebbe comparire nel selettore di un
 * accredito senza che nessuno l'abbia deciso.
 *
 * Il DEFAULT scritto qui deve combaciare con il `@ColumnInfo(defaultValue)` su
 * Categoria: Room confronta lo schema vero con quello atteso a ogni apertura, e
 * se i due default non sono identici carattere per carattere si rifiuta di
 * aprire il database.
 */
val MIGRAZIONE_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE `categorie` ADD COLUMN `verso` TEXT NOT NULL DEFAULT 'USCITA'"
        )
    }
}

/**
 * Versione 5 -> 6: arrivano i conti.
 *
 * Nasce la tabella con un conto solo, e tutte le operazioni e le regole gia'
 * esistenti ci finiscono dentro. Il saldo totale resta quello di prima,
 * perche' la somma di un conto solo e' quel conto.
 *
 * **Perche' ALTER TABLE e non la ricostruzione della tabella.** Per aggiungere
 * una colonna con foreign key la ricetta classica di SQLite e' creare una
 * tabella nuova, copiarci le righe, cancellare la vecchia e rinominare. Qui
 * costerebbe caro in un modo che non si vede: cancellando la tabella SQLite
 * dimentica anche l'ultimo id che AUTOINCREMENT aveva dato, e la tabella
 * nuova ripartirebbe dal piu' alto rimasto. Per le ricorrenze vuol dire che,
 * se l'ultima creata era stata eliminata, la prossima regola riceverebbe il
 * suo id, e le operazioni generate da quella vecchia (che la ricordano per id,
 * senza foreign key: regola 20) risulterebbero generate da quella nuova.
 *
 * ADD COLUMN con REFERENCES e' permesso solo se in quel momento le foreign key
 * sono spente; durante una migrazione lo sono, Room le accende all'apertura.
 *
 * Il DEFAULT 1 fa due lavori: riempie le righe che ci sono gia', e scrive la
 * colonna per chi continua a fare INSERT senza nominarla (la MIGRAZIONE_1_2).
 * Deve combaciare alla lettera con `@ColumnInfo(defaultValue = "1")`.
 */
val MIGRAZIONE_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `conti` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `nome` TEXT NOT NULL,
                `icona` TEXT NOT NULL,
                `coloreArgb` INTEGER NOT NULL,
                `saldoInizialeCentesimi` INTEGER NOT NULL,
                `ordine` INTEGER NOT NULL,
                `archiviato` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        // Prima il conto e poi le colonne: quando le foreign key si
        // riaccendono, ogni riga deve gia' puntare a qualcosa che esiste.
        db.seminaConto()

        for (tabella in listOf("movimenti", "ricorrenze")) {
            db.execSQL(
                "ALTER TABLE `$tabella` ADD COLUMN `contoId` INTEGER NOT NULL DEFAULT 1 " +
                    "REFERENCES `conti`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_${tabella}_contoId` ON `$tabella` (`contoId`)"
            )
        }
    }
}

/**
 * Versione 6 -> 7: i trasferimenti fra conti.
 *
 * Una colonna nuova, nullable e con foreign key: e' il caso in cui ALTER TABLE
 * ADD COLUMN basta davvero, per la stessa ragione della MIGRAZIONE_5_6 (niente
 * ricostruzione, niente sqlite_sequence da ripristinare). Il DEFAULT e' NULL,
 * cioe' "non e' un trasferimento", che e' esattamente cio' che erano tutte le
 * operazioni gia' registrate.
 *
 * Il nuovo valore TRASFERIMENTO di Tipo non chiede niente al database: la
 * colonna `tipo` e' testo, e ci sta qualunque nome.
 */
val MIGRAZIONE_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE `movimenti` ADD COLUMN `contoDestinazioneId` INTEGER " +
                "REFERENCES `conti`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_movimenti_contoDestinazioneId` " +
                "ON `movimenti` (`contoDestinazioneId`)"
        )
    }
}

/**
 * Versione 7 -> 8: le categorie si possono archiviare.
 *
 * Una colonna con un DEFAULT e basta: tutte le categorie esistenti erano in
 * uso, e 0 e' esattamente "non archiviata". Il DEFAULT deve combaciare con
 * `@ColumnInfo(defaultValue = "0")` su `Categoria.archiviata`.
 */
val MIGRAZIONE_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `categorie` ADD COLUMN `archiviata` INTEGER NOT NULL DEFAULT 0")
    }
}

@Database(
    entities = [Movimento::class, Categoria::class, Ricorrenza::class, Conto::class],
    version = 8,
    exportSchema = true
)
@TypeConverters(Convertitori::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun movimentoDao(): MovimentoDao
    abstract fun categoriaDao(): CategoriaDao
    abstract fun ricorrenzaDao(): RicorrenzaDao
    abstract fun contoDao(): ContoDao

    companion object {
        // @Volatile + synchronized: garantiscono che il database venga aperto
        // una volta sola anche se due thread lo chiedono nello stesso istante.
        @Volatile
        private var istanza: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            istanza ?: synchronized(this) {
                istanza ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "spese.db"
                )
                    .addMigrations(
                        MIGRAZIONE_1_2, MIGRAZIONE_2_3, MIGRAZIONE_3_4, MIGRAZIONE_4_5,
                        MIGRAZIONE_5_6, MIGRAZIONE_6_7, MIGRAZIONE_7_8
                    )
                    // Su un'installazione nuova la migrazione non gira mai:
                    // Room crea le tabelle vuote e basta. Senza questo callback
                    // l'utente aprirebbe l'app senza nemmeno una categoria.
                    .addCallback(object : RoomDatabase.Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.seminaCategorie()
                            // Senza, la prima operazione registrata verrebbe
                            // rifiutata: il suo contoId di default punta a un
                            // conto che non c'e'.
                            db.seminaConto()
                        }
                    })
                    .build()
                    .also { istanza = it }
            }
    }
}
