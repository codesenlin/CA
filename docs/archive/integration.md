# Assist / Settings lazy 集成记录（task-7）

把已经拆好的 assist ×4、settings ×7 真正接进 CA 启动与 cadroid 的 manifest：主包只留
stub，11 个 chunk 由 `script.manifest.json` 的 `lazy` 顺序加载；真机冷启动 + 设置页验证通过。

## 0. 结果速览

| 项目 | 结果 |

> **2026-12-12 更新**：manifest 已扩到 **24 块**（`intellisense` 拆成 core/param/ui，见第 10 节；`library` 的 UI 拆成 menus/man/views 三块，manager 与 Icon/Features 留在主包，见第 11 节）。`favorite` 拆成 `favorite-core`（51.5 KiB）与 `favorite-fav`（34.6 KiB），均带 jar；`idlist` 59.4 KiB + jar；`agreement` 37.3 KiB + jar；`batch`（105.5 KiB，原先只能 JS lazy）已拆成 `batch-core`（31.6 KiB）/ `batch-pattern`（44.2 KiB）/ `batch-builder`（58.5 KiB），三块均带 jar，详见第 8 节。
> 以下 11 块段落是上一轮记录，块数以 `tools/lib/lazyAssets.mjs` 为准。
> |---|---|
> | `src/jsMain/kotlin/ca/kotlin/ca/CA.kt` | Assist / Settings 改为稳定 stub；启动装配不再引用 `buildCaAssistModule` / `installCaSettings` |
> | 主包 DCE | `ca-kotlin.cjs` 1,815,368 → **1,667,942 B（−147,426 B，−8.1%）**；`script.cjs` 3,850,930 → **3,636,731 B（−214,199 B，−5.6%）** |
> | 11 个 lazy asset | 全部重建，UMD 24,360–42,543 B（合计 347,527 B），jar 全部通过（1.63 MB，127–241 class） |
> | manifest | 主资源 `assets/script.manifest.json` 的 `lazy` 固定 11 项，顺序 assist-core → … → settings-paste |
> | 真机 | PERM10 / Android 14 冷启动：`Script Compiled in 6030ms`，11/11 `lazy chunk loaded`，0 failed；设置根页 + 关于页打开正常 |
> | 缺块降级 | 真机去掉 `settings-about`：设置仍可打开、关于页空、日志 `settings page chunk not loaded: about`，不崩 |
> | APK | 21,445,797 → **20,757,542 B（−688,255 B，−3.2%）**（clean package 后测量） |

> **2026-12-13 更新**：三支真机脚本已从 POSIX sh 迁到 Node ESM（`scripts/device-lazy-test.mjs`、
> `scripts/device-lazy-suite.mjs`、`scripts/device-lazy-probe.mjs`）。adb 走 `spawnSync` 参数数组，
> APK 用 `fs` 直接读 zip 中央目录，logcat / grep / awk / sed 都在内存里处理，不再依赖
> bash、unzip、grep、timeout；参数、退出码（0/1/2/3）、日志与目录约定保持不变，
> 另外可以用 `npm run device:test|suite|probe -- …` 调用。

## 1. 改动清单

| 文件 | 改动 |
|---|---|
| `src/jsMain/kotlin/ca/kotlin/ca/CA.kt` | 新增 `buildCaAssistStub()`（19 个成员的空壳）与 `installCaSettingsStub()`（15 个 CA 级设置 API 占位）；`installCaStartup` 先挂 stub；`installCaLazy` 删掉 `installCaSettings(api)`。不再引用 assist/settings 两个包的实现 |
| `tools/lib/lazyAssets.mjs` | **新增**。`LAZY_CHUNKS` 为 manifest 顺序的唯一来源；`syncLazyAssets()` 把 `split/<name>/<name>.js` 复制到 cadroid 的 `app/src/main/assets/split/`，并写 `script.manifest.json` |
| `tools/tasks/shell/shellWriteScript.mjs` | 写完 `script.cjs` / stdlib 后调用 `syncLazyAssets()`；缺块只告警，manifest 仍按完整顺序登记 |
| `scripts/build-lazy-all.mjs` | **新增**。按 manifest 顺序构建 11 块（assist 走 `build-lazy-umd.mjs`，settings 走 `build-settings-lazy.mjs --smoke`），逐块验收 UMD ≤ 64 KiB / jar 非空，然后同步资产 |
| `scripts/device-lazy-suite.mjs` | **新增**。11 块真机冒烟：校验 APK manifest 与 assets、安装、冷启动、等待 11 条 `lazy chunk loaded`、抓日志与截图；会先把残留的 debug manifest 改名，避免覆盖主 manifest |
| `split/` | 11 个交付副本（`*.js` / `*.jar`；仍被 `split/.gitignore` 忽略，不提交） |
| `docs/integration.md` | 本文 |

未改：`src/jsMain/kotlin/ca/kotlin/ca/assist/`、`src/jsMain/kotlin/ca/kotlin/ca/settings/`（一行没动）、`src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt`、
`src/jsMain/kotlin/ca/kotlin/ca/CASettings.kt`（变成死代码，未删除）、cadroid 的 gradle 文件。没有 git commit。

### stub 的边界

- **Assist**：`assist-core` 的 `installCaAssistCore(ca)` 会整体替换 `CA.Assist`；stub 只保证
  chunk 缺失/失败时 `active`、`show()`、`hide()`、`editParamJSON()` 等入口不抛异常。
- **Settings**：settings-core 的 `installCaSettingsCore(api)` 覆盖 CA 上的 15 个成员；stub 提供
  `showSettings`（toast）、`resetGUI`（no-op）以及 13 个覆盖块成员的占位。
- 页级降级由 settings 现有的 `casSettingsRegistry().pages[name]` 兜底（缺 builder → 空页 + `erp`）。

## 2. 主包体积与 DCE 验证

基线取改前的 21:47 构建产物；改后取最终 `shellBuildDebug`（webpack UP-TO-DATE，产物与改后首次构建一致）。

| 产物 | 改前 | 改后 | 差值 |
|---|---:|---:|---:|
| `build/outputs/kotlin-js/ca-kotlin.cjs` | 1,815,368 | 1,667,942 | −147,426（−8.1%） |
| `cadroid/app/src/main/assets/script.cjs` | 3,850,930 | 3,636,731 | −214,199（−5.6%） |
| `build/outputs/debugApk/app-debug.apk` | 21,445,797 | 20,757,542 | −688,255（−3.2%） |

DCE 检查（在 `ca-kotlin.cjs` 里搜实现特征串）：

```text
参数编辑器尚未加载   0
设置模块尚未加载     0
installCaSettingsAbout 0
caaUninstalled       0
```

`buildCaAssistModule` / `installCaSettings` 两个门面文件还在源码里，但已没有任何调用点，
webpack production 把 assist/settings 两个包整链路摇掉。`CaSettings` 的 1 次命中是
`installCaSettingsStub` 自身，不是设置注册表。

