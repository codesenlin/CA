# 冷启动拆分方案

> 目标：把 Rhino 冷启动从 6–7s 降下来，同时保留 JS 扩展与现有 API。
> 前提：不换主引擎；QuickJS 仍只做侧载。

## 一、先确认瓶颈

当前启动：

```text
Splash 1.4s
Rhino 解析单文件 script.cjs 6–7s
脚本执行 110ms
```

已排除：

```text
dex 全量 AOT          → 不碰 JS
script.obj 序列化缓存 → Rhino Script 不可序列化
关闭 debug 信息       → 基本无收益
```

结论：

```text
必须先减少“启动时 Rhino 要解析的 JS 体积”
只把 install* 延后执行，不能减少解析时间
```

## 二、拆分目标

```text
core.cjs
  启动必需：壳桥、G/L、CA 基础、设置、命令输入、权限页
lazy/*.cjs
  首屏之后才用：网络、用户、更新、插件、调试、低频设置
```

启动顺序：

```text
Rhino 编译 core
→ 执行 core
→ 显示首屏 / 权限页
→ 后台加载 lazy 模块
→ 首屏需要时再同步补齐
```

## 三、候选边界

### core（启动路径）

```text
core/BuildConfigData
core/FileLogger
core/G
core/JavaReflect
core/IntColor
core/L
core/PWM
core/PopupPage
core/Intl
core/Accel
core/JSONLanguageService
core/Threads
core/QuickAccel
core/CA 基础
ui/UIHelp
ui/Common
ui/PopupWindow
ui/adapter/*
android/AndroidBridge
android/DBSettings
android/IntColor
android/SettingsCompat
```

### lazy（首屏之后）

```text
ca/CA.Library
ca/CA.IntelliSense
ca/CA.Assist
ca/CAIdList
ca/CABatch
ca/CATutorial
ui/Tutorial
ui/JSONEdit
ui/DebugUtils
ui/NetworkUI
ui/ConsolePanel
ui/Plugins
network/NetworkUtils
network/Updater
network/UserManager
network/IssueService
network/GiteeFeedback
network/PushService
network/WSServer
game/MCAdapter
game/NeteaseAdapter
android/ExternalStorage
android/DexPlugin
android/LPlugins
android/SafeFileUtils
```

实际边界以依赖扫描为准，不能只按目录切。

## 四、代码要改什么

### 1. JS 入口

`Pending.installAll()` 拆成：

```kotlin
fun installCore()          // 启动必需
fun installLazyGroup(name) // 首屏后按组加载
```

`CA.kt` 也要拆：

```text
CA.installBase()
CA.installLibrary()
CA.installIntelliSense()
CA.installAssist()
```

`CA.Library` / `IntelliSense` / `Assist` 目前是启动时直接 build 的，需要改成惰性 getter 或占位代理，避免首屏调用时缺失。

### 2. 原生加载器

`ScriptManager` 增加：

```kotlin
fun executeAdditionalScript(assetName: String)
fun preloadLazyScripts()
```

约束：

```text
只在 Script_Loader 线程执行
不重复初始化全局对象
加载失败只禁用对应 lazy 组，不影响 core
按 manifest 顺序加载
```

### 3. 构建

`cabuildtools` 增加：

```text
script.core.cjs
script.lazy.<group>.cjs
script.manifest.json
```

Kotlin/JS / webpack 需要多入口或 code splitting；不能只是把 `script.cjs` 复制成两份，否则共享状态会分裂。

### 4. 签名 / 热更新

现有 `script.cjs` 有签名、hash、热更新校验；JS 现在是明文，APK 的 ZIP 负责压缩。
拆分后必须：

```text
每个 chunk 单独 hash
manifest 记录 chunk 列表
热更新包同时更新 core + lazy
旧版本客户端拒绝未知 chunk
```

## 五、依赖问题

CA 的模块不是独立包，存在：

```text
install 顺序
全局 MapScript
CA 单对象
LockClasses 尾部锁定
UI 适配器交叉引用
```

所以拆分前需要先做：

```text
1. 每个 install* 的依赖清单
2. 启动路径实际调用图
3. 首屏后才会触发的 API 清单
4. 哪些模块可以“空实现 + 首屏后替换”
```

## 六、实施顺序

### P0：测量

```text
给 install* 每个模块加耗时日志
统计首屏前实际调用的模块
记录 core 候选的源码字节占比
```

先确认：

```text
解析时间 vs install 时间
```

如果 install 只占 100ms，拆 install 没用，必须拆 bundle。

### P1：core 子集

```text
先做一个只 install core 的构建
bundle 仍全量，验证首屏不崩
```

这一步只验证边界，不降冷启动。

