package com.garminwidget.data.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.garminwidget.data.model.DashboardSnapshot
import com.garminwidget.data.model.GarminRegion
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.garminDataStore by preferencesDataStore(name = "garmin_widget_prefs")

data class WidgetSettings(
    val apiKey: String = "",
    val region: GarminRegion = GarminRegion.GLOBAL,
    val stepGoal: Int = 10_000,
    val refreshIntervalMinutes: Int = 30,
)

class SecurePreferences(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val API_KEY_ENC = stringPreferencesKey("api_key_enc")
        val JWT_ENC = stringPreferencesKey("jwt_enc")
        val JWT_EXPIRY_MS = longPreferencesKey("jwt_expiry_ms")
        val REGION = stringPreferencesKey("region")
        val STEP_GOAL = intPreferencesKey("step_goal")
        val REFRESH_MINUTES = intPreferencesKey("refresh_minutes")
        val SNAPSHOT_JSON = stringPreferencesKey("snapshot_json")
    }

    suspend fun getSettings(): WidgetSettings {
        val prefs = context.garminDataStore.data.first()
        val apiKey = prefs[Keys.API_KEY_ENC]?.let(::decrypt).orEmpty()
        val regionName = prefs[Keys.REGION] ?: GarminRegion.GLOBAL.name
        val region = runCatching { GarminRegion.valueOf(regionName) }.getOrDefault(GarminRegion.GLOBAL)
        return WidgetSettings(
            apiKey = apiKey,
            region = region,
            stepGoal = (prefs[Keys.STEP_GOAL] ?: 10_000).coerceIn(1_000, 100_000),
            refreshIntervalMinutes = (prefs[Keys.REFRESH_MINUTES] ?: 30).coerceIn(15, 240),
        )
    }

    suspend fun saveSettings(settings: WidgetSettings) {
        val previous = getSettings()
        val keyChanged = previous.apiKey != settings.apiKey || previous.region != settings.region
        context.garminDataStore.edit { prefs ->
            if (settings.apiKey.isBlank()) {
                prefs.remove(Keys.API_KEY_ENC)
            } else {
                prefs[Keys.API_KEY_ENC] = encrypt(settings.apiKey.trim())
            }
            prefs[Keys.REGION] = settings.region.name
            prefs[Keys.STEP_GOAL] = settings.stepGoal.coerceIn(1_000, 100_000)
            prefs[Keys.REFRESH_MINUTES] = settings.refreshIntervalMinutes.coerceIn(15, 240)
            if (keyChanged) {
                prefs.remove(Keys.JWT_ENC)
                prefs.remove(Keys.JWT_EXPIRY_MS)
            }
        }
    }

    suspend fun getCachedJwt(): Pair<String, Long>? {
        val prefs = context.garminDataStore.data.first()
        val enc = prefs[Keys.JWT_ENC] ?: return null
        val expiryMs = prefs[Keys.JWT_EXPIRY_MS] ?: 0L
        val token = decrypt(enc) ?: return null
        return token to expiryMs
    }

    suspend fun saveJwt(token: String, expiryEpochMs: Long) {
        context.garminDataStore.edit { prefs ->
            prefs[Keys.JWT_ENC] = encrypt(token)
            prefs[Keys.JWT_EXPIRY_MS] = expiryEpochMs
        }
    }

    suspend fun clearJwt() {
        context.garminDataStore.edit { prefs ->
            prefs.remove(Keys.JWT_ENC)
            prefs.remove(Keys.JWT_EXPIRY_MS)
        }
    }

    suspend fun getSnapshot(): DashboardSnapshot? {
        val raw = context.garminDataStore.data.first()[Keys.SNAPSHOT_JSON] ?: return null
        return runCatching { json.decodeFromString<DashboardSnapshot>(raw) }.getOrNull()
    }

    suspend fun saveSnapshot(snapshot: DashboardSnapshot) {
        context.garminDataStore.edit { prefs ->
            prefs[Keys.SNAPSHOT_JSON] = json.encodeToString(snapshot)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$ivB64:$dataB64"
    }

    private fun decrypt(encoded: String): String? = runCatching {
        val parts = encoded.split(":")
        if (parts.size != 2) return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "garmin_widget_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
