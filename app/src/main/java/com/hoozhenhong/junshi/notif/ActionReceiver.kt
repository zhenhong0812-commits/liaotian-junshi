package com.hoozhenhong.junshi.notif

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.hoozhenhong.junshi.JunshiApp
import com.hoozhenhong.junshi.ai.AiError
import com.hoozhenhong.junshi.ai.AiException
import com.hoozhenhong.junshi.ai.Junshi
import com.hoozhenhong.junshi.data.Db
import com.hoozhenhong.junshi.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 通知上每个按钮按下去之后的处理 */
class ActionReceiver : BroadcastReceiver() {

    companion object {
        const val HELP = "com.hoozhenhong.junshi.HELP"
        const val SELF = "com.hoozhenhong.junshi.SELF"
        const val PICK = "com.hoozhenhong.junshi.PICK"
        const val CONFIRM = "com.hoozhenhong.junshi.CONFIRM"
        const val BACK = "com.hoozhenhong.junshi.BACK"
        const val EXTRA_INDEX = "index"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        val prefs = Prefs(ctx)
        val name = prefs.target?.name ?: "她"
        when (intent.action) {
            HELP -> generate(ctx, name)
            SELF -> Notifier.cancelChat(ctx)
            PICK -> {
                val i = intent.getIntExtra(EXTRA_INDEX, 0)
                val s = Junshi.lastSuggestion(ctx) ?: return Notifier.cancelChat(ctx)
                val opt = s.options.getOrNull(i) ?: return
                if (prefs.confirmBeforeSend) Notifier.showConfirm(ctx, name, i, opt.text)
                else Sender.send(ctx, i, opt.style, opt.text, opt.text)
            }
            CONFIRM -> {
                val i = intent.getIntExtra(EXTRA_INDEX, 0)
                val opt = Junshi.lastSuggestion(ctx)?.options?.getOrNull(i) ?: return Notifier.cancelChat(ctx)
                Sender.send(ctx, i, opt.style, opt.text, opt.text)
            }
            BACK -> {
                val s = Junshi.lastSuggestion(ctx) ?: return
                Notifier.showOptions(ctx, name, lastHer(ctx), s)
            }
        }
    }

    private fun lastHer(ctx: Context) = Db.get(ctx).recentMessages(10).lastOrNull { it.who == "her" }?.text ?: ""

    private fun generate(ctx: Context, name: String) {
        Notifier.showThinking(ctx, name)
        JunshiApp.io {
            try {
                val s = Junshi.suggest(ctx)
                Notifier.showOptions(ctx, name, lastHer(ctx), s)
            } catch (e: AiException) {
                Notifier.showError(ctx, e.friendly(),
                    canRetry = e.kind != AiError.NO_KEY && e.kind != AiError.AUTH && e.kind != AiError.QUOTA,
                    openSettings = e.kind == AiError.NO_KEY || e.kind == AiError.AUTH)
            } catch (e: Exception) {
                Notifier.showError(ctx, "出错了：${e.message ?: e.javaClass.simpleName}", canRetry = true)
            }
        }
    }
}

object Sender {
    /**
     * 用她那条 IG 通知自带的「回复」功能发出去。
     * 失败（通知被划掉、App 被系统重启过）→ 复制到剪贴板，返回 false，由调用方决定要不要打开 IG。
     */
    fun send(ctx: Context, styleIndex: Int, styleName: String, original: String, final: String): Boolean {
        val text = final.trim()
        if (text.isEmpty()) return false
        val action = IgListener.replyAction
        val sent = action?.let { a ->
            runCatching {
                val inputs = a.remoteInputs ?: return@runCatching false
                val results = Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } }
                val fill = Intent()
                RemoteInput.addResultsToIntent(inputs, fill, results)
                a.actionIntent.send(ctx, 0, fill)
                true
            }.getOrDefault(false)
        } ?: false

        val db = Db.get(ctx)
        db.addMessage("me", text, System.currentTimeMillis())
        db.addChoice(styleIndex, styleName, original, text)
        if (original.trim() != text) db.addSamples(listOf(text), "edit") // 他改过的句子 = 他真正会说的话

        if (sent) {
            Notifier.cancelChat(ctx)
            Junshi.clearSuggestion(ctx)
            toast(ctx, "已发送 ✓")
        } else {
            ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("reply", text))
            Notifier.showInfo(ctx, "已复制，去 IG 粘贴发送", text)
            toast(ctx, "已复制，去 IG 粘贴发送")
        }
        return sent
    }

    private fun toast(ctx: Context, msg: String) {
        JunshiApp.main { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }
    }
}

/** 给界面用：把 suspend 调用放到后台 */
suspend fun <T> background(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }
