package com.kairos.handshake.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Plain Room for now. SQLCipher with a Keystore-wrapped key is decided in M4
 * and recorded in README.
 */
@Database(
    entities = [Deal::class, Contact::class, VoiceProfile::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun deals(): DealDao
    abstract fun contacts(): ContactDao
    abstract fun voice(): VoiceProfileDao

    companion object {
        const val NAME = "handshake.db"

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME).build()
    }
}