## 3. 11 个 lazy chunk

重建顺序即 manifest 顺序；每块均通过 Rhino `ClassCompiler`。

| # | chunk | UMD B | jar B | class |
|---:|---|---:|---:|---:|
| 1 | assist-core | 33,858 | 171,691 | 218 |
| 2 | assist-dialog | 32,545 | 171,020 | 218 |
| 3 | assist-geo | 37,133 | 173,952 | 220 |
| 4 | assist-component | 24,360 | 130,697 | 163 |
| 5 | settings-core | 25,289 | 129,446 | 162 |
| 6 | settings-about | 28,968 | 137,122 | 170 |
| 7 | settings-performance | 28,975 | 130,602 | 156 |
| 8 | settings-appearance-intellisense | 42,543 | 205,321 | 241 |
| 9 | settings-userdata-io | 26,226 | 147,318 | 184 |
| 10 | settings-fcs-custom | 32,112 | 150,167 | 185 |
| 11 | settings-paste | 35,518 | 165,936 | 207 |

合计 UMD 347,527 B（339.4 KiB），jar 1.63 MB。settings 的 `--smoke` 跨块冒烟 9 项全部 PASS
（15 个成员、5 个页面注册、arity/self、根页分派、仅 core 降级、缺 about 降级）。

共享 stdlib 本轮从 `760ba9ef…` 变成 `5156c18f…`，因此 **chunk 必须在主包重编之后重建**；
本轮先主构建、再重建 11 块，最后第二次 `shellBuildDebug` 的 webpack 是 UP-TO-DATE
（`ca-kotlin.cjs` hash 44ee612b…、stdlib hash 5156c18f… 前后一致），chunk 绑定有效。

## 4. manifest

`cadroid/app/src/main/assets/script.manifest.json`：

```json
{
  "core": "script.cjs",
  "stdlib": "script-stdlib.js",
  "lazy": [
    "split/assist-core.js",
    "split/assist-dialog.js",
    "split/assist-geo.js",
    "split/assist-component.js",
    "split/settings-core.js",
    "split/settings-about.js",
    "split/settings-performance.js",
    "split/settings-appearance-intellisense.js",
    "split/settings-userdata-io.js",
    "split/settings-fcs-custom.js",
    "split/settings-paste.js"
  ]
}
```

顺序约束：assist 必须 core → dialog → geo → component；settings-core 必须最先。
manifest 与 asset 复制都由 `shellWriteScript` 在每次 `shellBuildDebug` 时重写，缺块只告警。

## 5. 真机验证

设备：`adb-7b58edb0-alm03g._adb-tls-connect._tcp`（PERM10 / Android 14，1080×2412）。
APK：`com.xero.ca.debug`，`scripts/device-lazy-suite.mjs`（主 manifest、非 debug 覆盖层）。

冷启动（`build/logs/final-device-cold-start.log`）：

```text
I/Script: shared stdlib loaded: script-stdlib.js
D/Script: Script Compiled in 6030ms
I/Script: lazy chunk loaded: split/assist-core.js
I/Script: lazy chunk loaded: split/assist-dialog.js
I/Script: lazy chunk loaded: split/assist-geo.js
I/Script: lazy chunk loaded: split/assist-component.js
I/Script: lazy chunk loaded: split/settings-core.js
I/Script: lazy chunk loaded: split/settings-about.js
I/Script: lazy chunk loaded: split/settings-performance.js
I/Script: lazy chunk loaded: split/settings-appearance-intellisense.js
I/Script: lazy chunk loaded: split/settings-userdata-io.js
I/Script: lazy chunk loaded: split/settings-fcs-custom.js
I/Script: lazy chunk loaded: split/settings-paste.js
```

loaded=11，failed=0，无 `FATAL EXCEPTION`。随后点悬浮球打开主界面（`/say` 历史页），
CA 菜单 → 设置：根页 5 个 chunk 页面（外观/智能补全/用户数据/性能与兼容性/关于命令助手）
全部出现，进入关于页正常（版本 1.2.20）。截图：

- `build/logs/final-main-ui.png`
- `build/logs/final-settings.png`
- `build/logs/final-settings-about.png`

### 缺块降级（真机）

用 debug 覆盖层把 manifest 改成 10 块（去掉 `settings-about`），其余不变，重装冷启动：

```text
loaded=10（无 settings-about）
E/CA: Error: settings page chunk not loaded: about
```

设置根页仍正常打开；点「关于命令助手」得到空白页（标题栏「关于」在，内容为空），
无崩溃。截图：`build/logs/device-neg-settings.png`、`build/logs/device-neg-about.png`。
测完已删除 debug 覆盖层、重装 11 块的最终 APK。

## 6. 复现

```bash
cd /home/forest/StudioProjects/CA
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64
export ANDROID_HOME=/home/forest/Android/Sdk

# 1) 主构建：产出新 stdlib + 带 stub 的 script.cjs（首次 chunk 可能缺失，只告警）
node ./tools/main.mjs shellBuildDebug

# 2) 构建 11 块（assist 4 + settings 7 + settings 冒烟），并同步到 cadroid assets
node scripts/build-lazy-all.mjs

# 3) 再跑一次主构建：webpack UP-TO-DATE，shellWriteScript 把 11 块和 manifest 打进 APK
node ./tools/main.mjs shellBuildDebug

# 4) 真机 11 块冒烟（--no-build 复用上一步 APK）
scripts/device-lazy-suite.mjs --no-build --serial <设备>
```

注意：`split/` 下的产物被 `.gitignore` 忽略；换机器/清构建后必须先做主构建拿到共享
stdlib，再重建 chunk，顺序反了会出现静默错绑（`docs/lazy-build-pipeline.md` 的已知限制 3/8）。

## 7. 剩余风险 / 缺口

| # | 风险 | 说明 |
|---|---|---|
| R1 | `CAAssistModule.kt` / `CASettings.kt` 还留着 | 已是死代码，DCE 已移除；删除需另开写作用域，本次未动 |
| R2 | assist 的缺块场景只做了加载期验证 | 4 块都成功加载；没有在真机做「去掉 assist-core」的 UI 降级测试（stub 的 show/hide/active 路径只在代码层保证） |
| R3 | 设置根页首次打开后缓存 | 若在 chunk 加载前打开设置（实际不可能，lazy 在 onModulesReady 同步加载），空页会缓存到 `resetGUI` |
| R4 | debug 覆盖层会盖主 manifest | `device-lazy-test.mjs` 会写单块 debug manifest；跑完必须清掉，`device-lazy-suite.mjs` 已自动改名处理 |
| R5 | APK 体积测量受增量缓存影响 | 22:09 的一次 package 得到 21.44 MB，clean asset/package 后为 20.76 MB；本文采用 clean 数值，主包体积以 `ca-kotlin.cjs` 为准 |
| R6 | chunk 与 stdlib 绑定 | 主包任何源码改动都可能改 stdlib 导出表，必须重跑第 2/3 步；本轮已用 hash 对比确认稳定 |
| R7 | `build-lazy-all.mjs` 的 `--sync` 需要 cadroid 可解析 | 依赖 `config/shell.json` 的自动探测；CI 上需设 `CADROID`/目录约定 |

