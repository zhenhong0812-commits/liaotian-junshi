package com.hoozhenhong.junshi.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hoozhenhong.junshi.ai.AiException
import com.hoozhenhong.junshi.ai.Junshi
import com.hoozhenhong.junshi.ai.Suggestion
import com.hoozhenhong.junshi.data.Db
import com.hoozhenhong.junshi.data.Prefs
import com.hoozhenhong.junshi.notif.IgListener
import com.hoozhenhong.junshi.notif.Notifier
import com.hoozhenhong.junshi.notif.Sender
import com.hoozhenhong.junshi.notif.background
import kotlinx.coroutines.launch

@Composable
fun EditScreen(autoGenerate: Boolean, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val db = remember { Db.get(ctx) }
    val scope = rememberCoroutineScope()

    var history by remember { mutableStateOf(db.recentMessages(8)) }
    var suggestion by remember { mutableStateOf(Junshi.lastSuggestion(ctx)) }
    val texts = remember { mutableStateListOf<String>().apply { suggestion?.options?.forEach { add(it.text) } } }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var hint by remember { mutableStateOf("") }
    var confirmIndex by remember { mutableStateOf(-1) }
    var reportText by remember { mutableStateOf<String?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }

    fun applySuggestion(s: Suggestion) {
        suggestion = s
        texts.clear(); s.options.forEach { texts.add(it.text) }
        history = db.recentMessages(8)
    }

    fun generate() {
        if (loading) return
        loading = true; errorMsg = null
        scope.launch {
            try { applySuggestion(background { Junshi.suggest(ctx, hint) }) }
            catch (e: AiException) { errorMsg = e.friendly() }
            catch (e: Exception) { errorMsg = "出错了：${e.message}" }
            loading = false
        }
    }

    // 自动生成：从首页按「帮我想」进来，或者现有建议比她最新的消息还旧
    LaunchedEffect(Unit) {
        Notifier.cancelChat(ctx)
        val lastHerTs = history.lastOrNull { it.who == "her" }?.ts ?: 0L
        val stale = suggestion == null || suggestion!!.createdAt < lastHerTs
        if (autoGenerate || stale) generate()
    }

    val pickHerImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            loading = true
            val desc = runCatching {
                val bytes = loadJpeg(ctx, uri) ?: error("读不到图片")
                background { Junshi.describeImage(prefs, bytes) }
            }.getOrNull()
            val target = db.recentMessages(10).lastOrNull { it.who == "her" && it.kind == "image" }
            if (desc != null && target != null) db.updateMessageText(target.id, "[她传了图片：$desc]")
            loading = false
            if (desc != null) generate() else errorMsg = "看不了这张图"
        }
    }

    val styles = prefs.styles
    val lastHerImageUnseen = history.lastOrNull { it.who == "her" }?.let { it.kind == "image" && it.text == Junshi.IMAGE_UNSEEN } == true

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
            Column {
                Text(prefs.target?.name ?: "她", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Instagram 私信", fontSize = 12.sp, color = C.Quiet)
            }
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 最近的对话
            history.forEach { m ->
                val mine = m.who == "me"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Text(
                        m.text, fontSize = 14.sp, lineHeight = 20.sp,
                        modifier = Modifier.widthIn(max = 280.dp)
                            .background(if (mine) Color(0xFFDCEFEA) else Color.White, RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
            if (lastHerImageUnseen) Banner("她传了图片，军师看不到。选同一张图给军师看？", action = "选图") {
                pickHerImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }

            if (loading) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = C.Teal)
                Spacer(Modifier.size(10.dp)); Text("军师正在想…", color = C.Quiet)
            }
            errorMsg?.let { Banner(it, warn = true, action = "重试") { generate() } }

            val s = suggestion
            if (s != null && !loading) {
                if (prefs.showTiming) {
                    Column(
                        Modifier.fillMaxWidth().background(if (s.now) C.TealSoft else C.OrangeSoft, RoundedCornerShape(14.dp)).padding(12.dp),
                    ) {
                        Text(
                            if (s.now) "时机：现在回刚好" else "建议：先别回，等 ${s.waitMinutes} 分钟左右",
                            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (s.now) C.TealInk else Color(0xFF7A3605),
                        )
                        if (s.timingReason.isNotBlank()) Text(s.timingReason, fontSize = 12.sp, color = if (s.now) C.TealInk else Color(0xFF7A3605))
                    }
                }
                s.options.forEachIndexed { i, o ->
                    if (i >= texts.size) return@forEachIndexed
                    CardBox {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${"ABC"[i]} · ${styles.getOrNull(i)?.name ?: o.style}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.styleColors[i], modifier = Modifier.weight(1f))
                            if (prefs.showWhy) Text(o.why, fontSize = 12.sp, color = C.Quiet)
                        }
                        OutlinedTextField(value = texts[i], onValueChange = { texts[i] = it }, modifier = Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { reportText = o.text }) { Text("举报", fontSize = 12.sp, color = C.Quiet) }
                            Spacer(Modifier.weight(1f))
                            Button(
                                onClick = { if (prefs.confirmBeforeSend) confirmIndex = i else doSend(ctx, i, o.style, o.text, texts[i]) { onBack() } },
                                colors = ButtonDefaults.buttonColors(containerColor = C.styleColors[i]),
                            ) { Text("发送") }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().background(Color.White).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = hint, onValueChange = { hint = it }, singleLine = true,
                placeholder = { Text("告诉军师方向，如：想约她周末喝咖啡", fontSize = 13.sp) },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(8.dp))
            IconButton(onClick = { generate() }, modifier = Modifier.size(48.dp).background(C.Ink, RoundedCornerShape(24.dp))) {
                Icon(Icons.Default.Refresh, contentDescription = "重新生成", tint = Color.White)
            }
        }
    }

    if (confirmIndex >= 0) {
        val i = confirmIndex
        AlertDialog(
            onDismissRequest = { confirmIndex = -1 },
            title = { Text("确认发送给 ${prefs.target?.name ?: "她"}？") },
            text = { Text(texts.getOrElse(i) { "" }, fontSize = 16.sp) },
            confirmButton = {
                TextButton(onClick = click@{
                    confirmIndex = -1
                    val o = suggestion?.options?.getOrNull(i) ?: return@click
                    doSend(ctx, i, o.style, o.text, texts[i]) { onBack() }
                }) { Text("确认发送", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmIndex = -1 }) { Text("取消") } },
        )
    }
    reportText?.let { t -> ReportDialog(t) { msg -> reportText = null; if (msg.isNotBlank()) toast = msg } }
    toast?.let { t -> LaunchedEffect(t) { android.widget.Toast.makeText(ctx, t, android.widget.Toast.LENGTH_SHORT).show(); toast = null } }
}

private fun doSend(ctx: android.content.Context, i: Int, style: String, original: String, final: String, done: () -> Unit) {
    val sent = Sender.send(ctx, i, style, original, final)
    if (!sent) {
        // 回复按钮失效了：句子已复制，帮他打开 IG 去粘贴
        ctx.packageManager.getLaunchIntentForPackage(IgListener.IG)?.let {
            ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    done()
}
