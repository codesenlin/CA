# CA.Settings 七块拆分实现记录（task-6）

> 依据：`docs/settings-split-plan.md`（settings-analyst，706 行方案）。
> 本记录只写**实际做了/实际测到**的东西；没做的集中在 §7，不拿方案预估冒充实测。

## 0. 结果速览

| 项 | 结果 |
|---|---|
| 七块源码 | 完成：`src/jsMain/kotlin/ca/kotlin/ca/settings/`（8 个文件，116,240 B）+ 门面 `src/jsMain/kotlin/ca/kotlin/ca/CASettings.kt`（1,436 B） |
| 七块 lazy UMD | 25,289–42,543 B（最大 41.5 KiB），**全部 ≤ 43 KiB 目标、≤ 64 KiB 硬线** |
| 每块 ClassCompiler | **7/7 jar 成功**，156–241 class（无 `Too big string` / `method exceeds 64K`） |
| 主构建 | `shellBuildDebug` **成功**（159.70 s，APK 21,445,795 B） |
| 跨块冒烟 | 9 项全通过（15 个 API 占位/覆盖、5 页注册表、根页跨块分派、缺块降级） |
| 方案 §5.4 主包移除 / manifest 接线 | **未做**（`src/jsMain/kotlin/ca/kotlin/ca/CA.kt`、`tools/` 不在本任务写作用域，步骤见 §7） |
| 真机 smoke | 未做（无设备；用 Node vm 模拟 native 加载顺序代替，§5） |
| git | **未 commit**；`src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt`、`src/jsMain/kotlin/ca/kotlin/ca/assist/` 未触碰 |

主构建后主包 `ca-kotlin.js` 为 **1,815,353 B**，与方案记录的基线 1,815,194 B 基本一致
（+159 B）——说明源码搬家/注册表本身没有让主包膨胀；主包仍然包含全部 settings 实现，
因为落点在 `src/` 下（§3 D1）。

## 1. 源码落位与七块内容

包名统一 `ca.kotlin.ca.settings`（与主包 `ca.kotlin.ca` 分开，避免拆文件后 private/internal
声明与 base 组互相遮蔽，和 assist 拆分的做法一致）。

| chunk | 源文件（`src/jsMain/kotlin/ca/kotlin/ca/settings/`） | 内容 = 原 `CASettings.kt`（2,910 行）行段 | 源码 B |
|---|---|---|---:|
| common | `common/SettingsCommon.kt` | helper L35–247 + 支持判断 L527–575 + 工厂 L433–454 + 通用项 L1201–1216 + **新增**注册表/缺块占位 | 15,737 |
| core | `core/SettingsCore.kt` | `casShowSettings` L251–266、语言 L268–272、根页 L274–431、`casResetGUI` L2080–2089 + **新增** `installCaSettingsCore` | 10,333 |
| about | `about/SettingsAbout.kt` | 关于页 L817–1197（`casBuildSettingsAbout` / `casAboutPlatformMaker` / `casCommunityRow`）+ 页面注册 | 13,341 |
| performance | `performance/SettingsPerformance.kt` | 性能项工厂/加速 helper L456–525 + 支持项/集成信息/性能页 L578–815 + 页面注册 | 10,719 |
| appearance-intellisense | `appearance-intellisense/SettingsAppearanceIntellisense.kt` | 外观 helper + 外观页 + 补全 helper + 补全页 L1218–1758 + 两页注册 | 19,762 |
| userdata-io | `userdata-io/SettingsUserdataIo.kt` | 用户数据/导入/导出/错误记录 L1760–2078 + 页面注册 + 4 个 API 覆盖 | 11,366 |
| fcs-custom | `fcs-custom/SettingsFcsCustom.kt` | FCS + 自定义短语 L2093–2478 + 4 个 API 覆盖 | 16,904 |
| paste | `paste/SettingsPaste.kt` | 粘贴实现/动画/触摸/粘贴栏 L2482–2859 + 5 个 API 覆盖 | 18,078 |
| 门面 | `src/jsMain/kotlin/ca/kotlin/ca/CASettings.kt` | 只保留 `installCaSettings(api)`：core → 页面块 → API 覆盖块 | 1,436 |