## 8. batch 三块拆分（2026-12-11，manifest 16 → 18 块）

`batch` 原来是单块 JS-only lazy（`split/batch/batch.js` 108,063 B，105.5 KiB）。超过 64 KiB
后 Rhino 的 `ClassCompiler` 会失败：它把整段脚本源当作一个 UTF-8 常量写进 class 的常量池，
而常量池单项上限是 65,535 字节，超了就是 `java.lang.IllegalArgumentException: Too big string`。
所以「能 jar」和「≤64 KiB」是同一条硬线。本轮按 API/依赖把 batch 拆成三块，全部带 jar。

### 8.1 拆分结构

源码仍放在 `src/jsMain/kotlin/ca/kotlin/ca/batch/`，改为「共享层 + 三块各自的部分」：

| 文件 | 内容 | 编进哪块 |
|---|---|---|
| `CABatchCommon.kt` | JS 语义 helper + Android UI helper（原 `CABatchCore.kt` 前半） | 三块各一份 |
| `CABatchCore.kt` | `SpecialTips` / `getTip` | batch-core |
| `CABatchUi.kt` | 参数表（`createParam*`）、变量选择器、`showActions`、默认内容菜单、安装入口 | batch-core |
| `CABatchPattern.kt` | 7 种 `BatchPattern` + `cbBuildBatchPattern` + 安装入口 | batch-pattern |
| `CABatchBuilder.kt` | `showBatchBuilder` / `initBatchBuilder` / 变量与导出实现 + 安装入口 | batch-builder |

`CABatchCommon.kt` 与 settings 的 common 层同构：每块各编一份，不注册到 CA，跨块只通过
CA 上的成员协作；Kotlin/JS 的 DCE 会把本块用不到的 helper 去掉（实测 builder 块 86 个
helper 属性只留下 61 个）。

| chunk | 源码（staging） | UMD | jar | install 入口 | 接管的 API |
|---|---|---:|---:|---|---|
| `batch-core` | Common + Core + Ui | 32,401 B（31.6 KiB） | 178,907 B / 231 class | `installCaBatchCore` | `SpecialTips` `getTip` `createParamTable` `createParamRow` `createParamTextbox` `createVariableSelector` `PluginMenu` `PluginExpression` `showActions` |
| `batch-pattern` | Common + Pattern | 45,287 B（44.2 KiB） | 226,399 B / 289 class | `installCaBatchPattern` | `BatchPattern` |
| `batch-builder` | Common + Builder | 59,901 B（58.5 KiB） | 276,362 B / 345 class | `installCaBatchBuilder` | `showBatchBuilder` |

依赖方向与加载顺序：

```text
Common（各块私有）
  ├── batch-core：SpecialTips / getTip / 参数表 / showActions
  ├── batch-pattern：BatchPattern            ← 先加载
  └── batch-builder：showBatchBuilder        ← 后加载，init 时读 api.BatchPattern
```

- pattern 块不依赖 builder；builder 只在**运行期**（`initBatchBuilder`/`unflatten`）读
  `api.BatchPattern`，编译期三块互不引用。
- `LAZY_CHUNKS` 里固定为 `batch-core → batch-pattern → batch-builder`：保证
  `showBatchBuilder` 出现时 `BatchPattern` 已是真实类型表；三块都排在 `agreement` 之前，
  agreement 继续最后覆盖 `showActions`，与拆分前的覆盖顺序一致。
- 每个 API 只由一块安装（上表互不重叠）；`CA.kt` 的 `installCaBatchStub()` 仍是缺块降级，
  缺哪块就保留哪几个 stub。
- 第一次拆出的 builder 块是 65,900 B，仍超线。把默认内容菜单
  `cbBatchDefaultContent`（4,139 B 源码）挪到 `batch-core`，builder 侧改为
  `self.getDefaultContent` 里惰性读 `api.__batchDefaultContent`，缺 core 时退回空菜单
  （`self.buildMenuView(cbArray())`）。`__batchDefaultContent` 是下划线开头的内部接缝，
  不参与旧 `installCaBatch` 的 11 个公开键。

**总装语义**：三个 installer 按序执行后的 API 集合与拆分前的 `installCaBatch(api)` 等价
（11 个公开键 + 1 个内部接缝）。本地用 Node vm 按 manifest 顺序载入三块 UMD 校验：

```text
PASS 11 个公开键齐全；CA 键数 = 11 + 1（__batchDefaultContent）
PASS 没有跨块重复覆盖
PASS showBatchBuilder / showActions 的 name=self、arity=2 与旧块一致
PASS BatchPattern 7 种类型（expr,geometric,link,list,param,range,synclist）
PASS 默认内容菜单 7 项 + buildMenuView 可执行
```

### 8.2 构建结果

`node scripts/build-lazy-all.mjs --skip-assist --skip-settings --skip-extra`（只重建三块 batch，
再校验并同步 18 块）：

```text
batch-core      32401   31.6 KiB  174.7 KiB  OK
batch-pattern   45287   44.2 KiB  221.1 KiB  OK
batch-builder   59901   58.5 KiB  269.9 KiB  OK
18/18 通过；UMD 合计 670839 B（655.1 KiB）；jar 合计 3.05 MB
sync 18/18 chunk -> cadroid/app/src/main/assets/split
```

- 三块 UMD 合计 137,589 B（134.4 KiB），比旧单块多 29,526 B（+27.3%）——每块各带一份
  common 和各自的 UMD 运行时，换来三块都能 ClassCompiler → jar。
- 最大块 `batch-builder` 58.5 KiB，距 64 KiB 硬线还有 5.5 KiB 余量；以后再加功能先看这块。
- staging 目录由 `build-lazy-all.mjs` 生成：`build/lazy-umd/batch-src/<chunk>/`
  （`CABatchCommon.kt` + 本块文件摊平），不要再对 `src/jsMain/kotlin/ca/kotlin/ca/batch` 整目录直接跑
  `build-lazy-umd.mjs`（会把三块文件和三个 installer 一起编进来）。

### 8.3 主构建

```bash
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64
export ANDROID_HOME=/home/forest/Android/Sdk
node ./tools/main.mjs shellBuildDebug
```

结果：`Success shellBuildDebug in 175.38s`（`build/logs/batch-split-mainbuild.log`）。

| 产物 | 大小 |
|---|---:|
| `build/outputs/kotlin-js/ca-kotlin.cjs` | 1,489,614 B |
| `cadroid/app/src/main/assets/script.cjs` | 3,372,102 B |
| `build/outputs/debugApk/app-debug.apk` | 21,345,758 B |

