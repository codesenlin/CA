# CA lazy UMD 构建流水线

`scripts/build-lazy-umd.mjs` 把 CA 的**一个** Kotlin/JS 源文件或目录单独编成 lazy UMD
chunk：只带业务代码，引用宿主已经加载好的共享 Kotlin stdlib，并可选择用 Rhino
ClassCompiler 再打一个 jar。它不改仓库里的任何 Gradle 文件，也不做 git 操作。

```text
源码 .kt（已去掉 ca.kotlin.core 依赖）
  -> work/ 下临时 Kotlin/JS 工程
  -> jsProductionExecutableCompileSync
  -> <name>.js（UMD，共享 stdlib）
  -> 体积测量 / 共享 stdlib 校验 / Node 运行自检
  -> 可选 Rhino ClassCompiler -> <name>.jar（class 数 + 体积）
```

## 产物契约

产物是 Kotlin/JS 的 UMD，浏览器分支：

```js
define(['exports', './kotlin-kotlin-stdlib.js'], factory);          // AMD
factory(module.exports, require('./kotlin-kotlin-stdlib.js'));     // CommonJS
globalThis['<name>'] = factory(..., globalThis['kotlin-kotlin-stdlib']); // browser
```

也就是说：

- **加载前**必须已经存在 `globalThis['kotlin-kotlin-stdlib']`。cadroid 的
  `ScriptManager.loadSharedStdlib()` 会用 fake module 把 `script-stdlib.js` 载入并挂到
  这个全局名上；
- chunk 自己**不带** stdlib、不带 core；
- UMD 末尾会立刻执行 `main()`，即调用 `--install` 指定的安装函数（或 `--main` 表达式）；
- `--name` 同时决定模块名和全局 key（如 `lazy-idlist`）。

## 用法

```bash
# CAIdList：安装函数 installCaIdList(js("CA"))，并顺带生成 jar
node scripts/build-lazy-umd.mjs \
  --source src/jsMain/kotlin/ca/kotlin/ca/CAIdList.kt \
  --install installCaIdList \
  --name lazy-idlist \
  --jar

# favorite
node scripts/build-lazy-umd.mjs \
  --source src/jsMain/kotlin/ca/kotlin/ca/CAFavorite.kt --install installCaFavorite --name lazy-favorite

# 目录（递归收集 .kt，保留相对路径）
node scripts/build-lazy-umd.mjs \
  --source src/jsMain/kotlin/ca/kotlin/ca/favorite --install installCaFavorite --name lazy-favorite

# 自定义入口：直接插入 main 体（需要写 FQN，脚本不会自动 import）
node scripts/build-lazy-umd.mjs \
  --source src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt \
  --main 'js("CA").Assist = ca.kotlin.ca.buildCaAssistModule()' \
  --name lazy-assist
```

### 参数

| 参数 | 说明 |
| --- | --- |
| `--source <file\|dir>` | 必填。`.kt` 文件，或包含 `.kt` 的目录（跳过 build/.gradle/node_modules 等） |
| `--install <fn>` | 入口安装函数；生成 `<fn>(js("CA"))`。可以传简单名（自动找包）或 FQN |
| `--main <expr>` | 与 `--install` 二选一。表达式/语句原样插进 `fun main()` |
| `--call-arg <expr>` | `--install` 的实参，默认 `js("CA")` |
| `--name <name>` | 模块名/产物名。默认 `lazy-` + 文件名（去掉 `CA` 前缀、`Module` 后缀、全小写），如 `lazy-idlist` |
| `--out <dir>` | 输出根目录，默认 `build/lazy-umd` |
| `--jar` | 用 Rhino ClassCompiler 生成 `<name>.jar` |
| `--jar-main-class <fqcn>` | jar 里脚本主类名，默认 `ca.generated.<PascalName>Main` |
| `--shim <a,b>` | 额外宿主全局 shim（默认 `android,MapScript,com`） |
| `--clean` | 删除旧 work 目录后全量构建 |
| `--shared-stdlib <p>` | 共享 stdlib 路径（默认 `build/ca-kotlin/js/packages/ca-kotlin/kotlin/kotlin-kotlin-stdlib.js`） |
| `--no-stdlib-remap` | 不按符号名重映射 `$_.$_$` 索引（见下文，**不推荐**） |
| `--no-verify` | 跳过 Node 运行自检 |
| `--rhino-jar <p>` | 指定 rhino jar（也可用 `RHINO_JAR`），默认在 `~/.gradle/caches` 里找 |
| `--node-modules <p>` | node_modules 缓存，默认 `build/ca-kotlin/js/node_modules` |
| `--verbose` | 打印 Gradle 完整输出 |

