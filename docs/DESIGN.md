# 火花盒 SparkBox · 设计文档 v0.1

> 一个装在 Android 手机里的「双账号抖音续火花盒」：两个抖音账号都在 App 内登录，每天自动让 A→B、B→A 各发一条消息；带防重发、限流保护、火花日历与加密备份。
> 本文件是需求与设计的权威版本；用户批准后按此拆解开发计划。

## 1. 背景与目标

### 1.1 用户需求（原文要点）
制作一个抖音续火花软件，可在 GitHub 查参考代码。要求：
1. 支持双方的抖音登录在同一个 App，以便一起续火花；可以采用网页版来续火花。
2. 思考并添加实用功能。

### 1.2 产品目标
- 双账号（A、B）都在同一台手机、同一个 App 内完成登录，登录态长期保存。
- 每天自动完成双向消息：A→B 一条、B→A 一条，保证双方每天都有消息。
- 过程可核查：发送结果有回显证据；不确定时不重发。
- 对平台风控保持克制：每天每号仅一条、随机文案、随机延迟、遇验证即停。

### 1.3 参考项目结论（2026-12 调研）
- 抖音网页聊天页 https://www.douyin.com/chat 可被浏览器自动化，GitHub 上已有多个续火花项目（最高 752★）。
- 多个仓库明确说明：云端 / GitHub Actions 风控严重，本机运行成功率最高。本 App 运行在用户自己的手机上，属于推荐场景。
- 现有工具都只登录一个账号、单向发消息；本项目做「双账号同 App + 双边互发」，是明确差异点。

## 2. 方案选择

| 方案 | 做法 | 结论 |
| --- | --- | --- |
| A 原生 Android App（已选） | Kotlin + Compose；内置 WebView 登录与发送；Cookie 加密；WorkManager 定时 | 采用。体验最好、可长期驻留、可复用签到盒成熟壳 |
| B 双 WebView 同时在线 | 两个独立进程各跑一个 WebView，Cookie 天然隔离 | 备用。多进程 WebView 的稳定性与机型兼容需真机验证，工期更高 |
| C 网页 / 云端脚本 | Playwright 跑在 Actions 或服务器 | 否决。不能满足「同一个 App 双登录」，且云端风控基本不可用 |

## 3. 总体架构

MainActivity（Compose，三 Tab：首页/记录/设置）
domain：SparkService（双边发送编排、防重、结果判定）、ScheduleMath（下一次发送时间）、TemplateEngine（模板变量与随机文案）、SendLedger（当日台账）
webview：WebViewFactory（统一安全配置）、BrowserController（加载/切号/Cookie/JS 注入）、DouyinDomScript（聊天页 JS 脚本）、LoginFlow（登录检测与 Cookie 抓取）
data（Room）/ security（Keystore）/ backup（.spark 备份）
work：SparkWorker（每日自动执行）、SparkScheduler（唯一 WorkManager 入口）、SparkNotifier（结果与登录失效通知）

- 语言/框架：Kotlin 2.0.21、Jetpack Compose、Room、WorkManager、AndroidX WebKit。
- 版本：compileSdk = targetSdk = 34，minSdk 26，JVM 17；沿用签到盒已在本机验证的构建配方。
- 依赖方向：ui → domain → webview/data/security，禁止反向。

## 4. 双账号登录与切换

### 4.1 登录
- 两个槽位：账号 A、账号 B（可改名备注）。每个槽位卡片显示头像、昵称、登录状态、上次校验时间。
- 点击「登录」打开内置 WebView，加载抖音登录页；用户用抖音 App 扫码（或页面允许的手机号方式）完成登录。
- 登录成功判定：页面出现聊天入口/会话列表，且 CookieManager.getCookie("https://www.douyin.com") 包含登录态 Cookie（如 sessionid/sid_guard）。
- 抓取并加密保存：Cookie 头 + 当前 localStorage 快照（若为空则不存），AAD = account:<slot>；同时抓取昵称/头像用于展示。
- 保存后清理 WebView 的 Cookie 与 WebStorage，再引导登录另一个账号，避免串号。

### 4.2 发送时的切换（v1 策略：顺序切换）
- 同一时刻只让一个账号处于活动状态，A 发完再切 B：
  1. CookieManager.removeAllCookies + WebStorage.deleteAllData（清干净上一个号）。
  2. 注入目标账号 Cookie（domain=.douyin.com）。
  3. 打开 https://www.douyin.com/chat，等待聊天页就绪。
  4. 执行发送；结束后再次抓取 Cookie 回写（服务端可能轮换），加密保存。
- 为什么不用两个 WebView：Android WebView 的 CookieManager 是进程级共享，普通双 WebView 不能隔离；多进程方案（方案 B）复杂，v1 先不做。若真机验证发现顺序切换会导致登录态丢失，则升级为多进程 WebView Profile（不影响 UI 与业务层）。

