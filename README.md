# 聊天军师

Android App：她在 Instagram 私信时，帮用户想 3 条回复（A/B/C），由用户自己选择、确认后经 IG 通知的「回复」功能发出。

- 规格：见 Claude Docs「聊天军师 · 产品规格 v1」
- 只读 IG 私信通知，只读用户选定的对象；其他通知第一时间丢弃
- 权限：通知读取、网络、发通知。没有无障碍、悬浮窗、短信、通讯录、位置、相册
- 聊天记录只存手机本地，30 天自动删除，不做云备份
- AI：Groq（默认，免费）或 Anthropic Claude，用户自带 key，key 用 Android Keystore 加密

## 构建与发布

推送到 `main` → GitHub Actions 打包 debug APK 和 release AAB → 有上传权限时自动发布到 Play「内部测试」。

| Secrets | 用途 |
|---|---|
| `UPLOAD_KEYSTORE_B64` | 上传钥匙（.jks）的 base64 |
| `UPLOAD_KEYSTORE_PASSWORD` / `UPLOAD_KEY_ALIAS` / `UPLOAD_KEY_PASSWORD` | 上传钥匙的密码与别名 |
| `PLAY_SERVICE_ACCOUNT_JSON` | Play Console 上传用的服务账号 JSON |

| Variables | 用途 |
|---|---|
| `PRIVACY_URL` | 隐私政策网址 |
| `REPORT_URL`、`REPORT_FIELD_REASON`、`REPORT_FIELD_TEXT` | AI 内容举报用的 Google 表单 |

## 代码结构

| 路径 | 作用 |
|---|---|
| `notif/IgListener.kt` | 读 IG 通知、只认选定对象、记录对话 |
| `notif/ActionReceiver.kt` | 通知按钮：帮我想、发 A/B/C、确认、换一句；`Sender` 负责发送 |
| `notif/Notifier.kt` | 所有通知的样子 |
| `ai/Junshi.kt` | 所有 prompt：三选一、问军师、看图、截图学口吻、每周回顾 |
| `ai/AiClient.kt` | Groq / Claude 接口、出错处理 |
| `data/` | 设置（含 key 加密）、本地数据库 |
| `work/Workers.kt` | 每周回顾、30 天清理 |
| `ui/` | 所有画面（Jetpack Compose） |
