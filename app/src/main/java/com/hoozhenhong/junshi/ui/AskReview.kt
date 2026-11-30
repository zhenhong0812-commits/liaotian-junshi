package com.hoozhenhong.junshi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.hoozhenhong.junshi.data.Db
import com.hoozhenhong.junshi.data.Prefs
import com.hoozhenhong.junshi.notif.background
import com.hoozhenhong.junshi.work.Schedules
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK = listOf("她这句什么意思", "她对我有兴趣吗", "帮我想话题", "我可以约她吗", "见面聊什么")

@Composable
fun AskScreen() {
    val ctx = LocalContext.current
    val db = remember { Db.get(ctx) }
    val prefs = remember { Prefs(ctx) }
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf(db.askHistory()) }
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var reportText by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val count = db.recentMessages(40).size

    LaunchedEffect(items.size, loading) { if (items.isNotEmpty()) listState.animateScrollToItem(items.size + (if (loading) 1 else 0)) }

    fun send(q: String) {
        val question = q.trim()
        if (question.isEmpty() || loading) return
        input = ""; loading = true; errorMsg = null
        items = items + com.hoozhenhong.junshi.data.AskMsg(-1, "user", question, System.currentTimeMillis())
        scope.launch {
            try { background { Junshi.ask(ctx, question) } }
            catch (e: AiException) { errorMsg = e.friendly() }
            catch (e: Exception) { errorMsg = "出错了：${e.message}" }
            items = db.askHistory()
            loading = false
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("问军师", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (items.isNotEmpty()) TextButton(onClick = { db.clearAsk(); items = emptyList() }) { Text("清空", color = C.Quiet) }
            }
            Text("已读取你和 ${prefs.target?.name ?: "她"} 最近 $count 条对话", fontSize = 12.sp, color = C.TealInk)
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
            state = listState, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            if (items.isEmpty()) item {
                CardBox(bg = C.Bg) {
                    Text("可以问军师任何关于她的事，例如：", fontSize = 14.sp)
                    Text("「她最近回我很短，是不是没兴趣了？」", fontSize = 14.sp, color = C.Quiet)
                    Text("「我想约她周末出来，怎么开口？」", fontSize = 14.sp, color = C.Quiet)
                    Text("军师只会根据聊天记录里的证据回答，不会乱下结论。", fontSize = 12.sp, color = C.Quiet)
                }
            }
            items(items) { m ->
                if (m.role == "user") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Text(m.text, color = Color(0xFFF4F2EE), fontSize = 14.sp, lineHeight = 21.sp,
                            modifier = Modifier.widthIn(max = 290.dp).background(C.Ink, RoundedCornerShape(18.dp)).padding(horizontal = 13.dp, vertical = 9.dp))
                    }
                } else {
                    Column(Modifier.fillMaxWidth()) {
                        Text(m.text, fontSize = 14.sp, lineHeight = 22.sp,
                            modifier = Modifier.widthIn(max = 320.dp).background(Color.White, RoundedCornerShape(18.dp)).padding(horizontal = 13.dp, vertical = 10.dp))
                        TextButton(onClick = { reportText = m.text }) { Text("举报这条回答", fontSize = 11.sp, color = C.Quiet) }
                    }
                }
            }
            if (loading) item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = C.Teal)
                    Spacer(Modifier.width(8.dp)); Text("军师在想…", color = C.Quiet, fontSize = 13.sp)
                }
            }
            errorMsg?.let { e -> item { Banner(e, warn = true) } }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QUICK.forEach { q -> OutlinedButton(onClick = { send(q) }) { Text(q, fontSize = 12.sp, color = C.Ink) } }
        }
        Row(Modifier.fillMaxWidth().background(Color.White).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = input, onValueChange = { input = it }, placeholder = { Text("问军师任何事…") }, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = { send(input) }, modifier = Modifier.size(48.dp).background(C.Teal, RoundedCornerShape(24.dp))) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送", tint = Color.White)
            }
        }
    }
    reportText?.let { t -> ReportDialog(t) { msg -> reportText = null; if (msg.isNotBlank()) android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show() } }
}

