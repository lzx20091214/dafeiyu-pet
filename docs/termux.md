# 双手机操作教程

全程只用两部手机，不需要电脑。

---

## 手机 A（上传代码、云端编译）

### 1. 建仓库

浏览器打开 GitHub → 右上角 `+` → **New repository** → 起个名（比如 `dafeiyu-pet`）→ Create。

> Public 或 Private 都行；Private 也能用 Actions，免费额度一样管够。

### 2. 上传代码

**方式 A：网页上传（最简单）**

仓库首页 → **Add file** → **Upload files** → 把 `dafeiyu-pet` 文件夹里的内容整个拖进去（注意要保留目录结构：`app/`、`scripts/`、`.github/`）→ Commit changes。

> ⚠️ GitHub 网页上传对 `.github` 隐藏目录支持不太好，**最稳的是方式 B**。

**方式 B：Termux + git（推荐）**

手机装 [Termux](https://f-droid.org/packages/com.termux/)，执行：

```sh
pkg update && pkg install -y git unzip
git config --global user.email "you@example.com"
git config --global user.name "you"

# 把代码先放手机里（比如从微信/QQ 存到的下载目录）
cd ~/storage/downloads        # 首次要 termux-setup-storage
unzip dafeiyu-pet.zip

cd dafeiyu-pet
git init
git add -A
git commit -m "init: dafeiyu voice pet"
git branch -M main
git remote add origin https://github.com/<你的用户名>/dafeiyu-pet.git
git push -u origin main
```

推送时 GitHub 会要 token：去 GitHub → Settings → Developer settings → **Personal access tokens → Fine-grained** 或 Tokens(classic)，勾 `repo`，当密码用。

### 3. 等 Actions 跑完

仓库 → **Actions** → 点最新一次 `Android Build`：

- 步骤大致是：JDK17 → 下模型（33MB + 74MB）→ 生成 `keywords.txt` → `./gradlew :app:assembleDebug` → 上传
- 第一次 8~12 分钟，之后有模型缓存 3~5 分钟
- 绿勾后，页面底部 **Artifacts** → 下载 `app-debug-apk`（是个 zip）

### 4. 把 APK 传给手机 B

- 解压 `app-debug-apk` → 得到 `app-arm64-v8a-debug.apk` 和 `app-armeabi-v7a-debug.apk`（两个都发过去，先装第一个）
- 用微信「文件传输助手」发给自己 → 手机 B 打开另存
- 或者手机 A 开个局域网服务：Termux 里 `cd 到 apk 目录 && python3 -m http.server 8000`，手机 B 浏览器开 `http://手机A的IP:8000/app-arm64-v8a-debug.apk`
- 或者直接传到网盘/QQ 群文件

---

## 手机 B（安装测试）

1. 点开 APK 安装，系统提示「未知来源」→ 允许
2. 首次启动点弹窗里的权限：**录音 / 通知 / 悬浮窗**（悬浮窗在设置里单独开也行）
3. 建议去系统「电池 → 电池优化」把 `大肥鱼语音` 设为**不限制**（小米/华为还要开「自启动」），不然后台容易被杀
4. 点 **设置** 填网关：
   - Base URL：`https://你的网关/v1`
   - Token：你的 key
   - 模型名：`gpt-4o-mini` 之类
   - 接口路径：`/chat/completions`
   - 在线 TTS 地址：有就填，没有留空走系统 TTS
5. 回主界面点 **开始监听** → 通知栏出现「大肥鱼在听着呢」
6. 对着手机喊 **「大肥鱼」** → 弹对话窗，直接说话 → 静音 1.5 秒自动收尾 → 显示识别文字 → 发网关 → 显示回复并朗读
7. 不想听就点对话窗的「别说了」，或在通知栏点「停止监听」

---

## 想改唤醒词

唤醒词是按拼音 token 拼的，改 `scripts/make_keywords.py` 里那行：

```python
KEYWORDS = [
    ("d à f éi y ú", "大肥鱼"),
]
```

比如要「小肥鱼」：`("x iǎo f éi y ú", "小肥鱼")`。
改完 push，Actions 重新构建即可。

> 拼音要按模型的 token 表来拼（声母 + 带调韵母，逐个空格隔开）。
> 脚本会自动校验 token 是否存在，不存在的会打警告。
