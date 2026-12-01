package com.hoozhenhong.junshi.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class StyleDef(val name: String, val desc: String)

data class Target(val shortcutId: String?, val name: String)

data class RecentSender(val key: String, val shortcutId: String?, val name: String, val ts: Long, val account: String? = null)

/** 所有设置。key 类的东西放在 [SecureStore]，这里只放普通设置。 */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val secure = SecureStore(context)

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = sp.edit().putBoolean("onboarded", v).apply()

    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    // ---- AI 供应商 ----
    var provider: String // "groq" / "claude"
        get() = sp.getString("provider", "groq") ?: "groq"
        set(v) = sp.edit().putString("provider", v).apply()
    var groqTextModel: String
        get() = sp.getString("groq_text_model", DEFAULT_GROQ_TEXT) ?: DEFAULT_GROQ_TEXT
        set(v) = sp.edit().putString("groq_text_model", v.trim().ifEmpty { DEFAULT_GROQ_TEXT }).apply()
    var groqVisionModel: String
        get() = sp.getString("groq_vision_model", DEFAULT_GROQ_VISION) ?: DEFAULT_GROQ_VISION
        set(v) = sp.edit().putString("groq_vision_model", v.trim().ifEmpty { DEFAULT_GROQ_VISION }).apply()
    var claudeModel: String
        get() = sp.getString("claude_model", DEFAULT_CLAUDE) ?: DEFAULT_CLAUDE
        set(v) = sp.edit().putString("claude_model", v.trim().ifEmpty { DEFAULT_CLAUDE }).apply()
    var groqKey: String
        get() = secure.get("groq_key")
        set(v) = secure.put("groq_key", v.trim())
    var claudeKey: String
        get() = secure.get("claude_key")
        set(v) = secure.put("claude_key", v.trim())

    fun activeKey(): String = if (provider == "claude") claudeKey else groqKey

    // ---- 对象 ----
    var target: Target?
        get() {
            val name = sp.getString("target_name", null) ?: return null
            return Target(sp.getString("target_shortcut", null), name)
        }
        set(v) {
            sp.edit().apply {
                if (v == null) { remove("target_name"); remove("target_shortcut") }
                else { putString("target_name", v.name); putString("target_shortcut", v.shortcutId) }
            }.apply()
        }
    var aboutHer: String
        get() = sp.getString("about_her", "") ?: ""
        set(v) = sp.edit().putString("about_her", v).apply()

    /** 最近 24 小时私信过他的人，只存名字，用来让他点选对象 */
    fun recentSenders(): List<RecentSender> {
        val arr = JSONArray(sp.getString("recent_senders_v2", "[]"))
        val cutoff = System.currentTimeMillis() - 24 * 3600_000L
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .map { RecentSender(it.getString("key"), it.optString("sid").ifEmpty { null }, it.getString("name"), it.getLong("ts"), it.optString("acc").ifEmpty { null }) }
            .filter { it.ts > cutoff }
            .sortedByDescending { it.ts }
    }

    fun noteSender(shortcutId: String?, name: String, account: String? = null) {
        val key = shortcutId?.let { "s:$it" } ?: "n:${name.lowercase()}"
        // 同一个对话（或同名、同收件账号）只留一条
        val list = recentSenders().filter {
            it.key != key && !(it.name.equals(name, true) && it.account == account)
        }.toMutableList()
        list.add(0, RecentSender(key, shortcutId, name, System.currentTimeMillis(), account))
        val arr = JSONArray()
        list.take(20).forEach {
            arr.put(JSONObject().put("key", it.key).put("sid", it.shortcutId ?: "").put("name", it.name)
                .put("ts", it.ts).put("acc", it.account ?: ""))
        }
        sp.edit().putString("recent_senders_v2", arr.toString()).remove("recent_senders").apply()
    }

    // ---- 他 ----
    var persona: String
        get() = sp.getString("persona", "") ?: ""
        set(v) = sp.edit().putString("persona", v).apply()

    // ---- 风格 ----
    var styles: List<StyleDef>
        get() {
            val raw = sp.getString("styles", null) ?: return DEFAULT_STYLES
            val arr = JSONArray(raw)
            val list = (0 until arr.length()).map { arr.getJSONObject(it) }
                .map { StyleDef(it.getString("name"), it.getString("desc")) }
            return if (list.size == 3) list else DEFAULT_STYLES
        }
        set(v) {
            val arr = JSONArray()
            v.take(3).forEach { arr.put(JSONObject().put("name", it.name).put("desc", it.desc)) }
            sp.edit().putString("styles", arr.toString()).apply()
        }
    var showWhy: Boolean
        get() = sp.getBoolean("show_why", true)
        set(v) = sp.edit().putBoolean("show_why", v).apply()
    var showTiming: Boolean
        get() = sp.getBoolean("show_timing", true)
        set(v) = sp.edit().putBoolean("show_timing", v).apply()
    var confirmBeforeSend: Boolean
        get() = sp.getBoolean("confirm_send", true)
        set(v) = sp.edit().putBoolean("confirm_send", v).apply()

    /** "auto" 跟着她 / "zh" / "en" / "ms" */
    var replyLanguage: String
        get() = sp.getString("reply_lang", "auto") ?: "auto"
        set(v) = sp.edit().putString("reply_lang", v).apply()

    // ---- 状态 ----
    var igPreviewHidden: Boolean
        get() = sp.getBoolean("ig_preview_hidden", false)
        set(v) = sp.edit().putBoolean("ig_preview_hidden", v).apply()
    var quotaRemaining: Int
        get() = sp.getInt("quota_remaining", -1)
        set(v) = sp.edit().putInt("quota_remaining", v).apply()
    var quotaLimit: Int
        get() = sp.getInt("quota_limit", -1)
        set(v) = sp.edit().putInt("quota_limit", v).apply()

    /** 1.0.7：旧版把「收件账号」误当成发送人，升级后要重新选对象 */
    fun migrate(): Boolean {
        if (sp.getBoolean("migrated_v2", false)) return false
        sp.edit().remove("target_name").remove("target_shortcut").remove("recent_senders")
            .putBoolean("migrated_v2", true).apply()
        return true
    }

    fun wipe() {
        sp.edit().clear().apply()
        secure.clear()
    }

    companion object {
        const val DEFAULT_GROQ_TEXT = "openai/gpt-oss-120b"
        const val DEFAULT_GROQ_VISION = "qwen/qwen3.8-27b"
        const val DEFAULT_CLAUDE = "claude-sonnet-5-5"
        val DEFAULT_STYLES = listOf(
            StyleDef("稳", "自然接住她的话，安全不会出错，像平时的我"),
            StyleDef("有趣", "轻松幽默，可以小小调侃她，带一点撩但不油"),
            StyleDef("推进", "问她会想回答的问题，开新话题，时机对就约见面"),
        )
        val STYLE_PRESETS = listOf(
            StyleDef("关心", "注意到她的状态，简单关心一句，不肉麻"),
            StyleDef("调皮", "故意逗她、小小抬杠，让她想回嘴"),
            StyleDef("认真", "真诚回应她说的事，分享自己的想法"),
            StyleDef("简短冷静", "很短、不急，不显得太热情"),
            StyleDef("约出来", "顺着话题自然地约她出来，给她容易答应的选项"),
        )
    }
}

/** 用 Android Keystore 加密保存 API key，key 本身永远不离开手机的安全硬件 */
class SecureStore(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("secure", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    fun put(name: String, value: String) {
        if (value.isEmpty()) { sp.edit().remove(name).apply(); return }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(value.toByteArray(Charsets.UTF_8))
        val blob = c.iv + ct
        sp.edit().putString(name, Base64.encodeToString(blob, Base64.NO_WRAP)).apply()
    }

    fun get(name: String): String {
        val raw = sp.getString(name, null) ?: return ""
        return try {
            val blob = Base64.decode(raw, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, blob.copyOfRange(0, 12)))
            String(c.doFinal(blob.copyOfRange(12, blob.size)), Charsets.UTF_8)
        } catch (e: Exception) {
            ""
        }
    }

    fun clear() {
        sp.edit().clear().apply()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS) }
    }

    companion object { private const val ALIAS = "junshi_secret" }
}