### 4.3 登录态校验
- 每次发送前先加载聊天页：若被重定向到登录页、出现二维码/「登录」按钮，判 NEED_LOGIN，停止当天发送并发通知。
- 设置页提供「检查登录状态」：只读打开聊天页，不发送消息。

## 5. 会话绑定

- 首次绑定：App 通过注入 JS 读取当前账号的会话列表（标题、头像、data-conversation-id），以原生列表展示；用户勾选对方账号对应的会话。
- 双向绑定：账号 A 选择 B 的会话；账号 B 选择 A 的会话。保存为一条 Binding。
- 发送时定位顺序：
  1. 按保存的 data-conversation-id 精确查找；
  2. 找不到则按会话标题精确匹配（标题必须唯一，否则判失败并提示重新绑定）。
- 打开会话后二次校验：活动会话的 data-conversation-id 必须等于绑定值，且会话标题匹配；不匹配则中止，绝不发送。
- 好友改昵称/改备注：优先按 id 仍然命中；标题变化只影响展示。

## 6. 发送引擎

### 6.1 页面适配
抖音聊天页存在两套实现（参考项目已按公开 bundle 校验）：
- 新版 IM SaaS：行 #sub-app [data-e2e="conversation-item"]；标题 .conversationConversationItemtitle；滚动容器 .conversationConversationListwrapper；输入框 #sub-app [data-e2e="msg-input"] [contenteditable="true"]。
- 旧版：#sub-app 内的 li.semi-list-item 与 item-header-name-* 节点。
- 脚本同时支持两套；优先新版，旧版作为兜底。选择器全部集中在 DouyinDomScript 一处，页面改版时只改这里。

### 6.2 发送步骤（JS 注入）
1. 等聊天页就绪（#sub-app + 会话列表或输入框出现，超时 20s）。
2. 定位会话行 → 点击 → 等待会话打开。
3. 校验活动会话 id 与标题。
4. 填入文案：聚焦输入框，用 execCommand('insertText') / beforeinput+input 事件写入，触发 React 状态更新。
5. 发送：优先点击输入框旁的发送按钮（按按钮文字「发送」或图标附近位置启发式）；失败则模拟 Enter（keydown/keyup，keyCode 13）。
6. 校验回显：等待输入框清空且消息列表出现与文案一致的新气泡；同时观察是否出现「操作频繁/安全验证」提示。
7. 结果分级：
   - SUCCESS：回显匹配；
   - PENDING：已提交但未能确认回显（当天不重发）；
   - FAILED：明确失败（可当天补发一次）；
   - NEED_LOGIN：登录失效；
   - LIMIT：触发限流/验证，立即停止双边任务。

### 6.3 反风控
- 每账号每天最多一条；同一账号两次发送至少间隔 4 小时（防手动+自动重复）。
- 文案从模板库随机选，变量 {date}/{days}/{nickname}/{time} 替换；避免每日完全相同。
- 发送前随机等待 0–30 秒（可配置 0–5 分钟），输入模拟逐字（可选）。
- 页面出现验证码/滑块：不识别、不绕过、不重试，直接 NEED_LOGIN 并通知用户手动处理。
- 每天最多执行一次自动化任务；失败只在发送窗口内补发一次。

## 7. 定时与失败处理

- 默认每天 09:00 执行，可在设置里改（0–23 点）；可选发送窗口（默认 09:00–22:00）。
- 调度：WorkManager 每日周期任务（SparkScheduler 唯一入口，改时间即时重排）；执行时用前台通知告知进度（可选）。
- 补发：FAILED 时在窗口内安排一次性重试（默认 2 小时后）；PENDING 不重试。
- 兜底：打开 App 时若「今天已过发送时间且未完成」，首页提示并可一键补跑。
- 提醒：默认 20:00 若当日仍有方向未成功，发本地通知「今天火花还没续」。
- 通知：执行结束发一条汇总（成功/失败/需登录），不含 Cookie 与消息全文（只显示前 20 字）。

## 8. 数据模型（Room v1）

- Account：id、slot(0/1)、nickname、avatarUrl、cookieCipher(ByteArray)、storageCipher(ByteArray?)、lastLoginAt、lastCheckedAt、status。
- Binding：id、accountAId、accountBId、conversationIdA、conversationIdB、targetNameA、targetNameB、enabled、createdAt。
- SendLog：id、day(YYYY-MM-DD)、accountId、direction(A2B/B2A)、targetName、message、status、evidence、durationMs、createdAt。
- Setting：key/value（schedule_hour、window_start、window_end、templates_json、biometric_lock、onboarded、retry_enabled、random_delay_max 等）。
- 迁移策略：v1 用 exportSchema = true；后续改表必须写 Migration，禁止 destructive migration。

