package com.nimaa.hidara.data.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.nimaa.hidara.data.innertube.YtmAuth
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Who is signed in, as YouTube Music's account menu shows them. */
data class AccountInfo(val name: String, val handle: String?, val photo: String?)

/**
 * The YouTube Music session, kept on this phone only. The cookies are
 * encrypted with a key that never leaves the Android Keystore, so a copy of
 * the app's files alone can't be used to sign in elsewhere.
 */
class AccountStore(context: Context) {
    private val prefs = context.getSharedPreferences("account", Context.MODE_PRIVATE)

    private val _auth = MutableStateFlow(load())
    val auth: StateFlow<YtmAuth?> = _auth.asStateFlow()

    private val _info = MutableStateFlow(
        prefs.getString("name", null)?.let { AccountInfo(it, prefs.getString("handle", null), prefs.getString("photo", null)) },
    )
    val info: StateFlow<AccountInfo?> = _info.asStateFlow()

    val current: YtmAuth? get() = _auth.value

    fun signIn(cookie: String) {
        prefs.edit().putString("cookie", encrypt(cookie)).apply()
        _auth.value = YtmAuth(cookie)
    }

    fun setInfo(info: AccountInfo) {
        prefs.edit().putString("name", info.name).putString("handle", info.handle).putString("photo", info.photo).apply()
        _info.value = info
    }

    fun signOut() {
        prefs.edit().clear().apply()
        _auth.value = null
        _info.value = null
    }

    private fun load(): YtmAuth? {
        val stored = prefs.getString("cookie", null) ?: return null
        return runCatching { YtmAuth(decrypt(stored)) }.getOrNull()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(text.toByteArray())
        return Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String {
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        return String(cipher.doFinal(bytes, 12, bytes.size - 12))
    }

    companion object {
        private const val ALIAS = "hidara_ytm"
        private const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