整函数原样搬移，不做格式化、不改缩进（方案 R6）。搬移时只做了三类机械改动：

1. common 里的顶层声明 `private` → `internal`（Kotlin 的 private 是文件级，拆文件后同模块
   各块要能互相引用；`internal` 是模块级，主包与每个 chunk 各自独立编译都不冲突）；
2. 根页 5 处页面赋值改成注册表取值（§2.3）；
3. 新增注册表、占位、七个 installer（§2）。

## 2. 协调器：core 占位 + 页面注册表 + 覆盖

### 2.1 15 个 API 成员的归属（方案 §4.1 原样落地）

`installCaSettingsCore`（core 块）一次性挂满 15 个成员：

- 真实实现：`showSettings`（`casSelf0Js`）、`resetGUI`（`casVoid0Js`）；
- 占位（保持原 arity 与 `self` 语义，缺块时 toast「设置模块尚未加载：xxx」+ `erp` 日志）：
  - userdata-io 覆盖：`importSettings` / `exportSettings` / `manageErrors` / `listErrors`
  - fcs-custom 覆盖：`showFCS` / `hideFCS` / `showCustomExpression` / `showCustomExpEdit`
  - paste 覆盖：`isMinecraftTextbox`（占位返回 `false`）/ `performPaste`(带 `js("undefined")` 尾) /
    `showPaste` / `hidePaste` / `showPasteDelaySet`

各块 installer 就是原 `installCaSettings` 里对应几行的原样搬移（wrapper 写法、`self`、arity
全部保留），所以覆盖后行为与拆分前一致，且重复加载幂等。

### 2.2 页面注册表（唯一的跨块桥，方案 §4.2）

```kotlin
// SettingsCommon.kt
internal fun casSettingsRegistry(): dynamic =
    js("(function () { var g = (typeof MapScript !== 'undefined' ? MapScript.global : globalThis); return g.CaSettings || (g.CaSettings = { pages: {} }); })()")

internal fun casSettingsPage(name: String, api: dynamic, self: dynamic): dynamic {
    val builder = casSettingsRegistry().pages[name]
    if (!casTruthy(builder)) { /* erp 日志 + return casArray() 空页降级 */ }
    return builder(api, self)
}
```

- 五个页面块各自注册：`pages.about / performance / appearance / intellisense / userdata`；
- 根页按名字取；缺块 → 空页 + `erp`，其它页不受影响；
- `||` 取或建，块间加载顺序不敏感；`installCaSettings`（core）必须最先（manifest 顺序 §4.5）。

### 2.3 根页只改 5 处（方案 §4.3）

```kotlin
self.performance  = casSettingsPage("performance", api, self)
self.about        = casSettingsPage("about", api, self)
self.appearance   = casSettingsPage("appearance", api, self)
self.intellisense = casSettingsPage("intellisense", api, self)
self.userdata     = casSettingsPage("userdata", api, self)
```

L396–430 的 intellisense parser 动态区逻辑原样保留（只操作 `self.intellisense` 数组）。

### 2.4 主包门面（保行为）

`src/jsMain/kotlin/ca/kotlin/ca/CASettings.kt` 从 2,910 行变成 21 行，`git diff` = `-2899 / +21`：

```kotlin
fun installCaSettings(api: dynamic) {
    installCaSettingsCore(api)
    installCaSettingsAbout(api)
    installCaSettingsPerformance(api)
    installCaSettingsAppearanceIntellisense(api)
    installCaSettingsUserdataIo(api)
    installCaSettingsFcsCustom(api)
    installCaSettingsPaste(api)
}
```

