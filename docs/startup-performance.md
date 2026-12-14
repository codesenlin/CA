# 冷启动与脚本引擎性能

本文记录 CA 冷启动时脚本引擎加载的实测数据、瓶颈判断和可选优化路线。

## 结论先行

CA 的业务代码是 **Kotlin/JS**，最终产物是 `assets/script.cjs`（约 550KB），
启动时由 cadroid 的 Rhino 引擎在运行时解析、生成解释器 IR 后执行。

APK 里的 `classes.dex` 是 **cadroid 壳、Rhino 引擎、AndroidX/SDK** 的 JVM 字节码，
不包含 CA 的 Kotlin/JS 业务代码。因此：

- DEX 校验 / AOT / VDEX 优化的是壳和引擎，不是 CA 脚本
- 脚本冷启动时间主要花在 Rhino 解析 JS 上
- 想显著降低冷启动，需要改变 CA 的编译目标或加载方式，而不是调 DEX 优化

## 实测数据

测试环境：

```text
设备: OPPO PERM10 / Android 14 (API 34)
版本: 1.2.20 (20769)
构建: shellBuildDebug
```

冷启动测量：

```text
Splash 总耗时:     约 1.4s
Rhino 脚本编译:    6.0s ~ 7.2s
脚本执行:          约 110ms
```

日志位置：

```text
D/Script: Script Compiled in <n>ms
I/Script: 脚本执行完毕，用了 <n>ms
```

测量命令：

```bash
adb shell am force-stop com.xero.ca.debug
adb shell am start -W -a android.intent.action.MAIN \
  -c android.intent.category.LAUNCHER \
  -n com.xero.ca.debug/com.xero.ca.MainActivity
adb logcat -d -v brief | grep -E 'Script Compiled|脚本执行'
```

## 做过的尝试

### 1. 全量 AOT

```bash
adb shell cmd package compile -m speed -f com.xero.ca.debug
```

结果：

```text
Script Compiled in 7594ms
```

没有改善。全量 AOT 优化的是 cadroid/Rhino 的 dex 代码，
不会预编译 Rhino 运行时才读到的 JS。

### 2. Rhino 脚本缓存

CA 里已有 `ScriptFileStream.writeScript/readScript` 和 `ScriptManager` 的
`script.obj` 缓存路径，但原来只在调试源生效。尝试对正式包启用后：

```text
缓存文件只有 1436 字节
内容: java.io.NotSerializableException
```

原因：Rhino 1.9 的 `JSScript` 不实现 `Serializable`，无法用 Java 对象流缓存。
该缓存方案不可用，已还原。

### 3. 关闭 Rhino debug 信息

```kotlin
cx.optimizationLevel = -1
cx.setGeneratingDebug(false)
```

结果：

```text
Script Compiled in 7197ms
```

没有明显改善。解释器模式下编译开销主要是解析和 IR 生成，不是调试信息。

## 为什么 Kotlin/JS 不等于 dex

```text
CA       Kotlin/JS  → script.cjs → Rhino 解析执行
cadroid  Kotlin/JVM → classes.dex → ART 执行
```

Kotlin/JS 只是“用 Kotlin 语法写 JavaScript”，产物仍是 JS。
它可以被打包进 APK 的 assets，但不能直接作为 dex 执行。

## 可选路线

### A. 保持 Kotlin/JS + Rhino（现状）

优点：

- 保留旧 JS API、`api.xxx` 动态调用和扩展生态
- 改动最小

缺点：

- 每次冷启动都要解析约 550KB JS
- DEX/AOT 优化帮不上忙

### B. Kotlin/JVM 重写核心

把启动必需的核心改成 Kotlin/JVM，编译进 dex：

```text
CA core → Kotlin/JVM → classes.dex
```

优点：

- 启动走 ART，AOT/VDEX 直接有效
- 理论上能消掉大部分 Rhino 解析时间

缺点：

- CA 大量依赖 Rhino 的 `Scriptable`、动态 `api.xxx` 和 JS 扩展接口
- 迁移量大，且会破坏现有 JS 扩展兼容性

### C. 混合方案

```text
启动关键路径（命令补全、设置、UI 桥接） → Kotlin/JVM + dex
扩展/动态脚本                          → Kotlin/JS + Rhino
```

优点：

- 优先解决冷启动，不必一次迁完
- 扩展生态可以继续用 JS

缺点：

- 需要先切清 JVM 与 JS 的边界
- 桥接层设计成本高

### D. 构建期把 JS 预编译成 dex/class

在 PC 上把脚本编译成 Android 可加载的字节码，运行时直接加载。

优点：

- 保留 JS 开发方式，运行时省掉解析

缺点：

- 需要改构建链和 Rhino 类加载方式
- Rhino 优化器产物、dex 生成和扩展兼容都要验证
- 工程复杂度最高

### E. 拆分脚本 + 按需编译

先编译启动必需的小核心，其余模块延后加载。

优点：

- 不需要换语言
- 冷启动只承担一部分解析

缺点：

- CA 目前是单文件 bundle，模块耦合深
- 需要先做模块边界和依赖分析

### F. 保持进程常驻

脚本只编译一次，后续打开复用进程。

优点：

- 实现简单
- 热启动几乎无解析成本

缺点：

- 耗电、占内存
- 不能解决真正的冷启动

## 建议

短期不建议继续在 DEX/AOT/序列化缓存上投入，收益已经验证很低。

中期建议优先评估 **C（混合方案）**：

1. 统计启动路径上真正必需的 CA 模块
2. 把命令补全、设置、基础 UI 桥接切到 Kotlin/JVM
3. 扩展和低频动态逻辑继续走 Rhino
4. 用同一套冷启动测量脚本做前后对比

如果目标是“完全不改语言、只优化加载”，再考虑 **E** 或 **D**。

## 方案

- [startup-split-plan.md](archive/startup-split-plan.md)：core/lazy 拆包
- [startup-dex-plan.md](archive/startup-dex-plan.md)：内置 dex + JS 回退 + 热更新

## 相关文档

- [kotlin-readme.md](archive/kotlin-readme.md)：Kotlin/JS 工程结构
- [kotlin-migration.md](archive/kotlin-migration.md)：CA.js → Kotlin/JS 迁移记录
- [cadroid native-api](https://github.com/codesenlin/cadroid/blob/dev/docs/native-api.md)：cadroid 原生接口
