# CA 架构总览

> 本文描述当前状态；历史迁移与拆分方案见 [`archive/`](archive/README.md)。

## 定位

CA（命令助手）是运行在 Android 上的脚本核心：

```text
cadroid / 其他 Android 宿主
  → Rhino 1.9.2 解释执行 JS
  → CA 的 Kotlin/JS 产物（ES5 + webpack）
  → 直接调用 Android View / Context / 文件系统
```

因此 CA 的 JS 与 Android 深度绑定，交付形态是 **AAR**，不是纯 JS 库或 klib。

## 源码树

```text
src/
  jsMain/kotlin/ca/kotlin/
    bootstrap/      启动壳、hooks、Loader、MapScript、ctx、Pending
    ca/             CA 主对象与 9 组共享 caApi 模块
    core/           运行时、互操作、线程、加速、安装器
    ui/             通用 UI、页面、列表适配器
    android/        AndroidBridge、存储、设置、Dex、插件
    game/           MC / 网易适配
    network/        网络、更新、WebSocket、账号、反馈
    text/           多语言、样式文本、ISegment
    json/           JSONLanguageService
  androidMain/java/com/xero/ca/aar/
    CaAarStartup.java   可选 Java 启动调度接口
aar/
  build.gradle.kts      com.android.library（独立 Gradle build）
  settings.gradle.kts
  consumer-rules.pro
  src/main/AndroidManifest.xml
```

`config/`、`data/` 是跨 APK 共享的配置与公共数据，不属于 APK 资源目录。

## 构建

日常只有两条命令：

```bash
npm run build      # CA AAR → build/outputs/aar/ca.aar
npm run buildJs    # JS 源码，默认多文件
```

`npm run build` 的流程：

```text
Node 生成/摆放 CA 运行期资产到 aar/src/main/assets
  → ./gradlew -p aar assembleRelease   AGP 产出基础 AAR
  → ./gradlew -p aar assembleCaAar     注入可选 libs/*.jar，写最终 ca.aar
  → 导出 build/dist/命令助手(<version>)-debug.aar
```

默认 AAR 不含 Rhino ClassCompiler 的 `libs/*.jar`；需要 dex 实验产物时：

```bash
npm run build -- --with-dex
```

其他入口：

```bash
npm run buildJs -- --single   # 单文件调试产物
npm run buildApp              # 正式版 APK
npm run buildDebug            # 调试版 APK
npm run snapshot              # 快照版脚本
```

渠道参数 `-beta/-dev/-canary` 和风味参数 `-huangyxHUTAO` 见 [flavor-build.md](flavor-build.md)。

## AAR 内容

```text
AndroidManifest.xml
classes.jar                  CaAarStartup / Manifest / Host
proguard.txt                 consumer keep 规则
assets/script.cjs            主包
assets/script-stdlib.js      共享 stdlib
assets/script.manifest.json  启动清单
assets/split/*.js            24 个 lazy chunk
libs/*.jar                   可选，--with-dex 时附带
```

## Lazy chunks

唯一清单在 [`tools/lib/lazyAssets.mjs`](../tools/lib/lazyAssets.mjs)。当前 24 块：

```text
intellisense-core / param / ui
library-menus / man / views
assist-core / dialog / geo / component
settings-core / about / performance / appearance-intellisense /
  userdata-io / fcs-custom / paste
favorite-core / favorite-fav
idlist
batch-core / pattern / builder
agreement
```

约束与机制：

- 每个可调度 chunk 的 UMD 控制在 64 KiB 以内，便于未来 Rhino ClassCompiler/dex。
- 清单顺序即安装顺序；同组模块共用同一对象，晚绑定。
- `script.manifest.json` 由 `syncLazyAssets` 生成，cadroid 按序加载。
- 缺块不会崩：宿主逐块 try/catch，记录 `lazy chunk failed`。

详见 [lazy-build-pipeline.md](lazy-build-pipeline.md)。

## 启动

cadroid 优先通过反射查找 `com.xero.ca.aar.CaAarStartup`：

- 找到：委托 CA 的 Java 接口执行 `stdlib → core → lazy` 调度。
- 找不到：回退到默认 JS 启动路径。

接口契约见 [aar-startup-interface.md](aar-startup-interface.md)。

## 测试

```bash
npm test
npm run device:test -- idlist
npm run device:suite -- --no-build
npm run device:probe
```

真机脚本已迁到 Node，不再依赖 bash/unzip/grep。

## 已知边界

- Rhino 1.9.2 走解释模式；ClassCompiler/dex 失败原因见 [dex-failure-report.md](dex-failure-report.md)。
- 启动壳使用 Kotlin 字符串 + `Function` 执行，不能改回 `js()` 内联（webpack/Terser 会改名）。
- release 压缩关闭 terser 的 `compress`/`mangle`，避免正则字面量被截断。
- `config/`、`data/` 保持根目录，供构建、AAR、APK 共用。