- 日志 `script manifest: …/script.manifest.json (lazy=18)`；APK 里 `assets/script.manifest.json`
  的 `lazy` 顺序与 `LAZY_CHUNKS` 一致（batch 三项在 idlist 与 agreement 之间）。
- 主包 DCE 生效：`ca-kotlin.cjs` / `script.cjs` 里搜不到 batch 实现特征串
  （`添加/粘贴变量`、`保存至函数文件`、`cbBuildPatternGeometric`、`installCaBatchCore` 均为 0），
  主包只保留 `CA.kt` 的 stub。旧 `assets/split/batch.js` 已从 cadroid assets 清掉。

### 8.4 真机验证

```bash
scripts/device-lazy-suite.mjs --serial adb-7b58edb0-alm03g._adb-tls-connect._tcp
```

PERM10 / Android 14 冷启动，退出码 0：

```text
I Script: lazy chunk loaded: split/batch-core.js
I Script: lazy chunk loaded: split/batch-pattern.js
I Script: lazy chunk loaded: split/batch-builder.js
[ OK ] 18 块 lazy chunk 全部加载：assist-core … idlist batch-core batch-pattern batch-builder agreement
```

`lazy chunk loaded` 18 条、`lazy chunk failed` 0 条、无 `FATAL EXCEPTION`。日志
`build/logs/device-lazy-suite-20261211-192119.log`，截图
`build/logs/device-lazy-suite-start-20261211-192119.png`。三块的 UMD main 都执行成功（install
抛错会被 ScriptManager 记成 `lazy chunk failed`，不会出现 loaded）。

### 8.5 复现

```bash
# 1) 只重建 batch 三块 + 校验/同步 18 块（也可不带 --skip-* 全量构建）
node scripts/build-lazy-all.mjs --skip-assist --skip-settings --skip-extra

# 2) 主构建（把 18 块同步进 cadroid assets 并打 APK）
node ./tools/main.mjs shellBuildDebug

# 3) 真机 18 块冒烟
scripts/device-lazy-suite.mjs --no-build --serial <设备>
```

### 8.6 风险

| # | 风险 | 说明 |
|---|---|---|
| B1 | 「能 jar」的实际上限是 65,535 B，不是 65,536 B | ClassCompiler 把整段源写成常量池 UTF-8 项；UMD 正好 64 KiB 也会 `Too big string`。builder 块已留 5.5 KiB 余量，别再往它塞代码 |
| B2 | 内部接缝 `__batchDefaultContent` 出现在 CA 上 | 下划线前缀、非公开 API；缺 `batch-core` 时 builder 退回空菜单，功能降级但不崩。若以后要清理，需把菜单实现移回 builder 并重新平衡三块体积 |
| B3 | lazy 资产总量变大 | 三块合计 134.4 KiB，比旧单块多 27.3%（common 复制三份）；APK 里只多约 30 KiB，换到三块都能 jar/dex |
| B4 | 构建入口不再是整目录 | 手工构建必须用 `build-lazy-all.mjs` 的 staging；直接对 `src/jsMain/kotlin/ca/kotlin/ca/batch` 跑 `build-lazy-umd.mjs` 会把三块 installer 都编进同一块 |
| B5 | 旧 `installCaBatch` 已移除 | 仓库内没有其它调用方；外部脚本若引用该名字需改为三个 partial installer。`split/batch/` 下旧 JS-only 产物是历史残留，未提交 |
| B6 | 缺块组合未逐个真机验证 | 本地 Node vm 只验证了「三块齐全」的安装集；真机只验证了 18 块齐全的冷启动，没有逐块去掉做 UI 降级测试（缺 core 时 builder 退回空菜单只在代码层保证） |

## 9. intellisense 拆出主包（2026-12-11，manifest 18 → 19 块）

`CA.IntelliSense`（`src/jsMain/kotlin/ca/kotlin/ca/CAIntelliSenseModule.kt`，3123 行）此前整块编在 core 里；
本轮把它迁到 lazy：主包只留占位对象，完整实现由 `split/intellisense.js` 加载后替换。

### 9.1 改动

| 位置 | 改动 |
|---|---|
| `src/jsMain/kotlin/ca/kotlin/ca/CA.kt` | `buildCaIntelliSenseStub()`：`library = null` + `show/hide/showHelp/callDelay/proc` 空实现；`installCaStartup` 用它替代 `buildCaIntelliSenseModule()` |
| `src/jsMain/kotlin/ca/kotlin/ca/CAIntelliSenseModule.kt` | 新增 `installCaIntelliSenseLazy(api)`：构建完整对象 → 把旧 `library` 带过去 → 整体替换 `CA.IntelliSense` |
| `tools/lib/lazyAssets.mjs` | `LAZY_CHUNKS` 首位加 `intellisense`；新增 `JS_ONLY_CHUNKS`（超 64 KiB、暂只走 JS lazy 的块） |
| `scripts/build-lazy-all.mjs` | 新增 intellisense 构建（`--no-verify`，不生成 jar）；JS-only 块跳过 64 KiB / jar 校验 |
| `tools/tasks/build/buildAar.mjs` | JS-only 块不参与 jar 缺失检查与打包，jar 计数按可 jar 块算 |

### 9.2 为什么这样拆

- `initLibrary` 在启动期会写 `CA.IntelliSense.library`（拓展包索引），`CALibraryModule`
  后续还会读它；占位对象先把 `library` 接住，lazy 安装时原样带过去，对象整体替换，
  外部都通过 `CA.IntelliSense` 重新取引用，所以不存在悬空旧对象。
- `CAMain` 只在用户输入命令时才调 `show/showHelp/hide/callDelay/proc`；lazy chunk 在
  `onModulesReady` 阶段同步加载完，早于用户可交互，stub 只是缺块兜底。
- `CA.checkFeatures` / `Features` 仍由 library（core）提供，不受影响。

### 9.3 结果

| 产物 | 改前 | 改后 | 差值 |
|---|---:|---:|---:|
| `build/outputs/kotlin-js/ca-kotlin.cjs` | 1,513,940 | 1,435,387 | −78,553（−5.2%） |
| APK `assets/script.cjs` | 2,191,007 | 2,111,919 | −79,088（−3.6%） |
| APK | 21,265,264 | 21,244,400 | −20,864 |
| manifest | 18 块 | 19 块 | +1（`intellisense` 排第一） |

DCE 检查（`ca-kotlin.cjs` 里搜不到实现特征串）：

```text
getParserCompletions 0
iiCallDelay 0
installCaIntelliSenseLazy 0
buildCaIntelliSenseModule 0
```

chunk 本体：`split/intellisense/intellisense.js` 129,238 B（126.2 KiB），入口
`installCaIntelliSenseLazy(CA)`。超过 64 KiB，暂时只能 JS lazy，不能 ClassCompiler → jar。

### 9.4 验证

- `node ./tools/main.mjs shellBuildDebug`：成功；APK 里 manifest lazy=19、
  `assets/split/intellisense.js` 存在。