### P2：真正的 bundle 拆分

```text
core.cjs + lazy chunk
原生先执行 core
首屏后执行 lazy
```

目标：

```text
core 体积降到 25–35%
冷启动降到 2–4s
```

### P3：按需补齐

```text
用户打开设置/插件/网络页时
再同步加载对应 lazy 组
加载中显示轻量占位
```

### P4：回归

```text
命令补全
设置全部页面
扩展包
热更新
权限/隐私
广告/统计
16KB APK
```

## 七、验收指标

```text
冷启动总时长
Rhino 编译 core 时长
lazy 首次加载时长
首屏可交互时间
内存增量
APK 体积增量
```

目标值先定：

```text
core 编译 < 2.5s
首屏可交互 < 3.5s
lazy 不阻塞首屏
```

## 八、风险

```text
CA 单对象拆分后，扩展可能读到空方法
install 顺序变化导致全局原型/线程池异常
lazy 加载时用户已经触发相关功能
热更新/签名链路变复杂
webpack 多入口共享模块重复打包
```

## 九、结论

```text
值得做，但先做 P0 测量。
没有“首屏调用图”之前直接拆，容易拆出启动崩溃或隐性回归。
```

建议下一步：

```text
先加 install 计时 + 首屏调用统计
再决定 core 边界
```


## 十、补充：实际体积与快照

实测：

```text
Internal.kotlin.cjs  约 1.8 MB
modules/ 全部        约 44 KB
```

所以拆分对象是 Kotlin/JS bundle，不是 `modules/`。

模块扫描见 [startup-module-inventory.md](startup-module-inventory.md)。

快照单文件可以保持 `main.js` 格式，但内容改成：

```text
bootstrap
+ 内嵌 chunk 字符串
+ lazy eval 调度
```

物理上仍是一个 JS 文件，逻辑上分 chunk；dex 路径必须使用真正独立的 chunk 文件。


## 十一、拆分口径修正

不再按“首屏/低频”主观分类，改为按包目录常规拆分：

```text
core / android / json / text / ui / ca / network / game
```

`bootstrap` 保留为聚合入口。每个 chunk 带 core 运行时依赖，能否成 jar 由 ClassCompiler 实测决定。


## 十二、启动核心 bundle 实测

组合：

```text
core + android + json + text + ui + ca
```

结果：

```text
ca-startup-poc.js  1.22 MiB
jar                ❌ method exceeds 64K
```

排除 `network` / `game` 后仍然过大，说明大头是：

```text
ca
ui
```

下一步不能只把网络/游戏挪走，必须继续拆 `ca` / `ui`，并解决它们共享 `CA` 对象和 UI 基础 API 的问题。


## 十三、真实 lazy chunk 验证

已用 `ca/library` 编出 52.6 KB lazy 包，并通过 manifest 在真机加载：

```text
CA_LIBRARY_LAZY_OK
lazy chunk loaded: split/ca-library.js
```

注意：该 PoC 的 core 仍是完整 `script.cjs`，lazy 包也自带 core，所以还不能算真正的启动拆分；它验证的是“真实 CA chunk 能被 manifest 加载并安装到全局 CA 对象”。

下一步需要把 core 换成不含 CA/UI 大组的启动核心，否则只是重复加载。


## 十四、缩减后的启动核心

组合：

```text
core + android + json + text + ui + ca/base
```

结果：

```text
ca-startup2-poc.js  684 KiB
```

比带完整 ca 的 1.22 MiB 小，但仍远超 64K。

`ui` 的大文件：

```text
Common.kt          124 KB
PopupPage.kt        73 KB
DebugUtils.kt       58 KB
JSONEdit.kt         45 KB
NetworkUI.kt        25 KB
Tutorial.kt         20 KB
```

下一步要按 UI 文件继续拆：

```text
启动：G / L / UIHelp / Common / 基础 adapter / PopupWindow
延迟：DebugUtils / JSONEdit / NetworkUI / Tutorial / Plugins / ConsolePanel / PopupPage / EasterEgg
```


## 十五、UI 拆分与启动子集

`src/ui` 已分为：

```text
ui/base/    G / L / UIHelp / PWM / PopupWindow / Common
ui/adapter/ 基础适配器
ui/extra/   DebugUtils / JSONEdit / NetworkUI / Tutorial
            Plugins / ConsolePanel / PopupPage / EasterEgg
```

启动子集：

```text
core + android + json + text + ui/base + ui/adapter + ca/base
= 621 KiB
```

比 684 KiB 又小一点，但仍远超 64K；下一步需要继续压缩 `Common.kt` 和 `AndroidBridge`，或者接受“core 只是 JS 启动、dex 另做”。