`src/jsMain/kotlin/ca/kotlin/ca/CA.kt` 未改，`installCaSettings(api)` 仍在 `installCaLazy` 里调用 → 主包行为不变
（core 先装 15 个成员，随后同一次调用里被覆盖成真实实现，外部观察不到占位态）。

## 3. 与方案的差异（逐条）

### D1 源码落在 `src/jsMain/kotlin/ca/kotlin/ca/settings/`，不是方案 §5.1 的 `settings-src/`

任务写作用域是 `src/jsMain/kotlin/ca/kotlin/ca/settings/`，所以按写作用域落位。**后果**：主构建仍会编译这七个块
（`build.gradle.kts` 的 `srcDirs = listOf("src")`），主包不会因此减重（实测 1,815,353 B，
与基线持平）。这与 assist 拆分的现状同构（`src/jsMain/kotlin/ca/kotlin/ca/assist/` + 主包门面）。方案 §5.4 的
「主包移除」是拆分真正生效的前提，但需要改 `src/jsMain/kotlin/ca/kotlin/ca/CA.kt` 与 `tools/`，不在本次
写作用域，步骤见 §7。

### D2 支持判断 helper（原 L527–575）提到 common，而不是在 C / D 两块各留一份

主包编译时所有块在同一个 Kotlin 模块、同一个包里，同一批顶层函数不能出现两次；而
performance 与 appearance-intellisense 都需要 `casExtensionSupported` /
`casCHelperRuntimeAvailable` / `casCHelperAbiSupported` 等。方案里这两块各带一份是
「每块独立编译」视角，主包视角必须提到公共层。

- 影响：common +1,396 B（每块各背一次），performance 块源码少了这段；
- 实测 performance 28,975 B、appearance-intellisense 42,543 B，仍在目标内。

### D3 FCS 块一行改动：`view.getText().toString()` → `casString(view.getText())`

实测 fcs-custom 首次 `--jar` 前就卡在共享 stdlib 校验：

```text
error: chunk 依赖的 1 个 stdlib 符号在共享 stdlib 里不存在：
  - toString（lazy 索引 b，共享 stdlib 未导出）
```

原因不是共享 stdlib 缺函数，而是**同名不同物**：chunk 局部 stdlib 把 Kotlin 的
`Any?.toString` 导出成 `toString`，共享 stdlib 里 `toString` 是 `Char.toString`，而
`Any?.toString` 被导出成 `toString_1`。`build-lazy-umd` 的索引重映射按符号名对齐，遇到
同名字符号会直接报错（这是对的，静默错绑更糟）。

`getText()` 是 `CharSequence`（Android `Editable`），`String(v)` 与 `v.toString()` 等价；
唯一理论差异是 `undefined`（Kotlin 版本给 `"null"`，`String` 给 `"undefined"`），而
`getText()` 不会返回 `undefined`。改完 fcs 块只剩 1 个 stdlib 导入（`Unit`），jar 通过。

### D4 三个纯页面块用 `--main` 而不是 `--install`

`build-lazy-umd` 的 Node 运行自检是「`main` 跑完后数 `CA` 上的成员数」。纯页面块不安装
API 成员（只注册 `CaSettings.pages`），用 `--install` 会打出误导性的
`runtime ⚠ ... CA 上没有任何成员被安装`。所以：

- `core` / `userdata-io` / `fcs-custom` / `paste`：`--install installCaSettingsXxx`（自检会数到 15/4/4/5 个成员）；
- `about` / `performance` / `appearance-intellisense`：`--main 'ca.kotlin.ca.settings.installCaSettingsXxx(js("CA"))'`。

只影响自检输出，产物等价。

### D5 实测体积比方案预估小