退出码：`0` 成功；`1` 构建/环境失败；`2` 参数错误。

### 输出结构

```text
build/lazy-umd/<name>/
  <name>.js          # 交付给 cadroid assets 的 UMD
  <name>.jar         # 仅 --jar
  work/              # 临时 Gradle 工程（可 --clean 清掉）
    settings.gradle.kts
    build.gradle.kts
    src/             # 源码副本 + __LazyEntry.kt + __LazyHostShims.kt
    build/           # 构建产物；lazy 工作区在 build/split，node_modules 复用 build/ca-kotlin/js
    .rhino/          # RhinoJar.java/.class
```

## 流程细节

### 1. 源码准备

- 文件或目录整体**复制**到 `work/src`，保留相对路径（目录模式）；
- 剥掉 `import ca.kotlin.core.*`（历史迁移残留），终端会打印 `strip ...`；
- 显式 `import ca.kotlin.core.X` 视为硬依赖，直接报错——lazy chunk 不能链接 core；
- 内容没变的文件不会重写，便于 Gradle 增量。

### 2. 宿主 shim

CA 的 Rhino 宿主提供 `android` / `MapScript` / `com` 等全局。lazy 源码不能从
core 拿它们，脚本会按包生成：

```kotlin
package ca.kotlin.ca

val android: dynamic = js("android")
val MapScript: dynamic = js("MapScript")
val com: dynamic = js("com")
```

只有「本包代码里真的引用了该名字、且本包没有声明同名声明的」才会生成，避免和
源码自带的 shim 冲突。其它宿主全局（`activity`、`Packages`…）用 `--shim` 补。

### 3. 临时 Gradle 工程

```kotlin
plugins { kotlin("multiplatform") version "2.4.21" }
kotlin {
    js(IR) { browser(); binaries.executable() }
    sourceSets { getByName("jsMain") { kotlin.setSrcDirs(listOf("src")) } }
}
tasks.matching { it.name == "kotlinNpmInstall" }.configureEach { enabled = false }
```

- 只跑 `jsProductionExecutableCompileSync`，不跑 webpack / npm install；
- `work/build/js/node_modules` 软链到 `build/ca-kotlin/js/node_modules`。缓存不存在时
  在开跑前直接报错，并提示先跑主构建 或传 `--node-modules`；
- 首次构建约 2–4 分钟（Gradle 配置 + Kotlin 编译）；源码不变时增量 10 秒–2 分钟，
  取决于 Gradle daemon / Kotlin daemon / 配置缓存是否热。

### 4. 共享 stdlib 索引重映射（关键）

Kotlin/JS 给模块导出编号（`$_.$_$` 的 `a/b/c…`）是按**本程序 DCE 后**的导出表来的。
单包编译出来的 `kotlin-kotlin-stdlib.js` 和 CA 主构建产出的共享 stdlib 编号并不一致：

```text
本包 stdlib：$_$.a = Unit_instance, $_$.b = hashCode_0
共享 stdlib：$_$.a = VOID, $_$.b = Char init, $_$.c = Unit_instance, …, $_$.k = hashCode_0
```

如果直接拿本包 chunk 去配共享 stdlib，`Unit_instance` 会变成 `undefined`、`hashCode`
会变成 Char 构造器——**不报错，但静默错绑**。idlist 之前真机“通过”有偶然性（Unit
返回值本身无害，Char 构造器在 JS 里又恰好近似恒等），换一个模块就可能坏。

脚本的做法：

