package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AccountPlatform
import com.example.domain.model.UserSession
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "melcloud_secure_session"
)

class SecureSessionStore(private val context: Context) {

  private object Keys {
    val PLATFORM = stringPreferencesKey("platform")
    val EMAIL = stringPreferencesKey("email")
    val DISPLAY_NAME = stringPreferencesKey("display_name")
    val ENCRYPTED_ACCESS_TOKEN = stringPreferencesKey("encrypted_context_key")
    val ENCRYPTED_REFRESH_TOKEN = stringPreferencesKey("encrypted_refresh_token")
    val TOKEN_EXPIRY = longPreferencesKey("token_expiry_epoch_sec")
    val USE_FAHRENHEIT = booleanPreferencesKey("use_fahrenheit")
  }

  val sessionFlow: Flow<UserSession?> = context.sessionDataStore.data.map { prefs ->
    val email = prefs[Keys.EMAIL] ?: return@map null
    val encryptedAccess = prefs[Keys.ENCRYPTED_ACCESS_TOKEN] ?: return@map null
    val accessToken = decryptToken(encryptedAccess) ?: return@map null
    val refreshToken = prefs[Keys.ENCRYPTED_REFRESH_TOKEN]?.let { decryptToken(it) }
    val platform = prefs[Keys.PLATFORM]?.let { name ->
      AccountPlatform.entries.firstOrNull { it.name == name }
    } ?: AccountPlatform.MELCLOUD_HOME

    UserSession(
      platform = platform,
      email = email,
      displayName = prefs[Keys.DISPLAY_NAME] ?: email,
      accessToken = accessToken,
      refreshToken = refreshToken,
      tokenExpiryEpochSec = prefs[Keys.TOKEN_EXPIRY] ?: 0L,
      useFahrenheit = prefs[Keys.USE_FAHRENHEIT] ?: false,
    )
  }

  suspend fun getLastEmail(): String? = context.sessionDataStore.data.first()[Keys.EMAIL]

  suspend fun getLastPlatform(): AccountPlatform {
    val saved = context.sessionDataStore.data.first()[Keys.PLATFORM]
    return AccountPlatform.entries.firstOrNull { it.name == saved }
      ?: AccountPlatform.MELCLOUD_HOME
  }

  suspend fun saveSession(session: UserSession) {
    val encryptedAccess = encryptToken(session.accessToken)
    val encryptedRefresh = session.refreshToken?.let { encryptToken(it) }
    context.sessionDataStore.edit { prefs ->
      prefs[Keys.PLATFORM] = session.platform.name
      prefs[Keys.EMAIL] = session.email
      prefs[Keys.DISPLAY_NAME] = session.displayName
      prefs[Keys.ENCRYPTED_ACCESS_TOKEN] = encryptedAccess
      if (encryptedRefresh != null) {
        prefs[Keys.ENCRYPTED_REFRESH_TOKEN] = encryptedRefresh
      } else {
        prefs.remove(Keys.ENCRYPTED_REFRESH_TOKEN)
      }
      prefs[Keys.TOKEN_EXPIRY] = session.tokenExpiryEpochSec
      prefs[Keys.USE_FAHRENHEIT] = session.useFahrenheit
    }
  }

  suspend fun clearSession(keepPreferences: Boolean = true) {
    context.sessionDataStore.edit { prefs ->
      val savedEmail = prefs[Keys.EMAIL]
      val savedPlatform = prefs[Keys.PLATFORM]
      prefs.clear()
      if (keepPreferences) {
        if (!savedEmail.isNullOrBlank()) prefs[Keys.EMAIL] = savedEmail
        if (!savedPlatform.isNullOrBlank()) prefs[Keys.PLATFORM] = savedPlatform
      }
    }
  }

  private fun getOrCreateKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val keyGenerator = KeyGenerator.getInstance(
      KeyProperties.KEY_ALGORITHM_AES,
      ANDROID_KEYSTORE,
    )
    val spec = KeyGenParameterSpec.Builder(
      KEY_ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  private fun encryptToken(plainText: String): String {
    return runCatching {
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
      val iv = cipher.iv
      val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
      val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
      val dataB64 = Base64.encodeToString(cipherText, Base64.NO_WRAP)
      "$ivB64:$dataB64"
    }.getOrElse {
      Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }
  }

  private fun decryptToken(stored: String): String? {
    return runCatching {
      if (!stored.contains(":")) {
        val keyStoreAvailable = runCatching { KeyStore.getInstance(ANDROID_KEYSTORE) }.isSuccess
        if (keyStoreAvailable) return null
        return String(Base64.decode(stored, Base64.NO_WRAP), Charsets.UTF_8)
      }
      val parts = stored.split(":", limit = 2)
      val iv = Base64.decode(parts[0], Base64.NO_WRAP)
      val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
      String(cipher.doFinal(cipherText), Charsets.UTF_8)
    }.getOrNull()
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "melcloud_session_aes_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
  }
}