- `scripts/device-lazy-suite.mjs --no-build`：退出码 0，**19/19** loaded，0 failed、无崩溃；
  进程启动 → 首块 lazy 约 14.2s（上一轮 16.2s，设备负载不同，仅作参考）。
  日志 `build/logs/device-lazy-suite-20261211-223607.log`。
- `npm run build`：`AAR rhino jars: 18/18`（intellisense 是 JS-only，不计入 jar），
  19 块资产全部同步进 AAR。

### 9.5 风险 / 后续

| # | 风险 | 说明 |
|---|---|---|
| I1 | `intellisense` 仍是 126 KiB JS-only | 下一步按功能拆成 2 块 ≤64 KiB，才能进 jar/dex；工具已支持 JS-only 占位，拆分时删掉 `JS_ONLY_CHUNKS` 里的条目即可 |
| I2 | 缺块时输入补全静默不可用 | stub 的 `show/hide/proc/callDelay` 都是空操作，不崩但也没有补全提示；真机只验证了「块齐全」的路径 |
| I3 | 替换对象 + 带 library | 若以后有代码在启动期缓存 `CA.IntelliSense` 引用（不是每次重新取），替换后旧引用会失联；当前 core 里没有这种缓存 |
| I4 | 首次运行新增 129 KiB 解析 | core 少 79 KB、chunk 在首屏后解析；总启动时间本次采样略降，仍需多轮采样确认 |


## 10. intellisense 拆成三块（2026-12-12，manifest 19 → 21 块）

`split/intellisense.js` 126.2 KiB 一直是 JS-only：Rhino ClassCompiler 会把整段源写进
常量池 UTF-8 项，超过 65,535 B 直接 `Too big string`。本轮按 API 接缝拆成
`intellisense-core` / `intellisense-param` / `intellisense-ui`，三块都过了 ClassCompiler。

### 10.1 为什么是 3 块

- helper 层（JS 语义 / 正则 / 宿主桥）在每个 chunk 里都要编一份。实测单块 helper 固定
  ~28–29 KiB：115 个 JS 函数体统一在 `_init_properties_*` 里生成，外加本块用到的
  JS getter 与 Kotlin 薄包装。
- 原始业务代码约 86 KiB。只拆 2 块时，每块 ≈ 业务一半 + 28 KiB helper：
  实际试编为 75,059 B（core）/ 73,274 B（param），仍超 64 KiB，ClassCompiler 照样
  `Too big string`。
- 拆 3 块后：core 59,238 B / param 57,825 B / ui 49,941 B，三块都带 jar；
  代价是 helper 复制三份，UMD 合计 167,004 B，比原单块多 37,766 B。

### 10.2 切分与安装语义

| 块 | 源码 | 内容 | 安装入口 |
|---|---|---|---|
| intellisense-core | `IntelliSenseCommon.kt` + `IntelliSenseCore.kt` | proc / procCmd / procParams、getParamTag、procSelector、procPosition、matchString / assistJSON、常量与状态字段 | `installCaIntelliSenseCore` |
| intellisense-param | `IntelliSenseCommon.kt` + `IntelliSenseParam.kt` | matchParam 家族（jsonPro / status / enum / command / subcommand） | `installCaIntelliSenseParam` |
| intellisense-ui | `IntelliSenseCommon.kt` + `IntelliSenseUi.kt` | showHelp / show / hide / showMoreUsage、getParserCompletions、selector 解析、schema 辅助 | `installCaIntelliSenseUi` |

- 三块都**原地**在 `CA.IntelliSense` 上补方法（不再整体替换对象），对象身份与
  `initLibrary` 写入的 `library` 保持不变；`buildCaIntelliSenseStub()` 扩成完整 API 面
  的空实现，缺任意一块只退化为 undefined，不会因属性不存在抛错。
- 块间调用沿用原实现的 `api.xxx`（`procParams → api.matchParam`、
  `matchParamJsonPro → api.procSelector / api.getParserCompletions` 等），所以每块能独立
  编译；manifest 顺序 core → param → ui，运行期调用都发生在全部 chunk 加载之后。
- `iiMatchParam` 里唯一一处跨切分的直接调用 `iiMatchString(...)` 改成
  `api.matchString(...)`（matchString 由 core 安装）。

### 10.3 构建与校验改动

| 位置 | 改动 |
|---|---|
| `src/jsMain/kotlin/ca/kotlin/ca/CAIntelliSenseModule.kt` | 删除，拆到 `src/jsMain/kotlin/ca/kotlin/ca/intellisense/`（Common / Core / Param / Ui） |
| `src/jsMain/kotlin/ca/kotlin/ca/CA.kt` | stub 补齐 21 个公开方法空实现（含 apply / matchParam / 补全入口） |
| `tools/lib/lazyAssets.mjs` | `LAZY_CHUNKS` 用三块替换 `intellisense`；`JS_ONLY_CHUNKS` 清空 |
| `scripts/build-lazy-all.mjs` | intellisense 三块走 staging（Common + 本块），逐块 `--jar` |
| `tools/tasks/build/buildAar.mjs` | jar 缺失检查跳过 JS-only（当前集合为空，保持兼容） |
| `docs/*` | 旧 `CAIntelliSenseModule.kt` 路径改指新文件 |

### 10.4 结果

| 块 | UMD B | jar B | class |
|---|---:|---:|---:|
| intellisense-core | 59,238 | 219,729 | 257 |
| intellisense-param | 57,825 | 210,335 | 238 |
| intellisense-ui | 49,941 | 228,828 | 279 |
| 合计 | 167,004 | 658,892 | 774 |

- `node scripts/build-lazy-all.mjs`（全量）：21/21 通过，UMD 合计 837,843 B（818.2 KiB），
  jar 合计 3.68 MB。
- `npm run build`：`lazy assets: 21/21`，`AAR rhino jars: 21/21`，
  `build/dist/命令助手(1.2.20)-debug.aar` 生成。
- `node ./tools/main.mjs shellBuildDebug`：成功；APK `assets/split/` 里 21 个
  chunk 齐全、`script.manifest.json` lazy=21。
- DCE：`Internal.kotlin.cjs` 里 `installCaIntelliSenseCore/Param/Ui`、
  `iiMatchParamJsonPro`、`iiShowUi`、`iiProcSelector` 命中均为 0；主包
  1,435,387 → 1,437,050 B（+1,663 B，stub 补空实现）。
- Node vm 按 manifest 顺序加载三块：对象身份不变、`library` 保留、38 个键全部到位。
- 真机：见下方 10.5。

### 10.5 真机

- 设备：`PERM10`（`adb-7b58edb0-alm03g._adb-tls-connect._tcp`），Android 14。
- `scripts/device-lazy-suite.mjs --no-build --timeout 180`：退出码 0，**21/21**
  `lazy chunk loaded`，0 failed、`FATAL EXCEPTION` 0；三块 intellisense 的加载顺序与
  manifest 一致：

