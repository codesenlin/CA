# CA AAR 可选启动接口与 buildJs 单/多文件

本文记录两件配套能力：

1. AAR 的 `classes.jar` 里带一个**可选**的 Java 启动调度接口（`com.xero.ca.aar.CaAarStartup`），
   cadroid 用反射检测并委托；没有该接口（或委托失败）时保持原来的 JS 启动路径。
2. `buildJs` 支持 `--multi`（默认，多文件，APK/AAR 的启动路径）和 `--single`
   （自包含单文件，仅源码/调试用）。

约束：不新增 Gradle 依赖、接口自包含（AAR 不引用 cadroid/Rhino/引擎类）、
默认启动路径永远是**多文件**。

---

## 1. 接口契约

AAR 源码在 `aar/src/main/java/com/xero/ca/aar/`，由 `buildAar` 用
`javac --release 8 -classpath <android.jar>` 编译进 `classes.jar`。

```java
package com.xero.ca.aar;

public final class CaAarStartup {
    public static final String VERSION = "1";
    public static final String CLASS_NAME = "com.xero.ca.aar.CaAarStartup";
    public static final String MANIFEST_ASSET = "script.manifest.json";
    public static final String DEFAULT_CORE_ASSET = "script.cjs";

    public interface Host {
        void executeAsset(String asset) throws Exception;   // stdlib / core
        void loadLazy(String asset) throws Exception;       // 单个 lazy chunk
        void onDone(int lazyLoaded);                        // loadLazy 结束
        void onError(String stage, Throwable error);        // 单块 lazy 失败（非致命）
    }

    public static CaAarStartup create(android.content.Context context, Host host);
    public void start() throws Exception;   // 读 manifest；请求 Host 执行 stdlib（若有）→ core
    public int loadLazy();                  // 按 manifest.lazy 顺序逐块请求 Host，返回成功块数
    public String getCoreAsset();
    public String getStdlibAsset();         // 无共享 stdlib 时为 null
    public String[] getLazyAssets();
    public int getLazyCount();
}
```

调度语义：

- **顺序单一来源是 `assets/script.manifest.json`**（`core` / `stdlib` / `lazy`）。
  manifest 缺失或损坏时按 `core=script.cjs`、无 stdlib、无 lazy 处理。
- `start()` 只发出「执行 stdlib、执行 core」两个请求，**不直接接触 Rhino**；真正的
  编译/执行时机由 Host 决定（cadroid 的 core 仍是「先编译、再由 StartCommand 执行」，
  时序与原路径一致）。
- `loadLazy()` 逐块调用 `host.loadLazy(asset)`：单块失败只回调 `onError(stage, error)`
  并继续下一块，最后回调一次 `onDone(ok)`。**按需逐块调度，不要求一次性全载**；
  JS 侧 `onModulesReady()` 之后才调用。
- `start()` 里宿主抛出的异常原样向外抛，宿主据此回退默认路径；`loadLazy()` 自己不抛
  （反射/线程类错误除外）。
- 幂等：`start()` / `loadLazy()` 重复调用是空操作（`loadLazy()` 第二次返回 0）。

自包含：只用 `android.content.Context` / `AssetManager` / `org.json`，不 import
cadroid、Rhino 或脚本引擎的任何类。`VERSION` 用于日志排查 AAR/壳版本不匹配。

### consumer 保护规则

两个类只被反射引用，消费方（R8）会当不可达代码删掉。AAR 根部带 `proguard.txt`
（来自 `aar/proguard.txt`，通过 AAR 的 consumer rules 生效）：

```text
-keep class com.xero.ca.aar.CaAarStartup { public *; }
-keep interface com.xero.ca.aar.CaAarStartup$Host { *; }
-keep class com.xero.ca.aar.CaAarStartup$* { *; }
```

如果某个消费方工具链不应用 AAR consumer rules（例如把 AAR 拆开手工 dex），
需要自己保留这两个类，否则反射检测会失败并回退默认路径（不崩，但拿不到委托）。

