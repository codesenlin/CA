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

现有 `script.cjs` 有签名、GZIP、hash、热更新校验。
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
