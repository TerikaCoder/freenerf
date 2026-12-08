package dev.freenerf.app.ui

import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal fun matchesDeveloperUnlockPassword(password: CharArray): Boolean {
    val spec = PBEKeySpec(password, DEVELOPER_PASSWORD_SALT, 120_000, 256)
    return try {
        val (factory, expectedHash) = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256") to DEVELOPER_PASSWORD_HASH
        } catch (_: NoSuchAlgorithmException) {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1") to LEGACY_DEVELOPER_PASSWORD_HASH
        }
        val candidate = factory
            .generateSecret(spec)
            .encoded
        try {
            MessageDigest.isEqual(candidate, expectedHash)
        } finally {
            candidate.fill(0)
        }
    } finally {
        spec.clearPassword()
        password.fill('\u0000')
    }
}

private val DEVELOPER_PASSWORD_SALT =
    byteArrayOf(
        0x91.toByte(), 0xD6.toByte(), 0xCC.toByte(), 0x35, 0xCB.toByte(), 0x23, 0x8C.toByte(), 0x17,
        0xA8.toByte(), 0xE4.toByte(), 0x90.toByte(), 0x1F, 0x86.toByte(), 0xFD.toByte(), 0x8A.toByte(), 0x5B,
    )

private val DEVELOPER_PASSWORD_HASH = byteArrayOf(
    0x4B, 0x59, 0xBE.toByte(), 0xC0.toByte(), 0xD0.toByte(), 0x34, 0xD5.toByte(), 0xE9.toByte(),
    0xC9.toByte(), 0xB9.toByte(), 0x05, 0xE9.toByte(), 0xB7.toByte(), 0xC4.toByte(), 0x95.toByte(), 0x79,
    0x8C.toByte(), 0xE2.toByte(), 0x54, 0xF4.toByte(), 0x56, 0x48, 0xB8.toByte(), 0xF3.toByte(),
    0x6F, 0x58, 0x3E, 0x1E, 0xF1.toByte(), 0x77, 0xC0.toByte(), 0x6E,
)

private val LEGACY_DEVELOPER_PASSWORD_HASH =
    "8f2f2510a41cdf0807a859a4acaf0e455c0333652f73652c983ea9f0d058df21"
        .chunked(2)
        .map { it.toInt(16).toByte() }
        .toByteArray()
