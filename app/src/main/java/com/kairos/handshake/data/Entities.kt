package com.kairos.handshake.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class DealStatus { SIGNED, DONE }

/**
 * A deal is stored only once both phones have signed it.
 * Fields mirror the canonical bytes, plus the signatures and status.
 */
@Entity(tableName = "deals", indices = [Index("status"), Index("ownerId"), Index("receiverId")])
data class Deal(
    @PrimaryKey val id: String,
    val ownerId: String,
    val receiverId: String,
    val item: String,
    val dueIso: String?,
    val createdAt: Long,
    /** The one sentence the deal came from. The only text kept from listening. */
    val sourceText: String,
    val photoSha256: String?,
    /** Labels of the attached photo, separated by "|". Shown only, not signed. */
    @ColumnInfo(defaultValue = "NULL") val photoLabels: String? = null,
    val status: DealStatus,
    /** Base64 DER signatures over the canonical bytes. */
    val ownerSig: String,
    val receiverSig: String,
    /** Receiver's signature over canonical bytes plus "DONE". */
    val doneSig: String? = null,
    val doneAt: Long? = null,
)

/** A table member. Trusted only after the signed join or member handshake. */
@Entity(tableName = "contacts")
data class Contact(
    @PrimaryKey val id: String,
    val name: String,
    /** X.509 encoded EC P-256 public key, base64. */
    val publicKey: String,
    val trusted: Boolean,
    val pairedAt: Long,
)

/**
 * The owner's enrolled voice: the average speaker embedding of the enrollment sentences.
 * A vector of numbers, not audio. One row.
 */
@Entity(tableName = "voice_profile")
class VoiceProfile(
    @PrimaryKey val id: Int = OWNER,
    /** Little-endian float32 values. */
    val embedding: ByteArray,
    val samples: Int,
    val createdAt: Long,
) {
    companion object {
        const val OWNER = 0
    }
}
