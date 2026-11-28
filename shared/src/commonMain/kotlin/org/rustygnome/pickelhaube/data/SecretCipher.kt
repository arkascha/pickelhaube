package org.rustygnome.pickelhaube.data

/**
 * Encrypts small secrets (the FRITZ!Box password) with a key held in the system's key store (the
 * Android Keystore, the iOS Keychain), so the password never sits in plain text in the preferences.
 */
internal expect object SecretCipher {
    fun encrypt(plain: String): String

    /** Null when it cannot be decrypted – the key is lost (e.g. after a restore on another device): the user re-enters the password. */
    fun decrypt(encoded: String): String?
}
