package com.kairos.handshake.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DealDao {
    @Query("SELECT * FROM deals WHERE status = 'SIGNED' ORDER BY dueIso IS NULL, dueIso, createdAt")
    fun observeOpen(): Flow<List<Deal>>

    /** Open and recently done deals for Home: open first by due time, then done, newest first. */
    @Query("SELECT * FROM deals WHERE status = 'SIGNED' OR doneAt > :doneSince ORDER BY status = 'DONE', dueIso IS NULL, dueIso, doneAt DESC")
    fun observeHome(doneSince: Long): Flow<List<Deal>>

    @Query("SELECT * FROM deals WHERE status = 'SIGNED'")
    suspend fun open(): List<Deal>

    @Query("SELECT * FROM deals WHERE status = 'SIGNED' AND (ownerId = :memberId OR receiverId = :memberId)")
    suspend fun openWith(memberId: String): List<Deal>

    @Query("SELECT * FROM deals WHERE id = :id")
    suspend fun get(id: String): Deal?

    @Query("SELECT * FROM deals WHERE id = :id")
    fun observe(id: String): Flow<Deal?>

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

@Dao
interface VoiceProfileDao {
    @Query("SELECT * FROM voice_profile WHERE id = 0")
    suspend fun get(): VoiceProfile?

    @Query("SELECT COUNT(*) FROM voice_profile")
    fun observeCount(): Flow<Int>

    @Upsert
    suspend fun upsert(profile: VoiceProfile)

    @Query("DELETE FROM voice_profile")
    suspend fun deleteAll()
}
