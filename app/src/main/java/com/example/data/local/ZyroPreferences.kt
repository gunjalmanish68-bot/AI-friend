package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

private val Context.zyroDataStore by preferencesDataStore(name = "zyro_settings")

/**
 * Local DataStore + SharedPreferences bridge so background services (ZyroGuardService,
 * ZyroCallScreeningService, BootCompletedReceiver, ScheduledOrderReceiver) can synchronously
 * read/write shield alerts, allowlist rules, service toggles, and vault hashes even when UI is closed.
 */
class ZyroPreferences(private val context: Context) {

    private val sharedPrefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "zyro_bg_bridge"
        private const val KEY_ACTIVE_SCAM_CALLS = "active_scam_calls_json"
        private const val KEY_ALLOWLIST_PATTERNS = "allowlist_patterns_json"
        private const val KEY_IGNORED_THREAT_IDS = "ignored_threat_ids_json"
        private const val KEY_PENDING_ORDERS_JSON = "pending_orders_json"
        private const val KEY_VAULT_SALT = "vault_salt"
        private const val KEY_VAULT_HASH = "vault_hash"
        private const val KEY_VAULT_UNLOCKED = "vault_unlocked"
        private const val KEY_CONTINUOUS_GUARD = "continuous_guard"
        private const val KEY_ALWAYS_ON_SERVICE = "always_on_service"
        private const val KEY_WAKE_WORD = "wake_word"
        private const val KEY_TTS_ENABLED = "tts_enabled"

