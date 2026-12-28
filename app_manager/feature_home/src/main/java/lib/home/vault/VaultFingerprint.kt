package lib.home.vault

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import lib.home.R
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Opens the vault with a fingerprint or the face: its key, sealed with one of the phone's secure
 * hardware that only works after them. The password always opens it too; if the fingerprints of the
 * phone change, only the password does until this is turned on again.
 */
internal class VaultFingerprint(context: Context) {

    private val context = context.applicationContext
    private val file = File(this.context.filesDir, "vault-fingerprint")

    val isOn: Boolean get() = isAvailable && file.isFile

    val isAvailable: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            context.getSystemService(BiometricManager::class.java)?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS

    fun turnOff() {
        file.delete()
        runCatching { store().deleteEntry(ALIAS) }
    }

    fun turnOn(activity: Activity, key: Vault.Key, onDone: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return onDone(false)
        val cipher = runCatching { cipher().apply { init(Cipher.ENCRYPT_MODE, newKey()) } }
            .onFailure { Log.w(TAG, "no key of the phone", it) }.getOrNull() ?: return onDone(false)
        ask(activity, cipher) { allowed ->
            val isDone = allowed != null && runCatching { file.writeBytes(allowed.iv + allowed.doFinal(key.bytes)) }.isSuccess
            if (!isDone) turnOff()
            onDone(isDone)
        }
    }

    /** Gives the key, or null if it isn't opened so. */
    fun open(activity: Activity, onDone: (Vault.Key?) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return onDone(null)
        val sealed = runCatching { file.readBytes() }.getOrNull() ?: return onDone(null)
        val cipher = runCatching {
            cipher().apply { init(Cipher.DECRYPT_MODE, store().getKey(ALIAS, null) as SecretKey, GCMParameterSpec(TAG_BITS, sealed, 0, NONCE)) }
        }.getOrElse {
            // Another fingerprint was added to the phone: this key doesn't work any more
            Log.w(TAG, "the phone's key is gone", it)
            turnOff()
            return onDone(null)
        }
        ask(activity, cipher) { allowed ->
            onDone(allowed?.let { runCatching { Vault.Key(it.doFinal(sealed, NONCE, sealed.size - NONCE)) }.getOrNull() })
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun ask(activity: Activity, cipher: Cipher, onAnswer: (Cipher?) -> Unit) {
        val executor = ContextCompat.getMainExecutor(activity)
        BiometricPrompt.Builder(activity)
            .setTitle(activity.getString(R.string.vault_title))
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButton(activity.getString(R.string.vault_with_password), executor) { _, _ -> onAnswer(null) }
            .build()
            .authenticate(BiometricPrompt.CryptoObject(cipher), CancellationSignal(), executor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onAnswer(result.cryptoObject?.cipher)
                override fun onAuthenticationError(code: Int, message: CharSequence?) = onAnswer(null)
            })
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun newKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).run {
        init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                .build()
        )
        generateKey()
    }

    private fun cipher() = Cipher.getInstance("AES/GCM/NoPadding")

    private fun store() = KeyStore.getInstance(STORE).apply { load(null) }

    private companion object {
        const val TAG = "VaultFingerprint"
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "vault"
        const val NONCE = 12
        const val TAG_BITS = 128
    }
}