| chunk | 方案预估 | 实测 UMD | 实测 KiB |
|---|---:|---:|---:|
| core | ≈29 KB | 25,289 | 24.7 |
| about | ≈33 KB | 28,968 | 28.3 |
| performance | ≈31 KB | 28,975 | 28.3 |
| appearance-intellisense | 42,561（PoC 实测） | 42,543 | 41.5 |
| userdata-io | ≈30 KB | 26,226 | 25.6 |
| fcs-custom | ≈36 KB | 32,112 | 31.4 |
| paste | ≈38 KB | 35,518 | 34.7 |
| 合计 | ≈240 KB | 219,631 | 214.5 |

差异主要来自 production DCE + 共享 stdlib 的真实裁剪（方案预估用源码 ×1.33，PoC 那块
appearance-intellisense 仍吻合，说明预估方法没错，只是其余块的实际比值更低）。
合计仍是原 148,167 B 的 **≈1.48 倍**（helper 层重复 7 份的代价，方案 §1.3）。

### D6 未做：§5.3 资产复制 / manifest / §5.4 主包移除

见 §7。当前 `split/settings-*` 只是构建产物，未接进 `cabuildtools` 的 `lazy: []`，
所以主包运行时**还没有**加载这七个 chunk。

## 4. 逐块验收证据

命令：`node scripts/build-settings-lazy.mjs`（七块串行，每块自带 `--jar`）。
Gradle 增量后每块 15–25 s；首次全量约 2 min 内。

| chunk | UMD B | KiB | class | jar B | 产物 |
|---|---:|---:|---:|---:|---|
| settings-core | 25,289 | 24.7 | 162 | 129,446 | `split/settings-core/settings-core.{js,jar}` |
| settings-about | 28,968 | 28.3 | 170 | 137,122 | `split/settings-about/…` |
| settings-performance | 28,975 | 28.3 | 156 | 130,602 | `split/settings-performance/…` |
| settings-appearance-intellisense | 42,543 | 41.5 | 241 | 205,321 | `split/settings-appearance-intellisense/…` |
| settings-userdata-io | 26,226 | 25.6 | 184 | 147,318 | `split/settings-userdata-io/…` |
| settings-fcs-custom | 32,112 | 31.4 | 185 | 150,167 | `split/settings-fcs-custom/…` |
| settings-paste | 35,518 | 34.7 | 207 | 165,936 | `split/settings-paste/…` |

每块流水线输出里的硬证据（以 core 为例）：

```text
size        25289 bytes (24.7 KiB) ✓ ≤ 64 KiB
runtime     OK（CA 上安装 15 个成员）
jar         build/lazy-umd/settings-core/settings-core.jar
classes     162（126.4 KiB）
```

共享 stdlib 校验：每块 `stdlib … 1–4 个导入，重映射 …` 全部通过；没有任何一块需要
`--no-stdlib-remap`。

> 顺序提醒：chunk 的索引重映射依赖**当前**共享 stdlib。本次是先跑主构建
> （重生成 `build/ca-kotlin/js/packages/ca-kotlin/kotlin/kotlin-kotlin-stdlib.js`），
> 再重跑七块；七块大小与主构建前一致（+0 B），说明重映射稳定。

## 5. 跨块冒烟（`--smoke`，已内置进构建脚本）

```bash
node scripts/build-settings-lazy.mjs --smoke-only
```

用 Node `vm` 复刻 native 的加载顺序：先载共享 stdlib，再按 manifest 顺序执行七个 UMD；
`MapScript.global` 指向脚本全局（注册表就挂这里），`G.ui` 同步执行回调（这样根页真的会
构建五张子页），其余宿主（`android` / `Common` / `ScriptInterface` / `BuildConfig` …）
用全通配 Proxy；`CA` 用「真实属性 + 兜底 magic」的 Proxy 模拟其它组成员。

实测输出：

