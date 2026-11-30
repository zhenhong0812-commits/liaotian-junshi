package com.hoozhenhong.junshi.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.hoozhenhong.junshi.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object C {
    val Bg = Color(0xFFF6F5F2)
    val Card = Color(0xFFFFFFFF)
    val Line = Color(0xFFECEAE5)
    val Ink = Color(0xFF1C1B1F)
    val Quiet = Color(0xFF5F6267)
    val Teal = Color(0xFF0F766E)
    val TealSoft = Color(0xFFE6F4F1)
    val TealInk = Color(0xFF0B5A53)
    val Orange = Color(0xFFB45309)
    val OrangeSoft = Color(0xFFFBEEDC)
    val Indigo = Color(0xFF4338CA)
    val IndigoSoft = Color(0xFFE9E8FA)
    val Red = Color(0xFFB42318)
    val RedSoft = Color(0xFFFDECEA)
    val styleColors = listOf(Teal, Orange, Indigo)
    val styleSoft = listOf(TealSoft, OrangeSoft, IndigoSoft)
}

@Composable
fun JunshiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.Teal, onPrimary = Color.White, secondary = C.Orange,
            background = C.Bg, surface = C.Card, onSurface = C.Ink, onBackground = C.Ink,
            surfaceVariant = C.Bg, outline = Color(0xFFDAD8D2),
        ),
        content = content,
    )
}

@Composable
fun CardBox(modifier: Modifier = Modifier, bg: Color = C.Card, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .background(bg, RoundedCornerShape(16.dp))
            .border(1.dp, if (bg == C.Card) C.Line else bg, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String) {
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Quiet, modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp))
}

@Composable
fun Banner(text: String, warn: Boolean = false, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(if (warn) C.OrangeSoft else C.TealSoft, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 13.sp, color = if (warn) Color(0xFF7A3605) else C.TealInk, modifier = Modifier.weight(1f))
        if (action != null) TextButton(onClick = onAction) { Text(action, fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun StyleBadge(index: Int, size: Int = 26) {
    Box(
        Modifier.size(size.dp).background(C.styleColors[index % 3], RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) { Text("ABC"[index % 3].toString(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
}

/** 每次回到这个画面时刷新 */
@Composable
fun OnResume(block: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val current by rememberUpdatedState(block)
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) current() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
}

/** 从系统图片选择器拿到的图片，缩小成 JPEG（不存档） */
suspend fun loadJpeg(ctx: Context, uri: Uri, maxSide: Int = 1280): ByteArray? = withContext(Dispatchers.IO) {
    runCatching {
        val bmp = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
        val scale = minOf(1f, maxSide.toFloat() / maxOf(bmp.width, bmp.height))
        val s = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
        ByteArrayOutputStream().also { s.compress(Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
    }.getOrNull()
}

// ---------------- 举报（Google Play 对 AI 内容的要求） ----------------

object Reporter {
    val configured get() = BuildConfig.REPORT_URL.isNotBlank()

    suspend fun send(reason: String, content: String): Boolean = withContext(Dispatchers.IO) {
        if (!configured) return@withContext false
        runCatching {
            // 表单只有一栏时，把原因和内容合在一起送
            val fields = if (BuildConfig.REPORT_FIELD_REASON.isBlank())
                listOf(BuildConfig.REPORT_FIELD_TEXT to "[原因] $reason\n[内容] ${content.take(1500)}\n[版本] ${BuildConfig.VERSION_NAME}")
            else listOf(BuildConfig.REPORT_FIELD_REASON to reason, BuildConfig.REPORT_FIELD_TEXT to content.take(1500))
            val body = fields
                .joinToString("&") { (k, v) -> URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8") }
            val conn = URL(BuildConfig.REPORT_URL).openConnection() as HttpURLConnection
            conn.requestMethod = "POST"; conn.doOutput = true; conn.connectTimeout = 10_000; conn.readTimeout = 10_000
            conn.setRequestProperty("content-type", "application/x-www-form-urlencoded")
            conn.outputStream.use { it.write(body.toByteArray()) }
            val ok = conn.responseCode in 200..399
            conn.disconnect()
            ok
        }.getOrDefault(false)
    }
}

private val REASONS = listOf("冒犯或不尊重", "色情或不当内容", "骚扰或施压", "其他问题")

/** 只送出被举报的那一句 AI 内容和原因，不送聊天记录 */
@Composable
fun ReportDialog(content: String, onDone: (String) -> Unit) {
    var reason by remember { mutableStateOf(REASONS[0]) }
    var note by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!sending) onDone("") },
        title = { Text("举报这条 AI 内容") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("「$content」", fontSize = 13.sp, color = C.Quiet)
                REASONS.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = reason == r, onClick = { reason = r })
                        Text(r)
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("补充（可不填）") }, modifier = Modifier.fillMaxWidth())
                Text("只会送出这一句和你选的原因，不会送出聊天记录。", fontSize = 11.sp, color = C.Quiet)
            }
        },
        confirmButton = {
            TextButton(enabled = !sending, onClick = {
                sending = true
                scope.launchSafe {
                    val ok = Reporter.send("$reason ${note.trim()}".trim(), content)
                    onDone(if (ok) "已送出，谢谢你的反馈" else "暂时送不出去，请稍后再试")
                }
            }) { Text("送出") }
        },
        dismissButton = { TextButton(enabled = !sending, onClick = { onDone("") }) { Text("取消") } },
    )
}

fun CoroutineScope.launchSafe(block: suspend () -> Unit) {
    launch { block() }
}
