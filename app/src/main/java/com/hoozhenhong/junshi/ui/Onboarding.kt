package com.hoozhenhong.junshi.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.hoozhenhong.junshi.BuildConfig
import com.hoozhenhong.junshi.data.Db
import com.hoozhenhong.junshi.data.Prefs

/** 首次设置：欢迎 → 通知权限（含明确告知）→ 选对象 → Groq key → 口吻样本 */
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val total = 5
    Column(Modifier.fillMaxSize().background(Color.White).padding(horizontal = 22.dp, vertical = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                repeat(total) { i ->
                    Spacer(Modifier.width(22.dp).height(6.dp).background(if (i <= step) C.Teal else Color(0xFFE3E1DC), RoundedCornerShape(3.dp)))
                }
            }
            Text("第 ${step + 1} 步 / 共 $total 步", fontSize = 12.sp, color = C.Quiet)
        }
        Spacer(Modifier.height(20.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when (step) {
                0 -> StepWelcome()
                1 -> StepPermission()
                2 -> StepTarget()
                3 -> StepKey()
                else -> StepVoice()
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { if (step < total - 1) step++ else onFinish() },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = C.Teal),
        ) { Text(if (step == 1) "我同意，下一步" else if (step < total - 1) "下一步" else "开始使用", fontSize = 15.sp) }
        if (step > 0) TextButton(onClick = { step-- }, modifier = Modifier.fillMaxWidth()) { Text("上一步", color = C.Quiet) }
    }
}

@Composable
private fun Title(t: String, sub: String) {
    Text(t, fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp)
    Text(sub, fontSize = 14.sp, color = Color(0xFF44474C), lineHeight = 22.sp)
}

@Composable
private fun StepWelcome() {
    Title("聊天军师", "她在 IG 私信你的时候，军师帮你想 3 种回法。选哪句、发不发，都由你决定。")
    CardBox(bg = C.Bg) {
        Text("• 按「帮我想」才会生成，不按就不动", fontSize = 14.sp)
        Text("• 每句附上「为什么」，用久了你自己就会聊", fontSize = 14.sp)
        Text("• 可以问军师：她这句什么意思、要不要约", fontSize = 14.sp)
        Text("• 只支持 Instagram 私信", fontSize = 14.sp)
    }
}

@Composable
private fun StepPermission() {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)) }
    OnResume { enabled = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    Title("军师需要读取通知", "这样她发私信时，军师才知道她说了什么，也才能帮你一键回复。")
    CardBox(bg = C.Bg) {
        Text("会做的", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text("✓ 只读你选定的那个人的 IG 私信通知", fontSize = 14.sp)
        Text("✓ 聊天记录只存在这台手机，30 天自动删除", fontSize = 14.sp)
        Text("✓ 你按「帮我想」或「问军师」时，才把最近的对话发给 AI 供应商（Groq 或 Anthropic）生成回复", fontSize = 14.sp)
    }
    CardBox(bg = C.Bg) {
        Text("绝对不会", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text("✗ 读银行、短信验证码或其他 App 的通知", fontSize = 14.sp)
        Text("✗ 碰你的相册、通讯录、位置", fontSize = 14.sp)
        Text("✗ 没经过你按确认就自动发消息", fontSize = 14.sp)
    }
    if (BuildConfig.PRIVACY_URL.isNotBlank()) {
        TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_URL))) }) {
            Text("查看完整隐私政策", color = C.Teal)
        }
    }
    if (enabled) Banner("✓ 通知读取已开启")
    else Button(
        onClick = {
            if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = C.Ink),
    ) { Text("去开启：找到「聊天军师」并打开") }
    Text("如果开关是灰色的：设置 → 应用 → 聊天军师 → 右上角 ⋮ → 允许受限设置。", fontSize = 12.sp, color = C.Quiet)
    TextButton(onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }) {
        Text("另外：关闭电池优化，防止军师在后台被系统关掉", color = C.Teal)
    }
}

@Composable
private fun StepTarget() {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    Title("选择对象", "让她先私信你一次，然后在下面点选她。军师只会理会她的消息。")
    TargetPicker(prefs)
    Text("IG 的通知要显示消息内容：IG → 设置 → 通知 → 消息，确认通知已开启。", fontSize = 12.sp, color = C.Quiet)
}

@Composable
private fun StepKey() {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var key by remember { mutableStateOf(prefs.groqKey) }
    Title("填 Groq key", "军师用 Groq 的免费 AI。去 console.groq.com 用 Google 登录，在 API Keys 建一个，复制贴在这里。不用绑卡。")
    OutlinedTextField(
        value = key, onValueChange = { key = it; prefs.groqKey = it },
        label = { Text("Groq API key（gsk_ 开头）") }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
    )
    TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.groq.com/keys"))) }) {
        Text("打开 console.groq.com", color = C.Teal)
    }
    Text("key 会加密保存在这台手机里，只用来连 Groq。", fontSize = 12.sp, color = C.Quiet)
}

@Composable
private fun StepVoice() {
    val ctx = LocalContext.current
    var count by remember { mutableIntStateOf(Db.get(ctx).samples().size) }
    OnResume { count = Db.get(ctx).samples().size }
    Title("教军师你的口吻", "这是最重要的一步。给军师看你平时怎么打字，它写出来的才像你，不像机器人。")
    VoiceInput(onChanged = { count = Db.get(ctx).samples().size })
    Text("已有 $count 句。建议 20 句以上，之后也可以在设置里补。", fontSize = 13.sp, color = if (count >= 20) C.TealInk else C.Quiet)
    Spacer(Modifier.size(4.dp))
}
