package com.hoozhenhong.junshi.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.hoozhenhong.junshi.data.Db
import com.hoozhenhong.junshi.data.Prefs
import org.json.JSONObject

@Composable
fun HomeScreen(go: (String) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val db = remember { Db.get(ctx) }
    var tick by remember { mutableIntStateOf(0) }
    OnResume { tick++ }

    @Suppress("UNUSED_VARIABLE") val refresh = tick // 读一下 tick，回到画面时会重新读取资料
    val listening = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    val target = prefs.target
    val lastHer = db.recentMessages(30).lastOrNull { it.who == "her" }
    val review = db.latestReview()?.let { runCatching { JSONObject(it.second) }.getOrNull() }
    val recentSent = db.recentChoices(3)
    val styles = prefs.styles

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text("聊天军师", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            val running = listening && prefs.enabled
            Row(
                Modifier.background(if (running) C.TealSoft else C.OrangeSoft, RoundedCornerShape(14.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).background(if (running) C.Teal else C.Orange, CircleShape))
                Spacer(Modifier.size(6.dp))
                Text(if (running) "运行中" else "没在运行", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (running) C.TealInk else Color(0xFF7A3605))
            }
        }

        if (!listening) Banner("通知读取被关掉了，军师收不到她的消息", warn = true, action = "去开启") {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        if (prefs.igPreviewHidden) Banner("IG 通知没有显示消息内容：IG → 设置 → 通知 → 打开消息预览", warn = true)
        if (target == null) Banner("还没选对象", warn = true, action = "去选") { go("settings") }
        if (prefs.activeKey().isBlank()) Banner("还没填 API key", warn = true, action = "去填") { go("settings") }

        CardBox {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).background(Color(0xFFD9D6D0), CircleShape), contentAlignment = Alignment.Center) {
                    Text(target?.name?.take(1)?.uppercase() ?: "?", fontWeight = FontWeight.Bold, color = Color.White)
                }
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(target?.name ?: "未选择对象", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(
                        lastHer?.let { "她：${it.text}" } ?: "还没收到她的消息",
                        fontSize = 14.sp, color = Color(0xFF44474C), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { go("edit_new") }, enabled = lastHer != null,
                    modifier = Modifier.weight(1f).height(44.dp), colors = ButtonDefaults.buttonColors(containerColor = C.Teal),
                ) { Text("帮我想") }
                Button(
                    onClick = { go("ask") }, modifier = Modifier.weight(1f).height(44.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEFEDE8), contentColor = C.Ink),
                ) { Text("问军师") }
            }
        }

        if (review != null) {
            Column(
                Modifier.fillMaxWidth().background(C.Ink, RoundedCornerShape(16.dp)).clickable { go("review") }.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("本周回顾已生成", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9FD9CF))
                Text(review.optString("practice").ifBlank { "点进去看看这周聊得怎么样" }, fontSize = 14.sp, color = Color(0xFFF4F2EE), lineHeight = 21.sp)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CardBox(Modifier.weight(1f)) {
                Text("今日免费额度", fontSize = 12.sp, color = C.Quiet)
                if (prefs.provider == "groq" && prefs.quotaLimit > 0) {
                    Text("${prefs.quotaRemaining} / ${prefs.quotaLimit} 次", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    LinearProgressIndicator(
                        progress = { (prefs.quotaRemaining.toFloat() / prefs.quotaLimit).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(), color = C.Teal, trackColor = Color(0xFFF0EEE9),
                    )
                } else Text(if (prefs.provider == "claude") "Claude 按量计费" else "用过一次后显示", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            CardBox(Modifier.weight(1f)) {
                Text("发送前确认", fontSize = 12.sp, color = C.Quiet)
                Text(if (prefs.confirmBeforeSend) "开启" else "关闭", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("防手滑", fontSize = 12.sp, color = C.Quiet)
            }
        }

        if (recentSent.isNotEmpty()) CardBox {
            Text("最近发出", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.Quiet)
            recentSent.forEach { c ->
                Row {
                    Text(c.final, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (c.edited) "${"ABC"[c.styleIndex.coerceIn(0, 2)]} · 改过" else "ABC"[c.styleIndex.coerceIn(0, 2)].toString(),
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = C.styleColors[c.styleIndex.coerceIn(0, 2)],
                    )
                }
            }
        }
        Text("风格：" + styles.joinToString(" / ") { it.name }, fontSize = 12.sp, color = C.Quiet, modifier = Modifier.padding(horizontal = 4.dp))
    }
}