```text
I/Script: lazy chunk loaded: split/intellisense-core.js
I/Script: lazy chunk loaded: split/intellisense-param.js
I/Script: lazy chunk loaded: split/intellisense-ui.js
...
I/Script: 脚本执行完毕，用了 2871ms
```

- 冷启动日志：`build/logs/device-lazy-suite-20261212-184431.log`（21 个 loaded 的
  `Script` 行都在同一进程 29846 内，三块相隔约 0.1–0.2 s）。
- 说明：块间调用都发生在用户输入之后，本次只验证冷启动加载；输入补全的交互路径
  没有逐项回归（见 10.6 R3）。§9 的 I1（126 KiB JS-only）由本节关闭。

### 10.6 风险 / 后续

| # | 风险 | 说明 |
|---|---|---|
| R1 | helper 复制三份 | UMD 合计比原单块多 37,766 B（APK 约 +38 KiB），换三块都能 jar/dex；后续若继续拆块，先评估 helper 固定成本（每块约 28–29 KiB） |
| R2 | 块间顺序强耦合 | `iiMatchParam → api.matchString`、`iiMatchParamJsonPro → api.procSelector / api.getParserCompletions` 等都靠 manifest 的 core → param → ui 顺序；改顺序前先看 `lazyAssets.mjs` 的注释 |
| R3 | 交互路径未回归 | 真机只验证了冷启动 21/21 loaded；补全本身（普通参数 / JSON 参数 / selector）没有逐项敲命令验证。缺 param/ui 时 stub 空实现会降级为「无补全」，不崩但也不提示 |
| R4 | 余量 | core 59,238 B、param 57,825 B，距 ClassCompiler 的 65,535 B 上限只有 5–6 KiB；param 里的 `iiMatchParamJsonPro` 已是单函数 19 KB 级，不要再往 param 塞代码 |

## 11. library 拆出主包（2026-12-12，manifest 21 → 24 块）

`src/jsMain/kotlin/ca/kotlin/ca/library/CALibrary.kt`（2790 行）此前整文件编在 core：它的 `installCaLibrary(api)`
在 `installCaLazy` 里同步执行，`Icon` / `Features` / `checkFeatures` / `hasFeature` 也就跟着
一起留在了主包。本轮按 UI 接缝拆出三块，manager 和启动依赖留在 core。

### 11.1 为什么只拆 UI

启动链路对 Library 的依赖是硬性的：

- `src/jsMain/kotlin/ca/kotlin/core/BuiltinData.kt` 直接读 `CA.Library.inner[...]`，并写 `recommended` /
  `defaultDisabled`；
- `src/jsMain/kotlin/ca/kotlin/ca/base/CACore.kt` 的 `G.initialize` 路径调 `api.Library.initLibrary` /
  `checkPackVer` / `checkFeatures` / `hasFeature`；
- `src/jsMain/kotlin/ca/kotlin/android/AndroidBridge.kt` 的 `abInitIcon()` 在启动期改写 `js("CA").Icon.default` /
  `default0`；
- `LockClasses` 在 `installAll()` 末尾 `lockMethods(CA.Library)` 并锁住 `CA.Library` 属性。

因此：

- `CALibraryModule.kt`（2491 行，manager：initLibrary / addLibrary / checkPackVer /
  enableLibrary / loadLibrary …）**一行没动，继续留在主包**；
- 新增 `CALibraryCore.kt`：`installCaLibraryStub(api)` + `installCaLibraryCore(api)`，
  只装 `Icon` / `Features` / `checkFeatures` / `hasFeature`，以及 UI 占位；
- 整文件单块实测 UMD 137,708 B（>64 KiB，ClassCompiler 必失败），UI 拆成三块后都回到线内。

### 11.2 三块切分

| 块 | 源码 | 内容 | 安装入口 |
|---|---|---|---|
| `library-menus` | `CALibraryCommon.kt` + `CALibraryMenus.kt` | 管理拓展包菜单/动作：导入/打开/新建/更新/编辑/导出/快捷方式/复制/锁定/排序/安全级别/启用禁用 | `installCaLibraryMenus` |
| `library-man` | `CALibraryCommon.kt` + `CALibraryMan.kt` | `showSourceMan` + `showLibraryMan` 的界面、列表、刷新/点击骨架 | `installCaLibraryMan` |
| `library-views` | `CALibraryCommon.kt` + `CALibraryViews.kt` | `showOnlineLib` / `showModeChooser` / `showManageBgImage` / `showIconChooser` / `customIcon` / `drawQRCode` / `showDonateDialog` | `installCaLibraryViews` |

`CALibraryCommon.kt` 是共享 helper（JS 语义 / Android 视图构造 / 具名函数包装），
与 intellisense / batch / settings 的 common 层同构：每块各编一份，production DCE 只留
本块用到的部分；helper 统一 `internal`，并用 `cl*` 前缀避免和 `CACore.kt` / `CAMain.kt`
里同名的 file-private `ca*` helper 冲突（core / chunk 会编在同一模块里时不会撞名）。

### 11.3 对象身份与块间接线

- 三个 installer 都**原地**往同一个 `CA` 对象补方法（`showSourceMan` / `showLibraryMan` /
  `showOnlineLib` / …），不创建新对象、不替换 `api.Library`；manager 方法一个都没覆盖。
- `library-man` 打开管理界面时要五个菜单入口（contextMenu / itemMenu / enabledMenu /
  disabledMenu / errMenu）。`library-menus` 把自己的实现写进
  `CA.Library.__lazy.menus`，`library-man` 里只保留五个薄转发，调用时再取；所以
  manifest 顺序必须是 **menus → man → views**（menus 先登记实现）。
- `showDonateDialog` 在启动期被 `LockClasses.lockMethods(CA, ['showDonate','showDonateDialog'])`
  锁成不可写。core 先挂一个委托，读 `CA.Library.__lazy.donate`；`library-views` 只把
  实现写进这个槽，不碰公开方法 —— 锁定状态和 `CA.showDonateDialog` 身份都不变，
  chunk 后加载也照样生效。
- `Library.__lazy` 是 core 启动期建的私有桥（`{ menus: null, donate: null }`），是
  Library 对象上的**新增**属性，不替换 Library；`installLazy` 重复调用时不会重建它，
  避免把 chunk 已登记的实现清掉。
- 缺块语义：`installCaLibraryStub` 给 9 个 UI 入口挂 toast 空壳（`customIcon` 退回
  `CA.Icon.default(size)`，避免 `CAIcon` 刷新时 addView(null)）；`library-menus` 缺失时
  管理界面菜单退化为一条「菜单尚未加载」，都不抛异常。

### 11.4 构建 / 校验改动

