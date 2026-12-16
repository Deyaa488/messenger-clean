package app.getknit.knit.data.backup

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesFileSerializer
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import app.getknit.knit.data.settings.SettingsKeys
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream

/**
 * The settings entry: the one preferences DataStore, re-serialized by DataStore's own file serializer
 * so the restored phone opens it as the file it always had, minus what is about this phone rather than
 * this person ([SettingsKeys.TRANSIENT_PREFIXES]), plus the two keys a restore has to set —
 * [SettingsKeys.ONBOARDING_SEEN] (or the name page would save its empty field over the restored name) and
 * [SettingsKeys.RESTORE_PENDING] (the mesh's first-start hooks). Every other key is carried as it is, so a
 * setting added later is never silently lost from backups.
 *
 * Custom Knit SharedPreferences stores ([CUSTOM_PREF_STORES]) are also bundled inside the encrypted
 * settings entry via [exportWithCustomPrefs] and extracted back on restore via [extractCustomPrefs] +
 * [restoreCustomPrefs], keeping the archive wire format backward-compatible while making Knit's own
 * recovery-key-encrypted backup the sole backup path for all user state.
 */
object SettingsSnapshot {
    /** Reserved DataStore transport key carrying serialized custom SharedPreferences inside encrypted backups. */
    const val CUSTOM_PREFS_BACKUP_KEY = "knit_custom_prefs_backup_v1"

    /** All custom SharedPreferences stores excluded from Android Auto Backup and preserved by encrypted backups. */
    val CUSTOM_PREF_STORES: List<String> =
        listOf(
            "knit_community_moderation_v1",
            "knit_deleted_for_everyone_v1",
            "knit_view_once_consumed",
            "knit_conv_prefs",
            "knit_app_locale",
            "knit_dev_local",
            "knit_dev_prefs_v1",
        )

    /** [prefs] minus the transient keys, as the bytes of a preferences file. */
    suspend fun export(
        prefs: Preferences,
        out: OutputStream,
    ) {
        PreferencesFileSerializer.writeTo(strip(prefs), out)
    }

    /** [prefs] minus transient keys, plus a JSON snapshot of all [CUSTOM_PREF_STORES] for encrypted backup. */
    suspend fun exportWithCustomPrefs(
        context: Context,
        prefs: Preferences,
        out: OutputStream,
    ) {
        val cleaned = strip(prefs).toMutablePreferences()
        val customJson = serializeCustomPrefs(context)
        if (customJson != null) {
            cleaned[stringPreferencesKey(CUSTOM_PREFS_BACKUP_KEY)] = customJson
        }
        PreferencesFileSerializer.writeTo(cleaned.toPreferences(), out)
    }

    /** The backup's settings, read from its entry and marked as a restore — what [export] wrote, plus the two keys. */
    suspend fun forRestore(input: InputStream): Preferences {
        val restored = PreferencesFileSerializer.readFrom(input).toMutablePreferences()
        restored[booleanPreferencesKey(SettingsKeys.ONBOARDING_SEEN)] = true
        restored[booleanPreferencesKey(SettingsKeys.RESTORE_PENDING)] = true
        return restored.toPreferences()
    }

    /** Strips [CUSTOM_PREFS_BACKUP_KEY] from [prefs] and returns `(cleanPrefs, customPrefsJson)`. */
    fun extractCustomPrefs(prefs: Preferences): Pair<Preferences, String?> {
        val key = stringPreferencesKey(CUSTOM_PREFS_BACKUP_KEY)
        val payload = prefs[key] ?: return prefs to null
        val cleaned = prefs.toMutablePreferences()
        cleaned.remove(key)
        return cleaned.toPreferences() to payload
    }

    /** Serializes all non-empty [CUSTOM_PREF_STORES] into a typed JSON envelope, or null if all are empty. */
    fun serializeCustomPrefs(context: Context): String? {
        val root = JSONObject()
        for (storeName in CUSTOM_PREF_STORES) {
            val all = runCatching { context.getSharedPreferences(storeName, Context.MODE_PRIVATE).all }.getOrNull().orEmpty()
            if (all.isEmpty()) continue
            val storeObj = JSONObject()
            for ((k, v) in all) {
                val entry = JSONObject()
                when (v) {
                    is Boolean -> {
                        entry.put("t", "b")
                        entry.put("v", v)
                    }
                    is Int -> {
                        entry.put("t", "i")
                        entry.put("v", v)
                    }
                    is Long -> {
                        entry.put("t", "l")
                        entry.put("v", v)
                    }
                    is Float -> {
                        entry.put("t", "f")
                        entry.put("v", v.toDouble())
                    }
                    is String -> {
                        entry.put("t", "s")
                        entry.put("v", v)
                    }
                    is Set<*> -> {
                        entry.put("t", "ss")
                        val arr = JSONArray()
                        v.filterIsInstance<String>().forEach { arr.put(it) }
                        entry.put("v", arr)
                    }
                    else -> continue
                }
                storeObj.put(k, entry)
            }
            if (storeObj.length() > 0) root.put(storeName, storeObj)
        }
        return if (root.length() > 0) root.toString() else null
    }

    /** Restores a JSON envelope produced by [serializeCustomPrefs] into the allowlisted [CUSTOM_PREF_STORES]. */
    fun restoreCustomPrefs(
        context: Context,
        json: String,
    ) {
        val allowed = CUSTOM_PREF_STORES.toSet()
        val root = JSONObject(json)
        val names = root.keys()
        while (names.hasNext()) {
            val storeName = names.next()
            if (storeName !in allowed) continue
            val storeObj = root.optJSONObject(storeName) ?: continue
            val editor = context.getSharedPreferences(storeName, Context.MODE_PRIVATE).edit().clear()
            val keys = storeObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val entry = storeObj.optJSONObject(k) ?: continue
                when (entry.optString("t")) {
                    "b" -> editor.putBoolean(k, entry.optBoolean("v"))
                    "i" -> editor.putInt(k, entry.optInt("v"))
                    "l" -> editor.putLong(k, entry.optLong("v"))
                    "f" -> editor.putFloat(k, entry.optDouble("v").toFloat())
                    "s" -> editor.putString(k, entry.optString("v"))
                    "ss" -> {
                        val arr = entry.optJSONArray("v")
                        val set = LinkedHashSet<String>()
                        if (arr != null) {
                            for (idx in 0 until arr.length()) {
                                set.add(arr.optString(idx))
                            }
                        }
                        editor.putStringSet(k, set)
                    }
                }
            }
            editor.commit()
        }
    }

    suspend fun write(
        prefs: Preferences,
        out: OutputStream,
    ) = PreferencesFileSerializer.writeTo(prefs, out)

    internal fun strip(prefs: Preferences): Preferences {
        val kept: MutablePreferences = mutablePreferencesOf()
        for ((key, value) in prefs.asMap()) {
            if (isTransient(key.name)) continue
            @Suppress("UNCHECKED_CAST")
            kept[key as Preferences.Key<Any>] = value
        }
        return kept.toPreferences()
    }

    internal fun isTransient(name: String): Boolean = SettingsKeys.TRANSIENT_PREFIXES.any { name.startsWith(it) }
}