```text
PASS  CA 上安装 15 个成员 — showSettings,resetGUI,importSettings,…
PASS  页面注册表 5 项 — about,appearance,intellisense,performance,userdata
PASS  15 个 API 均为函数、arity/self 语义保留 — 15/15
PASS  isMinecraftTextbox 走真实实现（覆盖生效） — 真机包名命中
PASS  showSettings() 构建根页 + 五张子页（跨块分派） — root=10, performance=15, about=19, appearance=20, intellisense=13, userdata=9
PASS  resetGUI 可调用（core 真实实现） — ok
PASS  仅 core：15 个成员仍齐全、占位不抛错 — 占位调用均记录日志（6 次）
PASS  仅 core：showSettings() 页面退化为空页，不抛错 — 性能/关于/外观/用户数据空页，intellisense 仅 parser 动态区
PASS  缺 about：设置仍可打开，只有 about 空页 — ok
```

两点说明：

- 「仅 core」时 `intellisense` 不是严格空数组，而是根页原来就会塞进去的 1 个 dynamic
  parser 区（方案 §4.3 特意保留的 L396–430 分派逻辑）；它读空数组，不会崩，所以断言写成
  `length ≤ 1`。
- 这是 Node 模拟，**不能替代真机 smoke**（方案 §6.3 的 10 项，尤其主题重建、
  `CA.showPaste.refresh()`、WebView/多线程行为）。真机验证待集成后做。

## 6. 主构建

```bash
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 \
       ANDROID_HOME=/home/forest/Android/Sdk
node ./tools/main.mjs shellBuildDebug
```

结果（主构建在这一批源码改动**之后**跑，包含 D3 的 fcs 改动）：

```text
> Task :app:assembleDebug
BUILD SUCCESSFUL in 10s
Success shellBuildDebug in 159.70s
Debug APK exported to: ./build/outputs/debugApk/app-debug.apk
```

- APK：`build/outputs/debugApk/app-debug.apk`，21,445,795 B（21:43 生成）；
- 主包 `ca-kotlin.js`：1,815,353 B；`script.cjs` 3,850,930 B；
- 产物里能搜到新结构：`CaSettings` 73 处、`settings page chunk not loaded`、
  `installCaSettingsCore/About/…`；旧单文件 `installCaSettings` 只剩门面。

## 7. 还没做的事（按顺序，供集成）

1. **资产复制**：把 `split/settings-<part>/settings-<part>.js`（7 个）放进 cadroid
   `app/src/main/assets/split/`。`tools/tasks/shell/shellWriteScript.mjs` 目前只写
   `{ core, stdlib, lazy: [] }`，没有复制 split 的步骤，需要补一段（7 行左右的
   copyFileSync + `lazy` 列表）。
2. **manifest**：`shellWriteScript.mjs` 里 `lazy: []` 改成：

   ```json
   ["split/settings-core.js", "split/settings-about.js", "split/settings-performance.js",
    "split/settings-appearance-intellisense.js", "split/settings-userdata-io.js",
    "split/settings-fcs-custom.js", "split/settings-paste.js"]
   ```

   路径按第 1 步的落位（方案 §4.5 的列表是平铺 `split/settings-core.js`；当前交付目录是
   `split/settings-core/settings-core.js`，二选一，别混）。
3. **主包移除**（方案 §5.4，拆分真正生效的前提）：
   - `src/jsMain/kotlin/ca/kotlin/ca/CA.kt` L29：从 `installCaLazy` 删掉 `installCaSettings(api)`；
   - 删掉 `src/jsMain/kotlin/ca/kotlin/ca/CASettings.kt` 门面（或保留但不再被调用）；
   - 重跑主构建，确认主包减少 ≈71 KB（方案预估）、`installCaSettings` 符号消失；
   - **注意顺序**：第 1、2 步与第 3 步要在同一个改动里落地。只加 manifest 不删主包
     = 同一份设置代码加载两遍（行为幂等，但白付解析/内存）；只删主包不加 manifest =
     `CA.showSettings` 不存在（可选兜底：`CA.kt` 先挂一个 toast stub）。
