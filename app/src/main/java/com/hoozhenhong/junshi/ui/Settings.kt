@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.hoozhenhong.junshi.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hoozhenhong.junshi.BuildConfig
import com.hoozhenhong.junshi.ai.AiException
import com.hoozhenhong.junshi.ai.Junshi
import com.hoozhenhong.junshi.data.Db
import com.hoozhenhong.junshi.data.Prefs
import com.hoozhenhong.junshi.data.StyleDef
import com.hoozhenhong.junshi.data.Target
import com.hoozhenhong.junshi.notif.background
import kotlinx.coroutines.launch

@Composable
private fun SubHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun NavRow(label: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text("$value  ›", fontSize = 13.sp, color = C.Quiet)
    }
}

@Composable
fun SettingsScreen(go: (String) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val db = remember { Db.get(ctx) }
    var tick by remember { mutableIntStateOf(0) }
    OnResume { tick++ }
    @Suppress("UNUSED_VARIABLE") val refresh = tick

    var aboutHer by remember { mutableStateOf(prefs.aboutHer) }
    var provider by remember { mutableStateOf(prefs.provider) }
    var groqKey by remember { mutableStateOf(prefs.groqKey) }
    var claudeKey by remember { mutableStateOf(prefs.claudeKey) }
    var groqText by remember { mutableStateOf(prefs.groqTextModel) }
    var groqVision by remember { mutableStateOf(prefs.groqVisionModel) }
    var claudeModel by remember { mutableStateOf(prefs.claudeModel) }
    var lang by remember { mutableStateOf(prefs.replyLanguage) }
    var enabled by remember { mutableStateOf(prefs.enabled) }
    var confirmSend by remember { mutableStateOf(prefs.confirmBeforeSend) }
    var showPicker by remember { mutableStateOf(false) }
    var showWipe by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("设置", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(4.dp))
        CardBox {
            ToggleRow("军师开启", enabled) { enabled = it; prefs.enabled = it }
            ToggleRow("发送前再确认一次（防手滑）", confirmSend) { confirmSend = it; prefs.confirmBeforeSend = it }
        }

        SectionLabel("对象")
        CardBox {
            NavRow("她的 IG", prefs.target?.name ?: "未选择") { showPicker = true }
            OutlinedTextField(
                value = aboutHer, onValueChange = { aboutHer = it; prefs.aboutHer = it },
                label = { Text("关于她（兴趣、怎么认识的、聊过什么）") }, minLines = 2, modifier = Modifier.fillMaxWidth(),
            )
        }

        SectionLabel("回复")
        CardBox {
            NavRow("回复风格", prefs.styles.joinToString(" / ") { it.name }) { go("styles") }
            NavRow("他的口吻", "${db.samples().size} 句样本") { go("voice") }
            Text("回复语言", fontSize = 14.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("auto" to "跟着她", "zh" to "中文", "en" to "English", "ms" to "Bahasa Melayu").forEach { (k, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = lang == k, onClick = { lang = k; prefs.replyLanguage = k })
                        Text(label, fontSize = 13.sp)
                    }
                }
            }
        }

        SectionLabel("AI 供应商")
        CardBox {
            Row(Modifier.fillMaxWidth().background(Color(0xFFE9E7E2), RoundedCornerShape(12.dp)).padding(4.dp)) {
                listOf("groq" to "Groq · 免费", "claude" to "Claude · 更自然").forEach { (k, label) ->
                    val sel = provider == k
                    Text(
                        label, fontSize = 14.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (sel) C.Ink else C.Quiet,
                        modifier = Modifier.weight(1f).background(if (sel) Color.White else Color.Transparent, RoundedCornerShape(9.dp))
                            .clickable { provider = k; prefs.provider = k }.padding(vertical = 10.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            if (provider == "groq") {
                OutlinedTextField(groqKey, { groqKey = it; prefs.groqKey = it }, label = { Text("Groq API key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(groqText, { groqText = it; prefs.groqTextModel = it }, label = { Text("文字模型") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(groqVision, { groqVision = it; prefs.groqVisionModel = it }, label = { Text("看图模型") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Groq 换模型时，在 console.groq.com/docs/models 查新名字填进来。", fontSize = 12.sp, color = C.Quiet)
            } else {
                OutlinedTextField(claudeKey, { claudeKey = it; prefs.claudeKey = it }, label = { Text("Claude API key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(claudeModel, { claudeModel = it; prefs.claudeModel = it }, label = { Text("模型") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Claude 按用量付费，记得在 console.anthropic.com 设每月上限。", fontSize = 12.sp, color = C.Quiet)
            }
        }

        SectionLabel("隐私")
        CardBox {
            Text("聊天记录只存在这台手机，30 天自动删除，不做云端备份。", fontSize = 13.sp, color = C.Quiet)
            if (BuildConfig.PRIVACY_URL.isNotBlank()) NavRow("隐私政策", "查看") {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_URL)))
            }
            TextButton(onClick = { showWipe = true }) { Text("删除所有资料", color = C.Red, fontWeight = FontWeight.Bold) }
        }
        Text("聊天军师 ${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = C.Quiet, modifier = Modifier.padding(4.dp))
    }

    if (showPicker) AlertDialog(
        onDismissRequest = { showPicker = false; tick++ },
        title = { Text("选择对象") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { TargetPicker(prefs) } },
        confirmButton = { TextButton(onClick = { showPicker = false; tick++ }) { Text("完成") } },
    )
    if (showWipe) AlertDialog(
        onDismissRequest = { showWipe = false },
        title = { Text("删除所有资料？") },
        text = { Text("会删除聊天记录、口吻样本、回顾、API key 和所有设置，无法恢复。") },
        confirmButton = {
            TextButton(onClick = {
                db.wipeAll(); prefs.wipe(); Junshi.clearSuggestion(ctx); showWipe = false
                (ctx as? android.app.Activity)?.recreate()
            }) { Text("删除", color = C.Red, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = { showWipe = false }) { Text("取消") } },
    )
}

/** 列出最近 24 小时私信过他的人（只有名字），让他点选她 */
@Composable
fun TargetPicker(prefs: Prefs) {
    val ctx = LocalContext.current
    var senders by remember { mutableStateOf(prefs.recentSenders()) }
    var current by remember { mutableStateOf(prefs.target) }
    var pendingSwitch by remember { mutableStateOf<Target?>(null) }
    OnResume { senders = prefs.recentSenders(); current = prefs.target }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        current?.let { Banner("目前的对象：${it.name}") }
        if (senders.isEmpty()) {
            CardBox(bg = C.Bg) {
                Text("还没看到任何 IG 私信。", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("1. 先确认上一步的通知读取已开启\n2. 让她私信你一句\n3. 回来这里按「刷新」", fontSize = 13.sp, color = C.Quiet, lineHeight = 20.sp)
            }
        }
        senders.forEach { s ->
            val selected = current?.let { c ->
                if (c.shortcutId != null && s.shortcutId != null) c.shortcutId == s.shortcutId else c.name.equals(s.name, true)
            } == true
            Row(
                Modifier.fillMaxWidth().background(if (selected) C.TealSoft else Color.White, RoundedCornerShape(12.dp))
                    .clickable {
                        val t = Target(s.shortcutId, s.name)
                        if (current != null && !selected) pendingSwitch = t
                        else { prefs.target = t; current = t }
                    }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    if (s.account != null) Text("发到你的账号：${s.account}", fontSize = 11.sp, color = C.Quiet)
                }
                Text(if (selected) "✓ 已选" else "选她", color = C.Teal, fontSize = 13.sp)
            }
        }
        TextButton(onClick = { senders = prefs.recentSenders() }) { Text("刷新", color = C.Teal) }
        Text("名单只保存名字 24 小时，不保存任何内容。", fontSize = 11.sp, color = C.Quiet)
    }
    pendingSwitch?.let { t ->
        AlertDialog(
            onDismissRequest = { pendingSwitch = null },
            title = { Text("换成 ${t.name}？") },
            text = { Text("会删除跟原来对象有关的聊天记录、回顾和问军师记录。你的口吻样本会保留。") },
            confirmButton = {
                TextButton(onClick = {
                    Db.get(ctx).wipeConversation(); Junshi.clearSuggestion(ctx)
                    prefs.target = t; current = t; pendingSwitch = null
                }) { Text("确认") }
            },
            dismissButton = { TextButton(onClick = { pendingSwitch = null }) { Text("取消") } },
        )
    }
}

@Composable
fun StylesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val styles = remember { mutableStateListOf<StyleDef>().apply { addAll(prefs.styles) } }
    var showWhy by remember { mutableStateOf(prefs.showWhy) }
    var showTiming by remember { mutableStateOf(prefs.showTiming) }
    var editing by remember { mutableIntStateOf(0) }

    fun save() { prefs.styles = styles.toList() }

    Column(Modifier.fillMaxSize()) {
        SubHeader("回复风格", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("每次给你三条，一条一种风格。名字和描述随你改，AI 会照着写。", fontSize = 13.sp, color = C.Quiet)
            styles.forEachIndexed { i, s ->
                CardBox(Modifier.clickable { editing = i }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StyleBadge(i)
                        Spacer(Modifier.size(10.dp))
                        OutlinedTextField(s.name, { styles[i] = s.copy(name = it.take(8)); save() }, singleLine = true, label = { Text("名称") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(s.desc, { styles[i] = s.copy(desc = it.take(80)); save() }, label = { Text("描述") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            }
            SectionLabel("快速套用（套用到 ${"ABC"[editing]}，点上面的卡片可以换）")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (Prefs.STYLE_PRESETS + Prefs.DEFAULT_STYLES).forEach { p ->
                    OutlinedButton(onClick = { styles[editing] = p; save() }) { Text(p.name, color = C.Ink, fontSize = 13.sp) }
                }
            }
            SectionLabel("附加")
            CardBox {
                ToggleRow("每条附上「为什么」", showWhy) { showWhy = it; prefs.showWhy = it }
                ToggleRow("时机建议（先别回提醒）", showTiming) { showTiming = it; prefs.showTiming = it }
            }
            TextButton(onClick = { styles.clear(); styles.addAll(Prefs.DEFAULT_STYLES); save() }) { Text("恢复默认", color = C.Quiet) }
        }
    }
}

@Composable
fun VoiceScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val db = remember { Db.get(ctx) }
    var persona by remember { mutableStateOf(prefs.persona) }
    var samples by remember { mutableStateOf(db.samples()) }

    Column(Modifier.fillMaxSize()) {
        SubHeader("他的口吻", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                persona, { persona = it; prefs.persona = it }, minLines = 3, modifier = Modifier.fillMaxWidth(),
                label = { Text("他是什么样的人") },
                placeholder = { Text("例如：22 岁，读工程，喜欢打球，有点闷骚，讲话中英混，爱用 lol") },
            )
            VoiceInput(onChanged = { samples = db.samples() })
            SectionLabel("样本（${samples.size} / 50 句，他改过再发出的句子也会自动加进来）")
            samples.forEach { s ->
                Row(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(10.dp)).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(when (s.source) { "edit" -> "改过"; "screenshot" -> "截图"; else -> "" }, fontSize = 11.sp, color = C.Quiet)
                    IconButton(onClick = { db.deleteSample(s.id); samples = db.samples() }) {
                        Icon(Icons.Default.Delete, contentDescription = "删除", tint = C.Quiet)
                    }
                }
            }
        }
    }
}

/** 两种加样本的方法：直接贴文字，或从聊天截图提取（先让他检查再保存） */
@Composable
fun VoiceInput(onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    val db = remember { Db.get(ctx) }
    val scope = rememberCoroutineScope()
    var paste by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var extracted by remember { mutableStateOf<List<String>?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        working = true; errorMsg = null
        scope.launch {
            try {
                val images = uris.mapNotNull { loadJpeg(ctx, it) }
                extracted = background { Junshi.extractVoice(prefs, images) }
                if (extracted.isNullOrEmpty()) { errorMsg = "没找到他说的话，换几张截图试试"; extracted = null }
            } catch (e: AiException) { errorMsg = e.friendly() }
            catch (e: Exception) { errorMsg = "出错了：${e.message}" }
            working = false
        }
    }

    OutlinedTextField(
        paste, { paste = it }, minLines = 4, modifier = Modifier.fillMaxWidth(),
        label = { Text("贴上他平时打的字，一行一句") },
        placeholder = { Text("lol 真的假的\n刚下课 饿死\nok la 明天看看") },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            enabled = paste.isNotBlank(),
            onClick = { db.addSamples(paste.lines(), "paste"); paste = ""; onChanged() },
            colors = ButtonDefaults.buttonColors(containerColor = C.Teal),
        ) { Text("加入样本") }
        OutlinedButton(enabled = !working, onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Text(if (working) "读取中…" else "从聊天截图学习", color = C.Ink)
        }
    }
    if (working) Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = C.Teal)
        Spacer(Modifier.size(8.dp)); Text("正在读截图，只挑出右边气泡（他发的）…", fontSize = 12.sp, color = C.Quiet)
    }
    errorMsg?.let { Banner(it, warn = true) }
    Text("截图建议选跟好朋友聊天的（那才是他自然的样子），别选有银行资料或地址的。截图本身不会保存。", fontSize = 12.sp, color = C.Quiet)

    extracted?.let { lines ->
        val keep = remember(lines) { mutableStateListOf<Boolean>().apply { repeat(lines.size) { add(true) } } }
        AlertDialog(
            onDismissRequest = { extracted = null },
            title = { Text("找到 ${lines.size} 句，确认哪些是他说的") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    lines.forEachIndexed { i, l ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = keep[i], onCheckedChange = { keep[i] = it })
                            Text(l, fontSize = 14.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    db.addSamples(lines.filterIndexed { i, _ -> keep[i] }, "screenshot")
                    extracted = null; onChanged()
                }) { Text("保存勾选的") }
            },
            dismissButton = { TextButton(onClick = { extracted = null }) { Text("取消") } },
        )
    }
}
