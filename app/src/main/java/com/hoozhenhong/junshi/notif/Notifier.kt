package com.hoozhenhong.junshi.notif

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import com.hoozhenhong.junshi.R
import com.hoozhenhong.junshi.ai.Suggestion
import com.hoozhenhong.junshi.data.Prefs
import com.hoozhenhong.junshi.ui.MainActivity

object Notifier {
    private const val CH_CHAT = "chat"
    private const val CH_REVIEW = "review"
    const val ID_CHAT = 1001
    private const val ID_REVIEW = 2001
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    private const val GREEN = 0xFF0F766E.toInt()

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_CHAT, "她的消息与回复建议", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "她发消息时问你要不要帮忙，以及 A/B/C 三个回复"
        })
        nm.createNotificationChannel(NotificationChannel(CH_REVIEW, "每周回顾", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun canPost(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun post(ctx: Context, id: Int, n: Notification) {
        if (!canPost(ctx)) return
        ctx.getSystemService(NotificationManager::class.java).notify(id, n)
    }

    fun cancelChat(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).cancel(ID_CHAT)

    private fun action(ctx: Context, act: String, req: Int, extra: (Intent) -> Unit = {}): PendingIntent =
        PendingIntent.getBroadcast(ctx, req, Intent(ctx, ActionReceiver::class.java).setAction(act).also(extra), FLAGS)

    private fun openApp(ctx: Context, route: String): PendingIntent =
        PendingIntent.getActivity(ctx, route.hashCode(),
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, route)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), FLAGS)

    private fun base(ctx: Context) = Notification.Builder(ctx, CH_CHAT)
        .setSmallIcon(R.drawable.ic_stat_junshi)
        .setColor(GREEN)
        .setCategory(Notification.CATEGORY_MESSAGE)
        .setOnlyAlertOnce(false)

    private fun btn(title: String, pi: PendingIntent) = Notification.Action.Builder(null as Icon?, title, pi).build()

    /** ① 她发消息了：要不要帮忙？ */
    fun showAsk(ctx: Context, name: String, count: Int, lastText: String) {
        val n = base(ctx)
            .setContentTitle("$name 发来 $count 条消息")
            .setContentText("需要帮你想怎么回吗？")
            .setStyle(Notification.BigTextStyle().bigText("她：$lastText\n\n需要帮你想怎么回吗？"))
            .setContentIntent(openApp(ctx, "home"))
            .addAction(btn("帮我想", action(ctx, ActionReceiver.HELP, 1)))
            .addAction(btn("我自己回", action(ctx, ActionReceiver.SELF, 2)))
            .setAutoCancel(true)
            .build()
        post(ctx, ID_CHAT, n)
    }

    fun showThinking(ctx: Context, name: String) {
        val n = base(ctx)
            .setContentTitle("军师正在想…")
            .setContentText("帮你想怎么回 $name")
            .setProgress(0, 0, true)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()
        post(ctx, ID_CHAT, n)
    }

    /** ② 三选一 */
    fun showOptions(ctx: Context, name: String, lastText: String, s: Suggestion) {
        val prefs = Prefs(ctx)
        val body = buildString {
            if (prefs.showTiming) {
                append(if (s.now) "时机：" else "建议先等 ${s.waitMinutes} 分钟：")
                append(s.timingReason.ifBlank { if (s.now) "现在回刚好" else "别太急" })
                append("\n\n")
            }
            s.options.forEachIndexed { i, o ->
                append("${"ABC"[i]}「${o.style}」${o.text}")
                if (prefs.showWhy && o.why.isNotBlank()) append("\n     ↳ ${o.why}")
                if (i < s.options.size - 1) append("\n\n")
            }
        }
        val b = base(ctx)
            .setContentTitle("$name：$lastText")
            .setContentText("展开看三个回复 · 点文字可以改")
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(openApp(ctx, "edit"))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
        s.options.take(3).forEachIndexed { i, _ ->
            b.addAction(btn("发 ${"ABC"[i]}", action(ctx, ActionReceiver.PICK, 10 + i) { it.putExtra(ActionReceiver.EXTRA_INDEX, i) }))
        }
        post(ctx, ID_CHAT, b.build())
    }

    /** ③ 防手滑：10 秒内不按就自动取消 */
    fun showConfirm(ctx: Context, name: String, index: Int, text: String) {
        val n = base(ctx)
            .setContentTitle("确认发送给 $name？")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText("$text\n\n10 秒内没按，自动取消，不会发出去"))
            .setContentIntent(openApp(ctx, "edit"))
            .addAction(btn("确认发送", action(ctx, ActionReceiver.CONFIRM, 20) { it.putExtra(ActionReceiver.EXTRA_INDEX, index) }))
            .addAction(btn("换一句", action(ctx, ActionReceiver.BACK, 21)))
            .setTimeoutAfter(10_000)
            .setOnlyAlertOnce(true)
            .build()
        post(ctx, ID_CHAT, n)
    }

    fun showError(ctx: Context, message: String, canRetry: Boolean, openSettings: Boolean = false) {
        val b = base(ctx)
            .setContentTitle("军师出了点问题")
            .setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText("$message\n\n你也可以直接打开 IG 自己回。"))
            .setContentIntent(openApp(ctx, if (openSettings) "settings" else "home"))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
        if (canRetry) b.addAction(btn("重试", action(ctx, ActionReceiver.HELP, 30)))
        post(ctx, ID_CHAT, b.build())
    }

    fun showInfo(ctx: Context, title: String, text: String) {
        val n = base(ctx).setContentTitle(title).setContentText(text).setAutoCancel(true)
            .setTimeoutAfter(6_000).setOnlyAlertOnce(true).build()
        post(ctx, ID_CHAT, n)
    }

    fun showReviewReady(ctx: Context) {
        val n = Notification.Builder(ctx, CH_REVIEW)
            .setSmallIcon(R.drawable.ic_stat_junshi)
            .setColor(GREEN)
            .setContentTitle("本周回顾已生成")
            .setContentText("看看这周聊得怎么样，下周练什么")
            .setContentIntent(openApp(ctx, "review"))
            .setAutoCancel(true)
            .build()
        post(ctx, ID_REVIEW, n)
    }
}