4. **真机 smoke**：按方案 §6.3 的 10 项逐页验证（含缺块降级：临时去掉
   `settings-about.js`，设置应仍可打开、关于页空、日志有
   `settings page chunk not loaded: about`）。
   现成的真机通道是 cadroid 的 debug 覆盖层（`app/src/debug/assets/`）+
   `scripts/device-lazy-test.mjs`：它会把 chunk 复制到 `app/src/debug/assets/split/`、
   把 debug 版 `script.manifest.json` 写成单 chunk 覆盖层，再打包装机、抓 logcat。
   注意两点：
   - 该脚本的 manifest 只写**一个** chunk；settings 需要 7 个（core 在前），要么扩展
     脚本接受 `--manifest-extra`/多 chunk，要么手写 debug manifest 的 `lazy` 数组；
   - 真机验证必须在第 3 步（主包移除）之后才有意义：主包还在时设置本来就能用，
     chunk 只是重复安装一遍，测不出「缺块降级」与 ClassCompiler 真实表现。
5. **可选 P2**（方案 §7.2）：把 61 个 `js(...)` val 收成一个对象，每块约省 13 KB，
   七块总量可从 214.5 KiB 降到 ≈180–190 KiB；不是过线必需。

## 8. 复现 / 复核

```bash
cd /home/forest/StudioProjects/CA

# 主构建（重生成 ca-kotlin.js / script.cjs / APK，同时生成共享 stdlib）
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 ANDROID_HOME=/home/forest/Android/Sdk
node ./tools/main.mjs shellBuildDebug

# 七块 UMD + jar（串行；每块 15–25 s 增量）
node scripts/build-settings-lazy.mjs

# 只跑一块 / 只跑部分
node scripts/build-settings-lazy.mjs --only paste

# 跨块冒烟（读 split/ 里的交付副本；不构建）
node scripts/build-settings-lazy.mjs --smoke-only

# 体积清单
ls -la split/settings-*/
```

回滚：`git checkout -- src/jsMain/kotlin/ca/kotlin/ca/CASettings.kt && rm -rf src/jsMain/kotlin/ca/kotlin/ca/settings`（`split/settings-*`、
`build/lazy-umd/settings-*` 是构建产物，可随时删）。

## 9. 风险

| # | 风险 | 现状 / 缓解 |
|---|---|---|
| R1 | 64 KB 经验线 | 已实测：最大块 41.5 KiB / 241 class，七块全部 jar 成功 |
| R2 | helper 层 7 份重复，总 lazy 214.5 KiB（原块 148 KB 的 ≈1.48 倍） | 方案已接受；P2 可再省；真正生效后主包同时减重 |
| R3 | 加载顺序：`installCaSettings` 必须先于打开设置 | core 放 manifest 第一位；注册表 `\|\|` 取或建；缺块有 toast + 空页降级 |
| R4 | 覆盖 `showFCS/showPaste/showCustomExpEdit` 时 `self`/arity 写错 | 只搬原 wrapper；冒烟已断言 `.name === "self"` 与 `showFCS.length === 1` |
| R5 | 页面在 chunk 加载前打开（未来按需加载） | 当前 manifest 全量加载；按需加载时需把页面构建挪到导航点击（方案 §4.5） |
| R6 | 搬代码时误改 | 整函数原样搬移；唯一业务改动是 D3 一行（已在 §3 说明） |
| R7 | D 块 41.5 KiB，离 43 KiB 目标只剩 ≈1.5 KiB | 预留 L1428/1429 边界可再拆外观/补全；新增选项时先看这一块 |
| R8 | 共享 stdlib 符号重命名（本次实测 `toString`/`toString_1`） | 重映射会硬失败而不是错绑；D3 + 冒烟已覆盖当前表达 |
| R9 | 主包与 chunk 双份代码（过渡期） | §7 第 3 步在同一改动里收尾；过渡期行为幂等 |
