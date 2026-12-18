package com.kairos.handshake.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DealDao {
    @Query("SELECT * FROM deals WHERE status = 'SIGNED' ORDER BY dueIso IS NULL, dueIso, createdAt")
    fun observeOpen(): Flow<List<Deal>>

    @Query("SELECT * FROM deals WHERE id = :id")
    suspend fun get(id: String): Deal?

    @Query("SELECT COUNT(*) FROM deals")
    fun observeCount(): Flow<Int>

    @Upsert
    suspend fun upsert(deal: Deal)

    @Query("DELETE FROM deals")
    suspend fun deleteAll()
}

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts ORDER BY name")
    fun observeAll(): Flow<List<Contact>>

    @Query("SELECT * FROM contacts WHERE id = :id")
    suspend fun get(id: String): Contact?

    @Query("SELECT COUNT(*) FROM contacts")
    fun observeCount(): Flow<Int>

    @Upsert
    suspend fun upsert(contact: Contact)

    @Query("DELETE FROM contacts")
    suspend fun deleteAll()
}