| 位置 | 改动 |
|---|---|
| `src/jsMain/kotlin/ca/kotlin/ca/library/CALibrary.kt` | 删除，拆为 Common / Core / Man / Menus / Views 五个文件 |
| `src/jsMain/kotlin/ca/kotlin/ca/library/CALibraryModule.kt` | 未改（manager 留 core） |
| `src/jsMain/kotlin/ca/kotlin/ca/CA.kt` | `installCaStartup` 里 `api.Library = buildCaLibraryModule()` 后调 `installCaLibraryStub(api)`；`installCaLazy` 改为 `installCaLibraryCore(api)` |
| `tools/lib/lazyAssets.mjs` | `LAZY_CHUNKS` 在 intellisense 之后插入 `library-menus` / `library-man` / `library-views`，注释写明顺序语义 |
| `scripts/build-lazy-all.mjs` | 新增 `LIBRARY` staging（Common + 本块，逐块 `--jar`）与 `--skip-library`；块数 21 → 24 |
| `tools/tasks/build/buildAar.mjs` | 不改逻辑：jar 按 `LAZY_CHUNKS` 动态收集，library 三块自动进 AAR；补注释说明 |
| `docs/integration.md` | 本文 |

### 11.5 结果

| 块 | UMD B | jar B | class |
|---|---:|---:|---:|
| `library-menus` | 59,681 | 269,345 | 344 |
| `library-man` | 41,436 | 184,776 | 231 |
| `library-views` | 58,215 | 261,491 | 320 |
| 合计 | 159,332 | 715,612 | 895 |

单块基线是 137,708 B；拆三块后合计多 21,624 B（+15.7%），主要是 helper 复制三份。

- `npm test`：3 个套件 6 / 8 / 4 通过，0 失败。
- `npm run build`：`lazy assets: 24/24`、`AAR rhino jars: 24/24`，
  `build/dist/命令助手(1.2.20)-debug.aar` 生成（3,898,713 B）。
- `node ./tools/main.mjs shellBuildDebug`：成功；APK `assets/split/` 24 个 chunk，
  `script.manifest.json` lazy=24。
- 主包：`build/outputs/kotlin-js/ca-kotlin.cjs` 1,437,050（§10 记录）→ **1,360,956 B**
  （−76,094，−5.3%）；APK `assets/script.cjs` **2,036,900 B**。DCE 抽查：core 里
  `caShowLibraryMan` / `caShowOnlineLib` / `caShowIconChooser` / `caLibrarySort` 命中 0，
  `installCaLibraryCore` / `installCaLibraryStub` / `caBuildIcon` / `caBuildFeatures` 命中 1。

### 11.6 真机

- 设备：`PERM10`（`adb-7b58edb0-alm03g._adb-tls-connect._tcp`），Android 14。
- `scripts/device-lazy-suite.mjs --serial … --timeout 180`：退出码 0，**24/24**
  `lazy chunk loaded`，`lazy chunk failed` 0、`FATAL EXCEPTION` 0。
- 冷启动时间线（`build/logs/device-lazy-suite-20261212-191805.log`）：

```text
Start proc 10574:com.xero.ca.debug            +0.00s
Script Compiled in 5239ms                     +6.53s
脚本执行完毕，用了 2076ms                       +8.61s
lazy chunk loaded: split/intellisense-core.js +11.85s
lazy chunk loaded: split/library-menus.js     +12.14s
lazy chunk loaded: split/library-man.js       +12.21s
lazy chunk loaded: split/library-views.js     +12.30s
lazy chunk loaded: split/agreement.js         +13.20s
```

- 对比上一轮 21 块同设备冷启动（`build/logs/device-lazy-suite-20261212-184431.log`）：
  进程启动 → 首块 15.36s、末块 16.70s；本轮 11.85s / 13.20s。设备负载与编译缓存
  不同，只作量级参考，但这轮没有因为多 3 块而变慢。
- 运行时探针（临时 debug 覆盖层加一块 `zz-probe.js`，验证后已删除，cadroid 无残留）：
  `CA.Library.__lazy` = `menus,donate`，`menus` = 5 个入口，`donate` 为 function；
  `showSourceMan` / `showLibraryMan` / `showOnlineLib` / `showModeChooser` /
  `showManageBgImage` / `showIconChooser` / `customIcon` / `drawQRCode` /
  `showDonateDialog` 全部是 function；`CA.Icon.default` / `default_old`、`Features`
  四个键、`checkFeatures` / `hasFeature` 齐全；`CA.Library` 的 manager 方法
  （`initLibrary` / `checkPackVer`）仍是 function，`CA.Library` 属性
  `writable: false`（LockClasses 生效）。

### 11.7 风险 / 后续

| # | 风险 | 说明 |
|---|---|---|
| L1 | `library-menus` 59,681 B，距 ClassCompiler 的 65,535 B 上限只剩 ~5.8 KiB | helper 固定成本约 10–12 KiB；再加动作代码前先评估，或把安全级别/下载确认拆出去 |
| L2 | 块间靠 `Library.__lazy.menus` 这个私有桥 | 下划线前缀、非公开 API；缺 `library-menus` 时菜单降级为一条提示，不崩。改名/改顺序前先看 `lazyAssets.mjs` 注释 |
| L3 | `showDonateDialog` 的 core 委托依赖 `LockClasses` 的现状 | 如果以后删掉 `installCaLibraryCore` 里的委托、让 chunk 直接写公开方法，启动期锁会把实现锁在空壳上 |
| L4 | 只验证冷启动加载 + 状态探针 | 管理拓展包/源管理/在线/背景/图标/捐赠的实际点击路径没有逐项 UI 回归；缺块组合也未逐块真机验证 |
| L5 | `Library.__lazy` 重复安装是幂等的，但 UI 公开方法会被 chunk 覆盖 | 与旧 `installCaIdList` / `installCaBatch` 覆盖 CA 方法的模式一致；`installLazy` 若被外部再次调用，只重装 core，不会清 chunk 登记 |

## 12. lazy 质量门禁：Node 完整性与缺块降级测试（2026-12-12）

第 10/11 节的拆分把 manifest 扩到 24 块，但验证主要依赖真机“全部 loaded”；
缺块组合、安装期异常和公开 API 面没有可重复回归。本节补一套无设备的永久测试，
以及一个可复用的真机 UI API 探针。

### 12.1 测试入口

```bash
# 先在宿主机生成 24 块 UMD + jar，并同步进 cadroid 主资源
node scripts/build-lazy-all.mjs

# npm test 末尾新增 lazy 套件（pretest 仍会先编 Kotlin/JS 主包）
npm test

# 也可以单独跑；CI/发版前加 --require-artifacts 让缺产物直接失败
node tools/tests/lazy-integrity.test.mjs [--require-artifacts]
```

- 测试文件：`tools/tests/lazy-integrity.test.mjs`，只依赖 Node 内置
  `vm`/`fs`/`assert` 与 `tools/lib/lazyAssets.mjs` 的 `LAZY_CHUNKS`。
- 产物依赖：`split/<chunk>/<chunk>.js` 与共享 stdlib
  （`build/ca-kotlin/js/packages/ca-kotlin/kotlin/kotlin-kotlin-stdlib.js`）。
  全部缺失时默认 `SKIP`（exit 0，提示先构建）；只缺一部分直接失败；
  `--require-artifacts` / `CA_LAZY_TEST_REQUIRE=1` 把“全缺”也变成失败。