---

## 2. cadroid 的反射适配

`app/src/main/java/com/xero/ca/CaAarStartupBridge.kt`：

- `Class.forName("com.xero.ca.aar.CaAarStartup", false, appClassLoader)`；
  找不到 → 记日志、返回 null。
- `Class.forName("com.xero.ca.aar.CaAarStartup$Host")`，用 `Proxy.newProxyInstance`
  实现 Host；回调映射：
  - `executeAsset(asset)` → `ScriptManager.executeStartupAsset`（stdlib 直接编译执行；
    core 只编译到 `compiledScript`，执行仍交给 StartCommand）
  - `loadLazy(asset)` → `ScriptManager.executeAdditionalScript`
  - `onDone(n)` / `onError(stage, t)` → 写 `Script` 日志
- `create(Context, Host)` / `start()` / `loadLazy()` 反射调用；`InvocationTargetException`
  会被拆包，让 ScriptManager 拿到根因。

`ScriptManager` 的两个接入点：

| 阶段 | 有接口（委托） | 无接口 / 委托失败（默认） |
| --- | --- | --- |
| `PrepareCommand.prepareOnCurrentThread` | `prepareWithAarStartup()`：`CaAarStartup.create` → `start()`，由接口按 stdlib→core 请求 | `getCompiledScript()`：先 `loadSharedStdlib`，再读 core 编译 |
| `onModulesReady`（JS 初始化完成） | `bridge.loadLazy()`：接口按 manifest 逐块回调 | 原样 `manifest.lazy.forEach { executeAdditionalScript }` |

回退条件（都会打 `W/Script` 日志并落到默认路径）：

- AAR 不存在 / Host 接口类缺失 / 方法签名不匹配；
- `start()` 抛异常（例如 core asset 缺失、宿主执行失败）；
- `loadLazy()` 抛异常（反射层错误；单块失败本身不会触发回退）。

两个例外**永远走默认路径**：`createDebuggable()`（调试源是本地文件，不是 assets）
与 hotfix 的 core 来源。`loadSharedStdlib` 对同一 asset 幂等，避免「委托执行过 stdlib、
回退后又执行一次」的重复求值。

真机日志标记（`logcat -s Script`）：

```text
I Script  : CA AAR 启动接口可用（com.xero.ca.aar.CaAarStartup），委托调度
I Script  : CA AAR 启动接口接管启动调度（core=script.cjs, lazy=24, Nms）
I Script  : CA AAR lazy 调度完成: 24/24
# 无接口时：
I Script  : CA AAR 启动接口未提供（com.xero.ca.aar.CaAarStartup），使用默认 JS 启动
I Script  : lazy chunk loaded: split/intellisense-core.js   （默认路径逐块）
```

---

## 3. buildJs：`--multi`（默认）与 `--single`

```bash
node ./cabuildtools/main.mjs buildJs            # 默认，等价 --multi
node ./cabuildtools/main.mjs buildJs --multi
node ./cabuildtools/main.mjs buildJs --single
```

### `--multi`（默认、APK/AAR 的启动路径）

产物沿用原布局：

```text
build/outputs/js/script.cjs
build/outputs/js/script-stdlib.js
build/outputs/js/script.manifest.json
build/outputs/js/split/*.js
```

- 与 `npm run build`（AAR）和 APK 内的启动链完全一致：stdlib → core →
  `onModulesReady` 之后按 manifest 逐块加载。
- 会同步一份到 cadroid 的 `app/src/main/assets`（历史行为，方便真机调试）。
- 每个可调度 chunk 的目标上限是 **64 KiB**（见第 4 节）。

### `--single`（自包含单文件，仅源码/调试输出）

产物：`build/outputs/js/single/script.single.js`（一个文件）。

自包含范围：