1. 从本包 `kotlin-kotlin-stdlib.js` 解析 `idx -> 符号名`；
2. 从共享 stdlib 解析 `符号名 -> idx`；
3. 把 chunk 里每个 `kotlin_kotlin.$_$.<idx>` 重写成共享 stdlib 的 idx；
4. 若共享 stdlib 根本没导出某个符号（core 的 DCE 把它裁掉了），**构建失败**并列出缺的
   符号——这种 chunk 不能进 dex，需要让 core 侧也用到这些符号，或重新生成全量
   stdlib。`--no-stdlib-remap` 只用于调试，不要交付。

同时会检查 UMD 依赖表：只允许 `./kotlin-kotlin-stdlib.js`。如果产物还依赖
`kotlin_org_jetbrains_kotlin_kotlin_dom_api_compat.js` 等，构建失败——设备端只加载了
一个共享 stdlib。

### 5. 体积、自检、jar

- 输出 JS 体积；`> 64 KiB` 打印警告（archive/shared-runtime-plan.md 的 jar/dex 工程上限）。
- 整批 24 块的大小由 `tools/tasks/build/checkLazySize.mjs` 统一检查：
  `buildAar` / `buildJs`（multi/single）结束时会打印逐块大小、最大块、超限与缺失；
  独立运行 `node ./tools/tasks/build/checkLazySize.mjs` 在超限时返回码 1，
  适合当发布门禁。当前全部 <= 65,535 B（最大 batch-builder 59,901 B）。
- Node 自检：按 native 的顺序（先 fake module 载入共享 stdlib，再在没有
  `define`/`exports` 的全局里执行 chunk），用全通配 Proxy 模拟宿主。成功时打印
  `CA 上安装 N 个成员`。**这只是本地冒烟，不能代替真机。**
- `--jar`：在本机找 `rhino-1.9.2.jar`（`~/.gradle/caches/.../org.mozilla/rhino/`），
  用 `javac` 编译内置的 `RhinoJar.java`，再 `java ... RhinoJar <js> <jar> <mainClass>`
  调 `ClassCompiler`（ES6、optimizationLevel=9）。输出 class 数、jar 体积。
  `RhinoJar` 的 main class 是 `ca.generated.<PascalName>Main`。

### 6. dex 产物（`buildDex`，PoC）

`buildDex` 把 jar-backed chunk 的 jar 转成 dex，供 startup core/dex 方向验证：

```bash
node ./tools/main.mjs buildDex agreement   # 单块
node ./tools/main.mjs buildDex             # 全部 jar-backed chunk（24 块里除 JS-only）
```

- 输出 `build/outputs/dex/<chunk>.dex` + `dex.manifest.json`（mainClass、
  `<mainClass>Main`、大小、sha256、class 数、入口契约）。
- 默认 `d8 --min-api 26`：Rhino 1.9.2 的生成类用 invoke-custom 实现属性/变量访问，
  D8 在 min-api < 26 时会把它们替换成运行时 throw（`Instruction is unrepresentable
  in DEX V35: invoke-dynamic`），只能用于对比。
- 入口不是静态 `exec`：`<mainClass>Main` 的静态初始化会构建 `<mainClass>._descriptors`，
  再 `new JSScript(descriptors[0], null)` 后调 `exec(Context, Scriptable)`。
- 2026-12-12 真机 PoC 结论：**Rhino 1.9.2 编译模式在 Android 上缺 `jdk.dynalink`，
  exec 失败**；详见 [startup-dex-plan.md](archive/startup-dex-plan.md) §十四。
  `buildDex` 仅作为构建侧产物保留。

## 已验证（2026-12-08）

```bash
node scripts/build-lazy-umd.mjs --source src/jsMain/kotlin/ca/kotlin/ca/CAIdList.kt \
  --install installCaIdList --name lazy-idlist --jar
```

