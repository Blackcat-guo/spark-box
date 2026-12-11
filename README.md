# 火花盒 SparkBox

一个在 Android 手机上同时管理 **两个抖音账号**、每天互相续火花的本地 App。网页版抖音通过 WebView 登录与发送，不上传账号数据、不依赖自建服务器。

> 仅供学习与个人使用。抖音用户协议不支持自动化操作，可能触发验证、限流或封号；请只登录你本人或已获得明确授权的账号。遇到验证码、滑块或安全验证时 App 会立即停止，不会识别或绕过。

## 功能

- **双账号同 App**：A/B 两个槽位都支持**扫码登录、手机号验证码/账号密码登录、Cookie 导入**三种方式；Cookie 用 Android Keystore 的 AES-256-GCM 加密保存。
- **双向绑定**：分别选择“A 要发给谁”和“B 要发给谁”，保存会话 id 与昵称；发送前二次校验，防止发错人。
- **每日续火花**：每个账号每天最多一条，两个方向间隔至少 4 小时；随机等待 0–30 秒；可用模板变量 {date}、{days}、{nickname}、{time}。
- **手动 + 定时**：首页“立即续火花”可随时手动执行；定时任务设置在每天指定小时，WorkManager 负责重排。
- **结果分级**：SUCCESS / PENDING / FAILED / NEED_LOGIN / LIMIT；PENDING 当天不重发，FAILED 在发送窗口内补发一次；NEED_LOGIN/LIMIT 直接停手。
- **记录与通知**：按日分组、按状态筛选、文本导出；执行汇总、需重新登录、20:00 未完成提醒。
- **诊断与自检**：崩溃日志、主线程卡顿看门狗、聊天页选择器状态；日志统一脱敏 Cookie/token/手机号。
- **加密备份**：导出 `.spark` 文件（口令派生密钥 + AES-256-GCM），可跨设备恢复；导入时按新设备 Keystore 重新加密。

## 环境

- Android 8.0（API 26）及以上
- JDK 17、Android SDK 34
- Gradle 8.14.3（仓库带 wrapper，直接使用 `./gradlew`）
- 本仓库 AAPT2 在受限环境中通过 `~/.gradle/gradle.properties` 指向系统 `aapt2`；如你的环境正常可删除。

## 构建

```bash
# Debug（可直接安装）
./gradlew :app:assembleDebug

# Release（当前用 debug 签名，便于 v0.1 侧载；正式分发请改 signingConfig）
./gradlew :app:assembleRelease

# 单元测试
./gradlew :app:testDebugUnitTest
```

产物：

- Debug：`app/build/outputs/apk/debug/app-debug.apk`
- Release：`app/build/outputs/apk/release/app-release.apk`

安装：`adb install -r app/build/outputs/apk/debug/app-debug.apk`

## 首次使用

1. 打开 App，点账号 A 的卡片，选择一种登录方式：
   - **扫码登录**：在 WebView 里用抖音 App 扫码，检测到登录态后点“完成登录”。
   - **账号登录**：在 WebView 里切换到手机号验证码或账号密码方式登录。
   - **Cookie 导入**：粘贴已登录浏览器的抖音 Cookie（含 `sessionid` 或 `sid_guard`），点“校验并保存”，App 会注入 WebView 打开聊天页做真实校验。
2. 对账号 B 重复一次，两个账号使用同一个 App，不需要切换应用。
3. 点“绑定双方会话” → 加载 A 的会话并选择 B 的账号 → 加载 B 的会话并选择 A 的账号 → 保存。
4. 到“设置”确认发送小时、补发开关与模板。
5. 在首页点“立即续火花”做一次手动验证；成功后再等定时执行。
6. 允许通知权限，便于失败/需登录时收到提醒。

## 隐私与数据

- 账号 Cookie 只保存在应用私有目录的 Room 数据库，使用 Android Keystore 密钥加密；没有上传接口。
- 备份文件在本机用口令派生密钥加密；口令不保存，忘记无法恢复。
- 日志写入应用私有目录，写入前脱敏；不包含 Cookie 值、token 或手机号。
- `allowBackup=false`，禁用 Android 系统自动备份，避免 Cookie 被云备份带走。

## 已知限制

- 后台定时依赖 WorkManager；部分厂商 ROM 会限制后台任务，建议把 App 加入“允许后台运行/自启动”白名单。
- 发送在 WebView 内完成，页面结构变化可能导致选择器失效；选择器集中在 `app/src/main/java/com/sparkbox/webview/DouyinDomScript.kt` 一处更新。
- 抖音可能要求短信/扫码二次验证；App 只提示重新登录，不做自动验证。
- 备份含账号 Cookie，分享/上传备份文件前请自行评估风险。

## 目录

```text
app/src/main/java/com/sparkbox/
  data/        Room 实体、DAO、数据库
  security/    Keystore、AES-GCM、Cookie 加密
  backup/      .spark 备份容器与导入导出
  domain/      台账、结果判定、模板、调度、发送引擎
  webview/     WebView 基础设施、登录检测、DOM 脚本、会话网关
  work/        每日任务、补发、提醒、通知
  diag/        崩溃/卡顿日志与脱敏
  ui/          Compose 三 Tab、三种登录方式、绑定/模板/备份/诊断页
```

## 测试

```bash
./gradlew :app:testDebugUnitTest
```

覆盖备份容器、Room、台账、结果判定、调度数学、模板、发送引擎、账号加密、记录分组、Cookie 编解码、Cookie 登录态预检、DOM 脚本、登录检测、模板持久化、定时任务与日志脱敏。

## 真机验收

见 [docs/ACCEPTANCE.md](docs/ACCEPTANCE.md)。