| 内容 | 处理 |
| --- | --- |
| 共享 Kotlin stdlib | 内联（宿主已定义 `globalThis['kotlin-kotlin-stdlib']` 时跳过，不重复求值） |
| 主脚本 `script.cjs` | 内联（原样嵌入一个函数作用域，`this` 显式绑定为全局） |
| manifest | 内嵌成 `CaSingle.manifest` 元信息（不再需要单独的 `script.manifest.json`） |
| 24 个 lazy chunk | 全部内联为 `CaSingleLazy` 注册表，按 manifest 顺序执行 |
| lazy 触发时机 | 包裹 `Loader.load`：安装回调（即 `onModulesReady` 之后）结束立即逐块执行；不需要 `assets/split` |

所以单文件**必然 > 64 KiB**（当前约 3 MB），这是允许的：它只作为源码分发/调试/审阅
产物，**不是**默认启动路径。该模式不写 cadroid assets，避免误覆盖多文件启动资源；
APK/AAR 与 `shellBuildDebug/shellBuildRelease` 全部仍用多文件。

实现细节（`cabuildtools/tasks/build/buildJs.mjs`）：

- 单文件模式在 `assembleSource` 的产物的唯一启动标记
  `CaKotlinBootstrap.start();` 前插入 `CaSingle.install();`，用 `Loader.load` 包裹
  拿到「安装回调结束」的时机。标记出现次数不为 1 时构建**直接失败**（提示同步更新
  单文件适配），避免产物悄悄退化成「lazy 不执行」。
- chunk 以内嵌**源码字符串**的形式保存，执行时用 Rhino 的
  `org.mozilla.javascript.Context.getCurrentContext().compileString(...).exec(...)`
  按「独立脚本」逐个编译执行 —— 与多文件模式下宿主的 `executeAdditionalScript`
  语义一致（直接内嵌成函数会改变 Rhino 的作用域/严格模式行为）。
- **严格模式兼容 shim**：cadroid 原生懒加载路径是「prepare 线程创建的 Rhino
  Context，在 Loader 线程执行 chunk」，当前实现里严格模式不生效（idlist chunk 因此
  能静默忽略对 `LockClasses` 锁定的 `CA.showDonateDialog` 的赋值、继续安装其余 API）。
  单文件在 Loader 线程按标准语义执行 chunk 时严格模式会真正抛错，idlist 会中断，
  所以单文件模式在嵌入 chunk 时去掉 UMD 工厂的 `'use strict';` 指令，让产物与默认
  启动路径行为一致。这是**单文件专用** shim，不参与 APK/AAR 构建；若将来宿主懒加载
  改为严格语义，应去掉 shim 并修正 idlist 对锁定属性的赋值。
- chunk 执行成功/失败日志 `lazy chunk loaded: split/<name>.js (single)` /
  `lazy chunk failed: ... (single)`（失败带 stack）与宿主侧格式兼容，便于用同一套
  真机脚本核对。

---

## 4. 64 KiB 逐块检查（为未来 Rhino dex 预编译）

未来要把 lazy chunk 预编译成 dex（见 [lazy-build-pipeline.md](lazy-build-pipeline.md)），
每个 chunk 必须能放进 Rhino ClassCompiler 的 64 KiB 常量池上限。构建期检查实现：
`cabuildtools/tasks/build/checkLazySize.mjs`。

- `buildAar` 与 `buildJs`（两种模式）结束时都会打印逐块大小表、最大块、超限/缺失列表；
- 独立检查（超限返回码 1，可当门禁）：

```bash
node ./cabuildtools/tasks/build/checkLazySize.mjs
```

当前 24 块全部 <= 65,535 B（最大 `batch-builder` 59,901 B）。超过时构建仍可完成
（避免暂时阻塞发布），但会打 `WARN lazy chunk 超过 64 KiB（需再切块…）`；
独立命令会失败。

---

## 5. 真机验证两条路径

前提：设备在线（`adb devices`），CA 已能生成 AAR 与 debug APK。

