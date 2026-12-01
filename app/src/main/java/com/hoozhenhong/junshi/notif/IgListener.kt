package com.hoozhenhong.junshi.notif

import android.app.Notification
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.hoozhenhong.junshi.JunshiApp
import com.hoozhenhong.junshi.ai.ImageCache
import com.hoozhenhong.junshi.ai.Junshi
import com.hoozhenhong.junshi.data.Db
import com.hoozhenhong.junshi.data.Prefs
import java.io.ByteArrayOutputStream

/**
 * 只读 IG 私信通知，而且只读他选定的那个人。
 * 其他 App、其他人、群组、点赞评论的通知：第一时间丢掉，不看、不存、不传。
 */
class IgListener : NotificationListenerService() {

    companion object {
        const val IG = "com.instagram.android"

        /** 她那条 IG 通知上的「回复」按钮，用来替他把选好的句子发出去 */
        @Volatile var replyAction: Notification.Action? = null

        /** IG 设成不显示内容时，通知只会写这类字 */
        private val HIDDEN_PATTERNS = listOf(
            "sent you a message", "sent a message", "傳送了訊息", "发送了消息", "发来一条消息", "menghantar mesej",
        )

        /** 「alvin_99: 你在干嘛」这种格式的开头名字 */
        private val TEXT_SENDER = Regex("^([A-Za-z0-9._]{1,30})[:：]\\s")

        fun matches(target: com.hoozhenhong.junshi.data.Target, shortcutId: String?, name: String): Boolean {
            if (target.shortcutId != null && shortcutId != null) return target.shortcutId == shortcutId
            return target.name.trim().equals(name.trim(), ignoreCase = true)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != IG) return // 第一行：不是 IG 立刻丢掉
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        // 只有私信才有可以打字的「回复」按钮；点赞、评论、动态会在这里被过滤掉
        val reply = n.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true } ?: return

        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        if (style?.isGroupConversation == true) return

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val name = senderName(style, extras, title) ?: return
        // 用户登录了多个 IG 账号时，通知标题常常是「收到消息的账号」而不是发送人
        val account = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: title?.takeIf { !it.equals(name, ignoreCase = true) }
        val shortcutId = n.shortcutId

        val prefs = Prefs(this)
        prefs.noteSender(shortcutId, name, account) // 只记名字，给「选对象」用

        val target = prefs.target ?: return
        if (!prefs.enabled || !matches(target, shortcutId, name)) return

        replyAction = reply
        val db = Db.get(this)
        var newFromHer = 0
        var lastHerText = ""

        if (style != null && style.messages.isNotEmpty()) {
            val myName = style.user.name?.toString()
            for (m in style.messages) {
                val isMe = m.person == null || (myName != null && m.person?.name?.toString() == myName)
                val who = if (isMe) "me" else "her"
                val ts = if (m.timestamp > 0) m.timestamp else sbn.postTime
                val mime = m.dataMimeType
                val uri = m.dataUri
                val raw = m.text?.toString()?.trim().orEmpty()
                val isImage = mime?.startsWith("image/") == true && uri != null
                val text = when {
                    isImage && !isMe -> Junshi.IMAGE_PLACEHOLDER
                    raw.isEmpty() -> continue
                    else -> raw
                }
                if (!isMe && HIDDEN_PATTERNS.any { raw.contains(it, ignoreCase = true) }) {
                    prefs.igPreviewHidden = true
                    continue
                }
                if (db.addMessage(who, text, ts, if (isImage) "image" else "text") && !isMe) {
                    newFromHer++
                    lastHerText = if (isImage) "[图片]" else text
                    if (isImage) cacheImage(db, ts, uri!!)
                }
            }
            val last = style.messages.last()
            val lastIsMe = last.person == null || (myName != null && last.person?.name?.toString() == myName)
            if (lastIsMe) newFromHer = 0
        } else {
            val text = stripSender(extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty(), name)
            if (text.isEmpty()) return
            if (HIDDEN_PATTERNS.any { text.contains(it, ignoreCase = true) }) { prefs.igPreviewHidden = true; return }
            val picture = pictureFrom(n)
            val kind = if (picture != null) "image" else "text"
            val stored = if (picture != null) Junshi.IMAGE_PLACEHOLDER else text
            if (db.recentMessages(1).lastOrNull()?.text != stored && db.addMessage("her", stored, sbn.postTime, kind)) {
                newFromHer = 1
                lastHerText = if (picture != null) "[图片]" else text
                if (picture != null) {
                    val id = db.recentMessages(1).lastOrNull()?.id
                    if (id != null) ImageCache.put(id, jpeg(picture))
                }
            }
        }

        if (newFromHer > 0) {
            prefs.igPreviewHidden = false
            Notifier.showAsk(this, target.name, newFromHer, lastHerText)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int) {
        if (sbn.packageName != IG) return
        // 他自己打开了 IG 的对话（IG 清掉了通知）→ 回复按钮已经失效
        if (reason == REASON_APP_CANCEL || reason == REASON_CLICK || reason == REASON_CANCEL) {
            val target = Prefs(this).target ?: return
            val name = sbn.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            if (matches(target, sbn.notification?.shortcutId, name)) replyAction = null
        }
    }

    /**
     * 找出真正的发送人：
     * 1. 对话里最后一条「不是他自己」的消息的发送人
     * 2. 对话标题
     * 3. 内文开头的「名字: 消息」
     * 4. 通知标题（多账号时可能是收件账号，所以放最后）
     */
    private fun senderName(style: NotificationCompat.MessagingStyle?, extras: android.os.Bundle, title: String?): String? {
        if (style != null) {
            val myName = style.user.name?.toString()
            style.messages.lastOrNull { m ->
                val n = m.person?.name?.toString()
                !n.isNullOrBlank() && n != myName
            }?.person?.name?.toString()?.trim()?.let { return it }
            style.conversationTitle?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        TEXT_SENDER.find(text)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return title
    }

    private fun stripSender(text: String, name: String): String {
        val m = TEXT_SENDER.find(text) ?: return text
        return if (m.groupValues[1].trim().equals(name, ignoreCase = true)) text.substring(m.range.last + 1).trim() else text
    }

    override fun onListenerDisconnected() {
        requestRebind(ComponentName(this, IgListener::class.java))
    }

    // ---------- 图片：只放内存 ----------

    private fun cacheImage(db: Db, ts: Long, uri: Uri) {
        val id = db.recentMessages(5).lastOrNull { it.ts == ts && it.kind == "image" }?.id ?: return
        JunshiApp.io {
            runCatching {
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()?.let { ImageCache.put(id, jpeg(it)) }
        }
    }

    private fun pictureFrom(n: Notification): Bitmap? = runCatching {
        @Suppress("DEPRECATION")
        n.extras.getParcelable<Bitmap>(Notification.EXTRA_PICTURE)
    }.getOrNull()

    private fun jpeg(b: Bitmap): ByteArray {
        val maxSide = 1024
        val scale = minOf(1f, maxSide.toFloat() / maxOf(b.width, b.height))
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(b, (b.width * scale).toInt(), (b.height * scale).toInt(), true) else b
        return ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
    }
}
