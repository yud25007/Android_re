# Agent — Android 手机端 agent 工具

一个跑在 Android 手机上的 LLM agent：和模型对话，模型可以自己决定调用工具（时间、天气、计算、单位换算、便签、剪贴板、设备信息、联网搜索…），把结果喂回模型继续推理，直到给出答案。

## 功能

- **多轮工具调用循环**：`模型 → tool_calls → 执行 → 回填 tool 消息 → 再问模型`，最多 N 步（默认 8，可调）
- **SSE 流式输出**，边生成边渲染；可随时停止，已生成内容会落库
- **工具执行可视化**：每次调用显示工具名、参数、运行中/成功/失败，展开看结果
- **多会话管理**：侧边栏切换、新建、删除，自动按首条消息命名
- **便签面板**：agent 写的便签持久保存，UI 里可直接查看
- **设置**：Base URL / API Key / 模型 / 系统提示词 / temperature / 最大步数 / 流式开关
- **联网自动更新（两层）**
  - *内容层*：每条消息发送前自动联网抓一份实时上下文（城市天气 + HN 头条），作为隐藏 system 消息注入；抓不到静默降级，不打断对话。设置里可开可关、可改城市。
  - *版本层*：设置页自动检查 GitHub Releases，比较 tag 里的版本号 → 下载 APK（带进度条）→ FileProvider 交给系统安装器；缺「安装未知应用」权限时给出提示。
- **深色模式**、Material 3、edge-to-edge、会话与设置本地持久化

## 10 个内置工具

| 工具 | 作用 | 依赖 |
|---|---|---|
| `current_datetime` | 当前日期时间、星期、时区 | 无 |
| `calculator` | 四则运算、括号、幂、sqrt/log/sin… | 无 |
| `random` | 随机整数 / 随机挑选 | 无 |
| `unit_convert` | 长度·重量·温度·数据换算（省略类别自动判断） | 无 |
| `text_stats` | 字符/词/行统计 | 无 |
| `notes` | 读写本地便签，跨会话保留 | 无 |
| `device_info` | 厂商、型号、系统、屏幕、电量、内存 | 无 |
| `clipboard` | 读写系统剪贴板 | 无 |
| `weather` | 城市天气 + 多日预报（中文天气描述） | Open-Meteo，免 key |
| `web_search` | 网页检索，返回标题/摘要/链接 | DuckDuckGo，免 key |
| `web_fetch` | 抓网页正文（HTML→纯文本，可限长度） | 无 |
| `news_feed` | 读 RSS/Atom 头条（默认 HN） | 无 |

模型后端走 **OpenAI 兼容协议**，所以 OpenAI、DeepSeek、通义、Kimi、以及任何 `https://host/v1` 形式的网关都能用；填 Base URL + Key + 模型名即可。

## 构建

```bash
# 需要 JDK 17 + Android SDK（platform 34 / build-tools 34）
gradle :app:assembleDebug      # → app/build/outputs/apk/debug/app-debug.apk
gradle :app:assembleRelease    # → app/build/outputs/apk/release/app-release.apk（约 1.3MB，已签名）
gradle :app:testDebugUnitTest  # 逻辑单测：计算器、参数解析、agent 工具循环、RSS/HTML 解析
```

本机工具链在 `.tools/`（JDK 17、Gradle 8.9、Android SDK），`local.properties` 指向 `.tools/sdk`。
Release 签名用仓库里的 `agent.keystore`（storepass / keypass 都是 `agent123`，alias `agent`）。

## 代码结构

```
app/src/main/java/com/agent/mobile/
├── MobileAgentApp.kt          # Application：通知渠道
├── MainActivity.kt            # 入口，装载主题 + ChatScreen
├── ChatViewModel.kt           # 会话编排、流式状态、便签、设置
├── agent/
│   ├── Agent.kt               # ★ agent 循环 + 本地模型 ↔ wire 转换
│   └── AgentClient.kt         # 模型客户端抽象（测试可替换）
├── net/OpenAiClient.kt        # OpenAI 兼容：SSE 流式 / 非流式、tool_calls 解析
├── tools/                     # Tool 接口 + 12 个实现 + ToolRegistry + WebContext（自动联网抓取）
├── update/                    # 自更新：GithubRelease / UpdateChecker / UpdateInstaller / UpdateViewModel
├── data/                      # ChatMessage / Conversation / Settings / Store(SharedPreferences)
└── ui/                        # Compose：ChatScreen、气泡、工具卡片、会话抽屉、设置/便签弹窗、轻量 Markdown
```

## 自更新怎么配

1. 把仓库推到 GitHub（默认读 `dong/Android_re`，设置页「更新源仓库」可改）
2. 发一个 release，tag 写版本号（如 `v3`，程序会取 tag 里的数字和 `versionCode` 比）
3. 往 release 传一个 `.apk` 附件（取第一个 apk）
4. App 打开设置页会自动检查；有新版就显示说明 → 下载 → 安装

## 数据持久化用 SharedPreferences（会话 JSON + 设置 + 便签），没有引入数据库——单人单机场景够用。