```bash
# 1) 有接口：把 AAR 作为可选依赖交给 cadroid（不新增 gradle 依赖）
#    在用户级 ~/.gradle/gradle.properties 临时加一行（AAR 路径用绝对路径）：
#      ca.aar=/home/forest/StudioProjects/CA/build/outputs/aar/CA-debug.aar
#    （不想留任何机器级痕迹也可以放在 cadroid/gradle.properties，验证完删掉。）
cd /home/forest/StudioProjects/CA
scripts/device-lazy-suite.sh            # 构建 + 真机冷启动 + 24 块逐块断言

# 2) 无接口：删掉上面那行（cadroid 的 app/libs/ 也没有 CA.aar），再跑一次
scripts/device-lazy-suite.sh

# 3) 单文件冒烟（可选，不是启动路径）：
node ./cabuildtools/main.mjs buildJs --single
# 用临时 debug 覆盖层：app/src/debug/assets/script.single.js + manifest
#   {"core":"script.single.js","stdlib":"script-stdlib.js","lazy":[]}
# 注意 cadroid 的 assets 脚本要求明文头 `//CA-PLAIN-1\n`（ScriptFileStream 的
# 明文标记；没有它会被当成签名/GZIP 包，报 "Not in GZIP format"），复制时补上：
#   { printf '//CA-PLAIN-1\n'; cat build/outputs/js/single/script.single.js; } \
#     > ../cadroid/app/src/debug/assets/script.single.js
# 冷启动后 logcat 里应出现 24 条 "lazy chunk loaded: split/<name>.js (single)"
# 与 "single bundle lazy chunks: 24/24 inline"；跑完删除 app/src/debug/assets 下的
# 两个覆盖文件。
```

判定：两条主路径都必须看到 24 块 `lazy chunk loaded`、无 `lazy chunk failed`、
无 `FATAL EXCEPTION`；有接口时额外看到 `CA AAR ... 委托调度 / lazy 调度完成: 24/24`，
无接口时看到 `CA AAR 启动接口未提供 ... 使用默认 JS 启动`。

---

## 6. 风险与限制

1. **R8 keep 依赖 AAR consumer rules**：若消费方不应用 `proguard.txt`，入口类会被
   收敛，反射失败 → 回退默认路径（功能不坏的降级）。真机上用默认 R8 debug 包验证过。
2. **AAR 自带 assets 与消费方 assets 同名冲突**：AAR 里也有
   `assets/script.cjs / split / manifest`，消费方若同时自己放 CA 资产，合并时可能
   出现重复文件/覆盖。CA 包里 AAR 是给「只消费 AAR」的场景；cadroid 自己用源码路径
   构建时不带 AAR。本仓库真机验证时 AAR 只作为可选依赖注入。
3. **单文件模式依赖启动标记**：`assembleSource` 改掉末尾的
   `CaKotlinBootstrap.start();` 会让 `buildJs --single` 直接失败（设计如此，避免
   静默生成 lazy 不执行的文件）。同时单文件不是默认启动路径，不会被 APK/AAR 选用。
4. **接口版本**：`VERSION = "1"`。cadroid 只认识 `create/start/loadLazy` 与
   `executeAsset/loadLazy/onDone/onError`；接口方法改名/增删需要同步两侧并更新
   `proguard.txt`。未知 Host 回调在代理里只记日志、不崩。
5. **委托只覆盖启动调度**：引擎初始化、脚本线程、UI/广告时序、debugFile/hotfix 仍由
   cadroid 负责；接口不依赖 Rhino 类型，也不接管这些。
6. **64 KiB 是构建侧目标**：core 与共享 stdlib 本身远大于 64 KiB，未来 dex 化只针对
   逐块 lazy；单文件 bundle 允许超过（非启动路径）。
7. **AAR 里的 `libs/*.jar`**：仍是 dex 路径的输入，不自动注册 Java API；接口类只在
   `classes.jar` 里。