## 9. 界面（iOS 风格）

- 三 Tab：首页 / 记录 / 设置。
- 首页：顶部「今日双边状态」大卡（已续/待续/异常）；两张账号卡；绑定关系卡；主按钮「立即续火花」；下次执行时间；「手动打开聊天页」兜底入口。
- 登录页：WebView + 底部操作栏（完成登录/取消），顶部提示「请用抖音 App 扫码，只登录你本人或有授权的账号」。
- 绑定页：会话列表（头像+标题）、搜索、确认绑定。
- 记录页：最近 84 天火花日历（热力图）+ 连续天数 + 里程碑 + 明细列表（状态筛选、导出 CSV/文本）。
- 设置页：发送时间、模板管理（增删改、随机顺序）、随机延迟、补发开关、通知权限、生物识别锁、加密备份导出/导入、诊断/稳定性自检、风险声明。
- 视觉规范沿用签到盒：#007AFF 强调、#34C759 成功、#FF9500 警告、#FF3B30 危险；分组卡片、胶囊开关、无 Material 波纹。

## 10. 安全与隐私

- Cookie / localStorage 快照用 AES-256-GCM 加密存 Room，密钥在 Android Keystore（优先 StrongBox，失败回落 TEE/内存）。
- android:allowBackup="false"，关闭云备份与设备迁移。
- 备份文件 .spark：口令加密（PBKDF2-HMAC-SHA256 21 万次），口令不落盘。
- 日志脱敏：不打印 Cookie/token/手机号；消息内容仅存前 100 字用于核验与记录，可在设置里关闭。
- WebView：禁 file:// 与 content://、禁混合内容、开 Safe Browsing、JS Bridge 白名单；发送结束清理 WebStorage 与缓存。
- 无第三方统计/广告/崩溃 SDK；唯一网络请求发往 douyin.com（以及用户主动触发的备份文件本地读写）。
- 生物识别锁默认关闭；开启后切后台 3 分钟自动上锁。
- 威胁模型：防「手机被他人拿到但未 root」；已 root 不在防护范围。

## 11. 风险与合规边界

- 抖音用户协议不支持自动化操作；可能触发验证、限流、功能限制或封号。App 内首次启动须展示风险声明并要求确认。
- 只允许登录本人账号或已获得明确授权的账号；不做批量营销、不刷量。
- 不实现任何验证码/滑块识别或绕过；遇到即停。
- 网页改版会让选择器失效：提供「诊断」页（显示聊天页版本、选择器命中情况、截图）、「重新绑定」和「手动打开聊天页」兜底。
- 云端/模拟器不列为运行方式；本 App 只在本机使用。

## 12. 非目标（v1 不做）

- 多好友/多目标批量续火花（v1 只做一对账号 A↔B；数据模型预留扩展）。
- 群聊续火花、creator 通道。
- 自动回复/聊天机器人、AI 陪聊。
- 桌面小组件、快捷指令（放到后续版本）。
- iOS / 网页版 / 桌面端。

## 13. 验收标准

1. 双账号可分别扫码登录，重启 App 后仍保持登录态；设置里「检查登录」不发送消息。
2. A、B 会话分别绑定成功；发送前身份校验能识别「会话对不上」并中止。
3. 手动「立即续火花」完成 A→B、B→A 各一条，记录页两条 SUCCESS 且能在抖音 App 里看到消息。
4. 发送回显不明时记 PENDING，当天不重发；明确失败时窗口内最多补发一次。
5. 每日定时在设定时间 ±30 分钟内执行（真机验收，WorkManager 允许的延迟如实说明）。
6. 登录失效时首页显示「需重新登录」，并发出通知。
7. 备份可导出/导入，导入后双账号与绑定关系完整恢复。
8. 本机构建 :app:testDebugUnitTest 全绿、assembleDebug/assembleRelease 产出 APK；GitHub Actions 能出包。
9. 安全自检：数据库无明文 Cookie；allowBackup=false；日志无敏感字段。

## 14. 里程碑

- M1 项目骨架 + 双账号登录（真机验证登录与切换）
- M2 会话绑定 + 单账号发送（真机验证 A→B）
- M3 双边发送 + 防重台账 + 记录页
- M4 定时 + 通知 + 补发 + 限流保护
- M5 模板/一言、火花日历、里程碑、备份导出
- M6 加固、GitHub Actions、Release、真机验收清单

## 15. 构建与交付

- 本机：JDK21 + Gradle 8.14.3 + /root/android-sdk；android.aapt2FromMavenOverride=/usr/bin/aapt2 只写本机 gradle.properties。
- 交付：app-debug.apk、app-release.apk、README、设计文档、真机验收清单。
- 仓库：spark-box（公开/私有由用户定），GitHub Actions 出 APK（沿用签到盒的 build.yml / release.yml 思路）。
