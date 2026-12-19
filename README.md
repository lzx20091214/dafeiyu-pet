# dsh-pet + 大肥鱼语音（安卓）

在 [dsh-pet-android-community](https://github.com/flyinghouse-ma/dsh-pet-android-community) 基础上加的**语音唤醒 + AI 对话**补丁：

- 保留原有的桌宠插件、悬浮窗、动画、拖拽（`src/` 原样保留，没动）
- 本地离线唤醒：喊「大肥鱼」（Sherpa-ONNX KWS）
- 本地离线识别：唤醒后录音 → 文字（Sherpa-ONNX ASR）
- 识别结果发到你的网关：`/chat/completions`（OpenAI 兼容，`Authorization: Bearer <token>`）
- 语音播报：网关返回音频 > 在线 TTS > 系统 TTS 兜底
- 全程**不需要电脑**：GitHub Actions 云端出 APK，手机下载安装

## 为什么要加一个壳

上游的壳 APK（`com.dsh.petframe`）是**预编译二进制**，没有源码，改不了。所以这里不碰它，而是新增一个自己的安卓壳：

```
dafeiyu-pet/
├─ src/…                     原插件（桌面渲染器，保持不变）
├─ patches/                壳补丁说明（历史记录，仍适用）
└─ app/                    ★ 新增：语音壳（Kotlin）
   ├─ build.gradle.kts
   └─ src/main/
      ├─ AndroidManifest.xml
      ├─ java/com/dafeiyu/pet/
      │  ├─ ui/            主界面 · 设置 · 对话
      │  ├─ service/       唤醒常驻服务 · 悬浮球
      │  ├─ engine/        KWS · ASR · 模型路径
      │  ├─ audio/         麦克风 · TTS
      │  └─ network/       网关（OpenAI 兼容）
      └─ res/…               布局与资源
```

两个模式，二选一：

| 模式 | 说明 |
|---|---|
| **混合模式**（推荐） | 原 `dsh-petframe` 壳照旧显示桌宠；新壳常驻后台听「大肥鱼」，唤醒后弹出对话窗，回复既显示在窗里、也直接朗读 |
| **独立模式** | 只用新壳，自带一个悬浮球当入口，不依赖 `dsh-pet` 和 3080 代理也能聊 |

## 模型不进仓库

两个模型（KWS 约 33 MB、ASR 约 74 MB）都**不提交**，三种拿法：

1. **构建时注入**（默认，Actions 会做）：`scripts/fetch_models.sh` 下载 → 解包 → 放进 `app/src/main/assets/models/`
2. **本地手动放**：把解压后的文件丢进 `app/src/main/assets/models/kws/` 和 `.../asr/`
3. **App 首次启动下载**：设置页点「下载模型」，App 自己去拉同一个地址

> 仓库里特意留了 `keywords.txt`（自动生成，方便看 diff），模型二进制和 tokens.txt 都被 `.gitignore` 排除。

目录约定（`ModelRegistry.kt` 里登记）：

```
assets/models/kws/{encoder,decoder,joiner}-epoch-12-avg-2-chunk-16-left-64.onnx
assets/models/kws/tokens.txt
assets/models/kws/keywords.txt        ← 唤醒词，随构建生成
assets/models/asr/{encoder,decoder,joiner}-epoch-99-avg-1.onnx
assets/models/asr/tokens.txt
```

`keywords.txt` 是按拼音 token 写的，本仓库用 `scripts/make_keywords.py` 生成「大肥鱼」那一行；
想加词就改脚本里的 `KEYWORDS`，或者用环境变量 `KWS_EXTRA` 传（每行 `拼音 @文字`）。
**注意要按模型的 token 表来拼拼音**，脚本会校验并警告。

## 云端编译

推送到 GitHub 后，Actions 自动跑 `.github/workflows/android-build.yml`：

1. JDK 17 + Android SDK（仅 build-tools / platform 34）
2. `scripts/fetch_models.sh` 拉模型（带本地缓存，第二次起很快）
3. `scripts/make_keywords.py` 生成 `keywords.txt`
4. `./gradlew :app:assembleDebug`
5. 产物上传到 Actions 的 **Artifacts**，并自动挂到 **Release**（打 tag 时）

产物是两个分 ABI 的 APK（已实测编译通过）：

| 文件 | 适用 |
|---|---|
| `app-arm64-v8a-debug.apk`（85 MB） | 近几年的机子，绝大多数是这种 |
| `app-armeabi-v7a-debug.apk`（83 MB） | 老 32 位机（备用） |

都下下来，装不上第一个就试第二个。

> 第一次跑大概 8~12 分钟（主要是下载模型和拉依赖）。
> 同步三方依赖走 JitPack（`com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v1.13.8`），
> 这是官方 aar，内含 `arm64-v8a / armeabi-v7a / x86 / x86_64` 的 `.so`。

## 两台手机怎么玩

**手机 A（上传代码）**

1. 浏览器打开 GitHub → 新建仓库（Public 或 Private 都行）
2. 把你手上的仓库内容整份上传：
   - 网页版：仓库首页 → Add file → Upload files → 拖入内容（单个文件别超 25 MB，本项目最大的文件 < 200 KB，没问题）
   - 或者用 Termux + git（见 `docs/termux.md` 的一段命令）
3. 等 Actions 跑完：仓库 → **Actions** → 最新一次构建 → 底部 **Artifacts** → 下载 `app-debug-apk`
4. 解压得到 `app-debug.apk`，用微信/QQ 文件传输、网盘或 Termux 的 `python3 -m http.server` 扔给手机 B

**手机 B（安装测试）**

1. 打开 APK 安装（允许「未知来源」）
2. 首次启动按提示给：**录音、通知、悬浮窗**权限；建议再去电池优化里把本 App 设成「不限制」
3. 设置页填网关：Base URL、Token、模型名（默认 `/chat/completions`）
4. 回主界面点「开始监听」→ 看到常驻通知 → 喊「大肥鱼」
5. 唤醒后会弹对话窗并自动录音，说完静音 1.5 秒自动收尾 → 发给网关 → 回答显示 + 朗读
6. 不想聊了：对话窗里点「别说了」

不想把 token 打进 APK 的话，token 只存在手机本地（SharedPreferences），构建时不要写进代码。

## 手动跑（有电脑时的对照）

```sh
./scripts/fetch_models.sh          # 拉模型（MODELS_CACHE=/tmp/models 可复用缓存）
python3 scripts/make_keywords.py   # 生成 keywords.txt
./gradlew :app:assembleDebug       # 出 APK: app/build/outputs/apk/debug/app-debug.apk
```

## 已知限制

- 壳在「混合模式」下只能**监听 + 弹窗**，没法把语音指令塞进原桌宠的 WebView（原壳没开放接口）。
- 唤醒词模型是拼音建模，识别「大肥鱼」对普通话口音敏感；不灵敏就调 `keywordsScore / keywordsThreshold`（`KeywordSpotterEngine.kt`）。
- 后台被国产系统杀掉是常态，务必加电池白名单 + 允许自启动。
- 在线 TTS 的请求体是通用形态（`{"text": "..."}` 返回音频二进制），接你自己的服务时可能要改 `TtsPlayer.fetchOnlineTts`。
- 设置页里填的「唤醒词」只是给你自己看的备注，真正生效的是 `keywords.txt`（要改就重新构建）。
- 本机已经实测编译通过：`BUILD SUCCESSFUL`，APK 内模型文件是 Stored（未压缩），四个 ABI 的 `.so` 都在。

## 许可证

沿用上游 MIT；新增的 `app/` 部分同样 MIT。