```text
source      src/jsMain/kotlin/ca/kotlin/ca/CAIdList.kt
strip       import ca.kotlin.core.* ← src/jsMain/kotlin/ca/kotlin/ca/CAIdList.kt (1 处)
shim        android, MapScript, com
gradle      OK（首次 219.7s）
stdlib      build/ca-kotlin/js/packages/ca-kotlin/kotlin/kotlin-kotlin-stdlib.js · 2 个导入，重映射 a→c, b→k
UMD         build/lazy-umd/lazy-idlist/lazy-idlist.js
size        59148 bytes (57.8 KiB) ✓ ≤ 64 KiB
runtime     OK（CA 上安装 16 个成员）
jar         build/lazy-umd/lazy-idlist/lazy-idlist.jar
classes     306（245.0 KiB）
```

- `lazy-idlist.js` 59,148 B；`lazy-idlist.jar` 250,901 B / 306 class；
- 与旧 PoC 的 59,110 B 差 38 B，来自生成的入口/shim 文件名（不影响加载）；
- 增量情形：源码不变、同一 work 目录时 Gradle 实测 6.6s–91.9s（取决于 daemon 与
  配置缓存状态）；默认名（不传 `--name`）也会得到 `lazy-idlist`，复用同一个 work 目录。

### 轻量冒烟

```bash
# 目录模式 + 自动找包：/tmp/lazy-umd-smoke/src（1 个 .kt，installSmoke）
node scripts/build-lazy-umd.mjs --source /tmp/lazy-umd-smoke/src \
  --install installSmoke --name lazy-smoke --out /tmp/lazy-umd-smoke/out
# -> 1154 bytes，stdlib 0 个导入（纯业务代码不依赖 stdlib），runtime 安装 2 个成员

# --main 模式
node scripts/build-lazy-umd.mjs --source /tmp/lazy-umd-smoke/src \
  --main 'ca.kotlin.smoke.installSmoke(js("CA"))' --name lazy-smoke --out /tmp/lazy-umd-smoke/out
# -> runtime OK
```

## 已知限制

1. **源码必须 lazy-clean**：不能依赖 `ca.kotlin.core`（通配 import 自动剥，显式 import
   报错，用到 core 函数会编译失败并在错误里列出未解析符号）。
2. shim 默认只有 `android` / `MapScript` / `com`；其它宿主全局要 `--shim`。脚本不会猜测
   宿主 API 的形状，只声明 `dynamic`。
3. 共享 stdlib 是按 core 程序的 DCE 结果；缺符号时构建失败，不是脚本能单方面补的。
4. 64 KiB 是 jar/dex 路线的工作上限。超了仍可生成 UMD（和 jar），但不能直接进 dex，
   需要继续拆（例如 settings 148 KB）。
5. `--main` 是原样插入 main 体，不自动 import；跨包函数要写 FQN。
6. 运行自检用全通配 Proxy 模拟宿主，只能证明「UMD 能加载、main 能执行、install 会挂成员」，
   真实 UI/文件/线程行为仍需真机验证。
7. 产物不会自动拷到 cadroid，也不会改 `script.manifest.json`；照旧手动复制并登记。
8. 脚本不修改仓库 Gradle 文件、不执行 git commit；`build/lazy-umd/` 在 `.gitignore` 的
   `/build/` 下。
9. 需要 JDK（`javac`/`java`）和 Gradle 缓存里的 rhino jar 才能 `--jar`；缺工具时给出明确
   报错。Rhino 优化模式对极端语法/超大方法可能失败（单方法 64K 常量限制）。
10. `--name` 会规范化为小写字母/数字/`-`/`_`；改名字会生成新的 work 目录（重新编译）。

## 和现有文档的关系

- `archive/shared-runtime-plan.md` 里记录的「idlist lazy 59.1 KB / 306 class」现在可以用
  一条命令复现；该文档没有提到共享 stdlib 的导出表编号差异，本流水线补上了重映射。
- 真机加载链路不变：core 先加载 `script-stdlib.js` → chunk 进
  `script.manifest.json` 的 `lazy` 数组 → `onModulesReady()` 里逐个执行。
  可选路径（AAR 的 `CaAarStartup` 接口委托、`buildJs --single` 自包含单文件）
  见 [aar-startup-interface.md](aar-startup-interface.md)。