        private val DS_ALWAYS_ON = booleanPreferencesKey("always_on_service")
        private val DS_WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        private val DS_TTS = booleanPreferencesKey("tts_enabled")
        private val DS_CONTINUOUS_GUARD = booleanPreferencesKey("continuous_guard_enabled")
        private val DS_VAULT_HASH = stringPreferencesKey("vault_passphrase_hash")
    }

    val alwaysOnFlow: Flow<Boolean> = context.zyroDataStore.data.map { it[DS_ALWAYS_ON] ?: false }
    val wakeWordFlow: Flow<Boolean> = context.zyroDataStore.data.map { it[DS_WAKE_WORD] ?: false }
    val ttsEnabledFlow: Flow<Boolean> = context.zyroDataStore.data.map { it[DS_TTS] ?: true }
    val continuousGuardFlow: Flow<Boolean> = context.zyroDataStore.data.map { it[DS_CONTINUOUS_GUARD] ?: true }

    suspend fun saveToggles(
        alwaysOn: Boolean,
        wakeWord: Boolean,
        ttsEnabled: Boolean,
        continuousGuard: Boolean
    ) {
        context.zyroDataStore.edit { prefs ->
            prefs[DS_ALWAYS_ON] = alwaysOn
            prefs[DS_WAKE_WORD] = wakeWord
            prefs[DS_TTS] = ttsEnabled
            prefs[DS_CONTINUOUS_GUARD] = continuousGuard
        }
        sharedPrefs.edit()
            .putBoolean(KEY_ALWAYS_ON_SERVICE, alwaysOn)
            .putBoolean(KEY_WAKE_WORD, wakeWord)
            .putBoolean(KEY_TTS_ENABLED, ttsEnabled)
            .putBoolean(KEY_CONTINUOUS_GUARD, continuousGuard)
            .apply()
    }

    fun isAlwaysOnSync(): Boolean = sharedPrefs.getBoolean(KEY_ALWAYS_ON_SERVICE, false)
    fun isWakeWordSync(): Boolean = sharedPrefs.getBoolean(KEY_WAKE_WORD, false)
    fun isContinuousGuardSync(): Boolean = sharedPrefs.getBoolean(KEY_CONTINUOUS_GUARD, true)

    suspend fun saveVaultPassphrase(passphrase: String): String {
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val salt = saltBytes.joinToString("") { "%02x".format(it) }
        val hash = sha256("$salt:$passphrase")
        sharedPrefs.edit()
            .putString(KEY_VAULT_SALT, salt)
            .putString(KEY_VAULT_HASH, hash)
            .putBoolean(KEY_VAULT_UNLOCKED, false)
            .apply()
        context.zyroDataStore.edit { it[DS_VAULT_HASH] = "$salt:$hash" }
        return "$salt:$hash"
    }

    suspend fun syncVaultHashFromCloud(combinedSaltHash: String) {
        if (combinedSaltHash.contains(":")) {
            val parts = combinedSaltHash.split(":", limit = 2)
            sharedPrefs.edit()
                .putString(KEY_VAULT_SALT, parts[0])
                .putString(KEY_VAULT_HASH, parts[1])
                .apply()
            context.zyroDataStore.edit { it[DS_VAULT_HASH] = combinedSaltHash }
        } else if (combinedSaltHash.isBlank()) {
            clearVaultPassphrase()
        }
    }

    suspend fun clearVaultPassphrase() {
        sharedPrefs.edit()
            .remove(KEY_VAULT_SALT)
            .remove(KEY_VAULT_HASH)
            .putBoolean(KEY_VAULT_UNLOCKED, true)
            .apply()
        context.zyroDataStore.edit { it.remove(DS_VAULT_HASH) }
    }

    fun hasVaultPassphrase(): Boolean = !sharedPrefs.getString(KEY_VAULT_HASH, null).isNullOrBlank()

    fun isVaultUnlocked(): Boolean {
        if (!hasVaultPassphrase()) return true
        return sharedPrefs.getBoolean(KEY_VAULT_UNLOCKED, false)
    }

    fun verifyAndUnlockVault(passphrase: String): Boolean {
        val salt = sharedPrefs.getString(KEY_VAULT_SALT, null) ?: return false
        val expected = sharedPrefs.getString(KEY_VAULT_HASH, null) ?: return false
        val actual = sha256("$salt:$passphrase")
        val ok = actual == expected
        if (ok) {
            sharedPrefs.edit().putBoolean(KEY_VAULT_UNLOCKED, true).apply()
        }
        return ok
    }

    fun lockVault() {
        if (hasVaultPassphrase()) {
            sharedPrefs.edit().putBoolean(KEY_VAULT_UNLOCKED, false).apply()
        }
    }

    fun addIgnoredThreatId(threatId: String) {
        val current = getIgnoredThreatIds().toMutableSet()
        current.add(threatId)
        sharedPrefs.edit().putString(KEY_IGNORED_THREAT_IDS, JSONArray(current.toList()).toString()).apply()
    }

    fun removeIgnoredThreatId(threatId: String) {
        val current = getIgnoredThreatIds().toMutableSet()
        current.remove(threatId)
        sharedPrefs.edit().putString(KEY_IGNORED_THREAT_IDS, JSONArray(current.toList()).toString()).apply()
    }

    fun getIgnoredThreatIds(): Set<String> {
        val raw = sharedPrefs.getString(KEY_IGNORED_THREAT_IDS, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun saveAllowlistPatterns(patterns: List<String>) {
        sharedPrefs.edit().putString(KEY_ALLOWLIST_PATTERNS, JSONArray(patterns).toString()).apply()
    }

    fun getAllowlistPatterns(): List<String> {
        val raw = sharedPrefs.getString(KEY_ALLOWLIST_PATTERNS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    data class LocalScamCallAlert(
        val id: String,
        val phoneNumber: String,
        val reason: String,
        val timestampMillis: Long
    )

    fun recordScamCallAlert(phoneNumber: String, reason: String) {
        val existing = getScamCallAlerts().toMutableList()
        val id = "call_${phoneNumber.filter { it.isDigit() || it == '+' }.ifBlank { "unknown" }}_${System.currentTimeMillis() / 60000}"
        existing.removeAll { it.id == id }
        existing.add(0, LocalScamCallAlert(id, phoneNumber, reason, System.currentTimeMillis()))
        val trimmed = existing.take(15)
        val arr = JSONArray()
        trimmed.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("phoneNumber", item.phoneNumber)
                    put("reason", item.reason)
                    put("timestampMillis", item.timestampMillis)
                }
            )
        }
        sharedPrefs.edit().putString(KEY_ACTIVE_SCAM_CALLS, arr.toString()).apply()
    }

    fun getScamCallAlerts(): List<LocalScamCallAlert> {
        val raw = sharedPrefs.getString(KEY_ACTIVE_SCAM_CALLS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                LocalScamCallAlert(
                    id = obj.optString("id"),
                    phoneNumber = obj.optString("phoneNumber"),
                    reason = obj.optString("reason"),
                    timestampMillis = obj.optLong("timestampMillis")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun removeScamCallAlert(id: String) {
        val remaining = getScamCallAlerts().filterNot { it.id == id }
        val arr = JSONArray()
        remaining.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("phoneNumber", item.phoneNumber)
                    put("reason", item.reason)
                    put("timestampMillis", item.timestampMillis)
                }
            )
        }
        sharedPrefs.edit().putString(KEY_ACTIVE_SCAM_CALLS, arr.toString()).apply()
    }

    data class LocalScheduledAlarmMeta(
        val orderId: String,
        val actionType: String,
        val targetName: String,
        val targetContact: String,
        val messageBody: String,
        val triggerAtMillis: Long
    )

    fun savePendingAlarmMeta(meta: LocalScheduledAlarmMeta) {
        val list = getPendingAlarmMetas().filterNot { it.orderId == meta.orderId }.toMutableList()
        list.add(meta)
        writePendingAlarmMetas(list)
    }

    fun removePendingAlarmMeta(orderId: String) {
        writePendingAlarmMetas(getPendingAlarmMetas().filterNot { it.orderId == orderId })
    }

    fun getPendingAlarmMetas(): List<LocalScheduledAlarmMeta> {
        val raw = sharedPrefs.getString(KEY_PENDING_ORDERS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                LocalScheduledAlarmMeta(
                    orderId = obj.optString("orderId"),
                    actionType = obj.optString("actionType"),
                    targetName = obj.optString("targetName"),
                    targetContact = obj.optString("targetContact"),
                    messageBody = obj.optString("messageBody"),
                    triggerAtMillis = obj.optLong("triggerAtMillis")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writePendingAlarmMetas(list: List<LocalScheduledAlarmMeta>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("orderId", item.orderId)
                    put("actionType", item.actionType)
                    put("targetName", item.targetName)
                    put("targetContact", item.targetContact)
                    put("messageBody", item.messageBody)
                    put("triggerAtMillis", item.triggerAtMillis)
                }
            )
        }
        sharedPrefs.edit().putString(KEY_PENDING_ORDERS_JSON, arr.toString()).apply()
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
