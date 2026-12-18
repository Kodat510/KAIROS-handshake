package com.kairos.handshake.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Plain Room for now. SQLCipher with a Keystore-wrapped key is decided in M4
 * and recorded in README.
 */
@Database(entities = [Deal::class, Contact::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun deals(): DealDao
    abstract fun contacts(): ContactDao

    companion object {
        const val NAME = "handshake.db"

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME).build()
    }
}