@Composable
fun ReviewScreen() {
    val ctx = LocalContext.current
    val db = remember { Db.get(ctx) }
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf(db.latestReview()) }
    var loading by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val d = data
        val o = d?.let { runCatching { JSONObject(it.second) }.getOrNull() }
        val fmt = SimpleDateFormat("M月d日", Locale.CHINA)
        Text(if (d != null) "${fmt.format(Date(d.first))} 起的一周" else "每周日晚上自动生成", fontSize = 13.sp, color = C.Quiet, modifier = Modifier.padding(horizontal = 4.dp))
        Text("本周回顾", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))

        if (o == null) {
            CardBox { Text("还没有回顾。聊满一周后，每周日晚上会自动生成。", fontSize = 14.sp) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat(Modifier.weight(1f), o.optInt("helps"), "次求助军师")
                Stat(Modifier.weight(1f), o.optInt("edited"), "次自己改字")
                Stat(Modifier.weight(1f), o.optInt("herStarts"), "次她主动找你")
            }
            CardBox {
                Text("你选的风格", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                val arr = o.optJSONArray("styles")
                val total = (0 until (arr?.length() ?: 0)).sumOf { arr!!.getJSONObject(it).optInt("count") }.coerceAtLeast(1)
                for (i in 0 until (arr?.length() ?: 0)) {
                    val s = arr!!.getJSONObject(i)
                    val pct = s.optInt("count") * 100 / total
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.optString("name"), fontSize = 13.sp, modifier = Modifier.width(56.dp))
                        Row(Modifier.weight(1f).height(10.dp).background(Color(0xFFF0EEE9), RoundedCornerShape(5.dp))) {
                            if (pct > 0) Spacer(Modifier.weight(pct.toFloat()).height(10.dp).background(C.styleColors[i % 3], RoundedCornerShape(5.dp)))
                            if (pct < 100) Spacer(Modifier.weight((100 - pct).toFloat()))
                        }
                        Text("$pct%", fontSize = 13.sp, color = C.Quiet, modifier = Modifier.width(44.dp).padding(start = 8.dp))
                    }
                }
            }
            CardBox {
                Text("她的反应", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("她平均每条 ${o.optInt("herAvgLen")} 个字（上周 ${o.optInt("herAvgLenPrev")} 个字）", fontSize = 13.sp, color = C.Quiet)
                if (o.optString("reaction").isNotBlank()) Text(o.optString("reaction"), fontSize = 14.sp, lineHeight = 22.sp)
            }
            if (o.optString("best").isNotBlank()) CardBox {
                Text("本周最好的一句", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(o.optString("best"), fontSize = 14.sp, modifier = Modifier.background(Color(0xFFDCEFEA), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp))
                Text(o.optString("bestWhy"), fontSize = 12.sp, color = C.Quiet)
            }
            if (o.optString("practice").isNotBlank()) Column(
                Modifier.fillMaxWidth().background(C.Ink, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("下周练这个", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF9FD9CF))
                Text(o.optString("practice"), fontSize = 14.sp, lineHeight = 22.sp, color = Color(0xFFF4F2EE))
            }
        }
        Button(
            enabled = !loading,
            onClick = {
                loading = true
                scope.launch {
                    val start = Schedules.weekStart()
                    runCatching { background { Junshi.weeklyReview(ctx, start, start + 7 * 86_400_000L) } }
                    data = db.latestReview(); loading = false
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEFEDE8), contentColor = C.Ink),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (loading) "生成中…" else "用这周到目前为止的记录生成") }
    }
}

@Composable
private fun Stat(modifier: Modifier, n: Int, label: String) {
    CardBox(modifier) {
        Text("$n", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, fontSize = 12.sp, color = C.Quiet)
    }
}
