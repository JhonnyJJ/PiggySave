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

@Database(
    entities = [Movimento::class, Categoria::class, Ricorrenza::class],
    version = 3,
    exportSchema = true
)
@TypeConverters(Convertitori::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun movimentoDao(): MovimentoDao
    abstract fun categoriaDao(): CategoriaDao
    abstract fun ricorrenzaDao(): RicorrenzaDao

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
                    .addMigrations(MIGRAZIONE_1_2, MIGRAZIONE_2_3)
                    // Su un'installazione nuova la migrazione non gira mai:
                    // Room crea le tabelle vuote e basta. Senza questo callback
                    // l'utente aprirebbe l'app senza nemmeno una categoria.
                    .addCallback(object : RoomDatabase.Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.seminaCategorie()
                        }
                    })
                    .build()
                    .also { istanza = it }
            }
    }
}
