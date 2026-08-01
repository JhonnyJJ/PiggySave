package com.matteo.spese.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

/**
 * SQLite non sa cosa sia un enum Kotlin: sa solo testo, numeri e blob.
 * Questi due metodi insegnano a Room come convertire Categoria <-> String.
 */
class Convertitori {
    @TypeConverter
    fun categoriaToString(c: Categoria): String = c.name

    @TypeConverter
    fun stringToCategoria(s: String): Categoria =
        // Se un domani rinomini o togli una categoria, i dati vecchi nel DB
        // conterranno un nome che non esiste piu'. Senza questo fallback
        // l'app crasherebbe all'avvio invece di degradare in modo pulito.
        runCatching { Categoria.valueOf(s) }.getOrDefault(Categoria.ALTRO)
}

@Database(
    entities = [Spesa::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(Convertitori::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun spesaDao(): SpesaDao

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
                ).build().also { istanza = it }
            }
    }
}