- 2026-12-12 结果：全量 + 24 个逐块缺块 + 6 个分组缺块 + 24 个裸宿主缺块
  全部通过，约 0.5 s。

### 12.2 覆盖范围

测试在 Node `vm` 里复刻 native 的加载链：先用 fake module 载入共享 stdlib，
再按 `LAZY_CHUNKS` 顺序执行每块 UMD 的 browser 分支（`main()` 即 `installCaXxx`）。
加载前先摆一份**与主包启动期等价**的 `CA`：占位键从
`src/jsMain/kotlin/ca/kotlin/ca/CA.kt`（`buildCaAssistStub` / `installCaSettingsStub` / … / `buildCaIntelliSenseStub`）、
`src/jsMain/kotlin/ca/kotlin/ca/library/CALibraryCore.kt`（`installCaLibraryStub`）和
`src/jsMain/kotlin/ca/kotlin/ca/library/CALibraryModule.kt`（`buildCaLibraryModule`）的源码抽取，
源码新增/改名占位键时测试自动跟进，避免测试 stub 与真实启动链漂移。

| 组 | 场景 | 断言 |
|---|---|---|
| 全量 | 24 块按 manifest 顺序 | 安装不抛异常；`SURFACES` 逐块核对公开 API（Assist / IntelliSense / settings / favorite / idlist / batch / agreement / library UI）；设置页注册表；`Library.__lazy` 的 menus 5 入口 + donate；`Library` manager 方法不被覆盖；`IntelliSense` 对象身份不变、状态常量已装；`Features` 四键、`Icon`、`hasFeature` / `checkFeatures` |
| 逐块缺块 | 24 个场景，每次省略 1 块 | 其余 23 块安装期不抛异常；省略块的 API 仍可调用并退化：启动占位 toast `模块尚未加载：X`、空实现、降级返回值；跨块桥保持：`__lazy.menus/donate = null`、`BatchPattern` 空对象、`SpecialTips`/`getTip`/`showActions`/`Features` 由仍在的提供者接管；settings 缺页时注册表不出现该页 |
| 分组缺块 | intellisense ×3 / library ×3 / settings ×7 / batch ×3 / assist ×4 / favorite+idlist+agreement | 同上，一次省略一组 |
| 裸宿主 | `CA = {}`，24 块全量 + 24 个逐块缺块 | 不依赖启动占位，installer 也不得在安装期抛异常（防御性检查；正常启动链一定先装占位） |

明确不在本套件内：

- 真实 UI 点击/输入路径（补全键入、设置页、Library 管理/在线/背景/图标/捐赠等）；
- Rhino `LockClasses` 的锁定语义（Node 是 V8；`idlist` 覆盖 `showDonateDialog` 等
  行为在 Rhino 上被容忍、在 V8 strict mode 下会抛错，本测试不模拟锁）；
- jar/ClassCompiler、DEX/AAR、APK 打包（分别由 `build-lazy-all.mjs`、`npm run build`
  与真机套件覆盖）。

### 12.3 缺块崩溃修复

裸宿主矩阵暴露：`assist-dialog` / `assist-geo` / `assist-component` 的 install 直接
`installCaAssistXxxOn(ca.Assist)`，宿主没有 `CA.Assist`（缺 `assist-core` 且没有启动
占位）时抛 `TypeError`。三块安装入口补守卫：

```kotlin
fun installCaAssistDialog(ca: dynamic) {
    val assist = ca.Assist
    // 启动链正常时 Assist 一定存在；缺 core/占位时静默跳过，别把后续块带崩。
    if (!caaTruthy(assist)) return
    installCaAssistDialogOn(assist)
}
```

正常启动（`assist-core` 先装或 `CA.kt` 启动占位）行为不变。三块已重建：

| 块 | UMD B | jar B | 说明 |
|---|---:|---:|---|
| `assist-dialog` | 32,626 | 171,093 | +81 B（守卫） |
| `assist-geo` | 37,214 | 174,028 | +81 B（守卫） |
| `assist-component` | 24,441 | 130,780 | +81 B（守卫） |

### 12.4 真机

- `scripts/device-lazy-suite.mjs --no-build --serial <设备> --timeout 180`：
  退出码 0，**24/24** `lazy chunk loaded`，`lazy chunk failed` 0、`FATAL EXCEPTION` 0。
  日志 `build/logs/device-lazy-suite-20261212-212535.log`，截图
  `build/logs/device-lazy-suite-start-20261212-212535.png`。
- 新增可复用探针 `scripts/device-lazy-probe.mjs`：把
  `split/zz-lazy-ui-probe.js` 追加到 debug 覆盖层 manifest 末尾（排在 24 块之后），
  冷启动后检查并打印 `CA_UI_PROBE` JSON；默认跑完删除覆盖层并重建/重装无探针 APK。
  2026-12-12 结果：
  `ok=true`，`Library.__lazy = donate,menus`，`menus` 五个入口，`donate` 为 function；
  14 个 UI API 全是 function；`Features` 四键；设置页
  `about/appearance/intellisense/performance/userdata` 齐全；`Library` manager
  （`initLibrary` / `loadBuiltinLibraries` / `addLibrary` / `loadLibrary` / `checkPackVer`）
  仍是 function。日志 `build/logs/device-lazy-probe-20261212-212940.log`。
- 环境注记：设备 `/data` 长期接近 100%，安装前用 `pm trim-caches` 释放缓存；
  这是设备存储状态，不是构建问题。

### 12.5 仍未覆盖 / 后续

| # | 未覆盖 | 说明 |
|---|---|---|
| Q1 | intellisense 真实补全 | 普通参数 / jsonPro / selector 的键入、`apply`/`callDelay`、JSON Language Service 交互只到“API 已装、可调用”层，没有逐命令真机输入回归 |
| Q2 | Library/设置/收藏/批处理的真实点击 | 管理拓展包、源管理、在线库、背景/图标、捐赠、设置各页、收藏编辑、ID 列表、batch builder、agreement 的实际弹窗与点击路径未逐项回归 |
| Q3 | 缺块组合的真机行为 | Node 矩阵覆盖安装期与 stub 调用；没有在真机上逐块删 assets 验证 toast/界面降级 |
| Q4 | Rhino `LockClasses` | 未在 Node 模拟属性锁定；`showDonateDialog` 等覆盖行为在 V8 与 Rhino 上不同（见 12.2） |
| Q5 | jar/ClassCompiler/R8/AAR | 由 `node scripts/build-lazy-all.mjs`、`npm run build` 与真机套件覆盖，不在本测试 |
| Q6 | 新增块维护 | 新增 lazy 块时要同步 `LAZY_CHUNKS`、`SURFACES`、`DEGRADE_CHECKS`；启动占位键会自动抽取 |
