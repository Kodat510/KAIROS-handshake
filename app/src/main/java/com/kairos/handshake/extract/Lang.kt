package com.kairos.handshake.extract

/** The owner's speaking language, chosen in Settings (no automatic detection). */
enum class Lang(val code: String) {
    ENGLISH("en"), HINDI("hi"), TAMIL("ta"), KANNADA("kn");

    companion object {
        fun of(code: String?) = entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}
