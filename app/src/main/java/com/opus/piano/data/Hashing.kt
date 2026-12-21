package com.opus.piano.data

import java.security.MessageDigest

/** Lowercase hexadecimal SHA-256 digest of raw bytes; the one implementation for the app. */
internal fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

/** Lowercase hexadecimal SHA-1 digest; used only to verify Wikimedia source revisions. */
internal fun sha1Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
