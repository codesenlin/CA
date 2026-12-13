# CA.Assist 拆分实现记录（task-5）

> 依据：`docs/assist-split-plan.md`（assist-analyst，548 行方案；下称「方案」）。
> 本文记录**实际实现**：落地位置、与方案的每一处差异及原因、验证结果、还没做的事。
> 未做的事集中在 §6，请按那里的顺序继续集成。

## 0. 结果速览

| 块 | 源码 | lazy UMD | 目标 ≤45 KB | 硬线 ≤64 KB | jar | ClassCompiler |
|---|---|---:|---|---|---|---|
| `assist-core` | `CAAssistCommon.kt` + `CAAssistCore.kt` + `CAAssistApi.kt` | **33,858 B**（33.1 KiB） | ✅ | ✅ 余量 31.6 KB | 171,691 B | ✅ 218 class |
| `assist-dialog` | `CAAssistCommon.kt` + `CAAssistDialog.kt` | **32,545 B**（31.8 KiB） | ✅ | ✅ 余量 32.5 KB | 171,020 B | ✅ 218 class |
| `assist-geo` | `CAAssistCommon.kt` + `CAAssistGeo.kt` | **37,133 B**（36.3 KiB） | ✅ | ✅ 余量 27.6 KB | 173,952 B | ✅ 220 class |
| `assist-component` | `CAAssistCommon.kt` + `CAAssistComponent.kt` | **24,360 B**（23.8 KiB） | ✅ | ✅ 余量 31.2 KB | 130,697 B | ✅ 163 class |

| 验收项 | 结果 |
|---|---|
| 主构建 `node ./tools/main.mjs shellBuildDebug` | ✅ 成功（两次实测 116.4 s / 61.2 s），APK `build/outputs/debugApk/app-debug.apk`（约 21.4 MB） |
| 拆分前单块（对照） | 90,910 B → ClassCompiler 失败 `IllegalArgumentException: Too big string` |
| 四块合计 | 127,896 B（比单块 90,910 B 多 40.7%：公共层带四份，见 §3 D6） |
| 链式安装自检 | ✅ 21/21 通过：`node split/assist-core/verify-chain.mjs` |

## 1. 源码落位

全部落在 `src/jsMain/kotlin/ca/kotlin/ca/assist/`，包名 `ca.kotlin.ca.assist`（见 §3 D1），另加一个主包门面：

| 文件 | 来源（原 `CAAssistModule.kt` 行区间） | 行数 | 字节 | 内容 |
|---|---|---:|---:|---|
| `src/jsMain/kotlin/ca/kotlin/ca/assist/CAAssistCommon.kt` | 34–263 + 1323–1330 | 258 | 12,069 | JS 语义 / Android UI helper（59 个 `js("...")` val + 包装函数）+ `caaDialogReset`（原 `caaSelectorReset` 上提，方案 §3.2） |
| `src/jsMain/kotlin/ca/kotlin/ca/assist/CAAssistCore.kt` | 383–700 | 329 | 10,898 | `caaShowItemClick` / `caaShowRefresh` / `caaShow` / `caaHide` / `caaParamAdapter` / `caaRefreshCommand` / `caaEditParam` / `caaEditParamEnum` |
| `src/jsMain/kotlin/ca/kotlin/ca/assist/CAAssistDialog.kt` | 265–381 + 701–981 | 436 | 15,095 | 参数编辑器公共逻辑 + `caaEditParamDialogUi/Dialog` + `caaEditParamJSON` |
| `src/jsMain/kotlin/ca/kotlin/ca/assist/CAAssistGeo.kt` | 983–1322 + 1331–1539 | 580 | 18,253 | 坐标编辑器 + 选择器编辑器（去掉已上提的 `caaSelectorReset`） |
| `src/jsMain/kotlin/ca/kotlin/ca/assist/CAAssistComponent.kt` | 1541–1831 | 319 | 10,372 | 组件编辑器（`caaSelectorReset` 调用改成 `caaDialogReset`） |
| `src/jsMain/kotlin/ca/kotlin/ca/assist/CAAssistApi.kt` | 1833–2001 | 196 | 7,300 | `buildCaAssistModule`（五个跨块方法用占位）+ 查询/选择 + `installCaAssistCore` |
| `src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt` | 新写的门面（19 行） | 30 | 1,446 | 保留 `ca.kotlin.ca.buildCaAssistModule()` 这个 FQN，主包在此补齐五块装配（§3 D2） |

搬迁核对：原文件 1,820 行非空行里，未出现在新文件的 **161 行**全部可解释，逐类核对无遗漏：

| 类别 | 行数 |
|---|---:|
| 文件头注释（改成每个文件自己的 header） | 23 |
| `private` → `internal`（公共层 118 + core 6 + `caaSelectorReset` 定义 1） | 125 |
| `caaSelectorReset` 改名后的两处调用 | 2 |
| 五个跨块赋值原 10 行 → 5 行占位（拆行首 5 + 原调用行 5） | 10 |
| `callback2(MapScript.toSource(data))` → `js("MapScript")` | 1 |

除此之外**没有丢任何业务代码**（逐行比对脚本见 §7）。

## 2. 协调器与晚绑定（方案 §6 的落地形态）

- `buildCaAssistModule` 留在 core（`CAAssistApi.kt`），19 个成员里只有五个跨块方法改成占位：

  ```kotlin
  asApi.editParamDialog   = caaUninstalled("editParamDialog")
  asApi.editParamJSON     = caaUninstalled("editParamJSON")
  asApi.editParamPosition = caaUninstalled("editParamPosition")
  asApi.editParamSelector = caaUninstalled("editParamSelector")
  asApi.editComponent     = caaUninstalled("editComponent")
  ```

  占位是 `caaSelf3Js` 生成的 3 参 `function self(a, b, c)`（arity 与真实现一致），调用时 toast
  「参数编辑器尚未加载（xxx）」后返回 `undefined`。和方案 §6.3 的唯一差别：它挂在
  `ca.kotlin.ca.assist` 包里，而 `caaEditParam` 的五个分支本来就是运行时取属性，晚绑定语义不变。

- 装配代码只有一份，两个入口共用：

  ```text
  internal fun installCaAssistDialogOn(a: dynamic)     // 只依赖传进来的 Assist 对象
  fun installCaAssistDialog(ca: dynamic) { installCaAssistDialogOn(ca.Assist) }   // chunk 入口
  ```

  geo / component 同形。主包门面 `buildCaAssistModule()` 也调这三个 `*On`（§3 D2），
  所以「主包全量装配」和「chunk 覆盖」用的是同一份 wrapper 代码，不会两处漂。

- `installCaAssistCore(ca)`：`ca.Assist = buildCaAssistModule()`（方案 §5.2 A 块的 main 表达式，
  包成函数只是为了四个 chunk 走同一条 `--install` 构建路径）。

- `caaSelf3Js` / `self` 缓存语义**一行未改**：wrapper 仍是具名 `function self(a, b, c)`，
  `self.initTextBox / self.refresh / self.editmenu` 等缓存仍挂在函数对象自身上。
  `editParamJSON` 那个原来没有尾随 `js("undefined")` 的 wrapper 也保持原样（有注释标出）。

## 3. 与方案的差异（逐条）

### D1 包名：`ca.kotlin.ca.assist`

方案没规定包名（§5.1 只给了文件）。**必须拆包**，否则主构建失败：公共层 helper 要跨文件使用，
`private` 得改成 `internal`；而 `ca/base/CAAgreement.kt` 在同包 `ca.kotlin.ca` 里有一份同名
`private` 的 `caaTruthy` / `caaObj`，改成 `internal` 后，在 CAAgreement.kt 内部两个候选同时可见：

```text
e: .../CAAgreement.kt:791:13 Overload resolution ambiguity between candidates:
fun caaTruthy(v: dynamic): Boolean
fun caaTruthy(v: dynamic): Boolean
e: .../CAAgreement.kt:786:20 Unresolved reference 'style'.
```

Kotlin 没有「同包但互不遮蔽」的隔离粒度；把六块文件放到子包是最小改动（业务代码一行没动）。
`CAAgreement.kt` 不在写作用域内，因此没去动它。

### D2 主包门面 + 主包装配（保行为）

方案的终态是 §7.3：`CA.kt` 改成 `api.Assist = buildCaAssistStub()`，主包里 assist 代码被 DCE 掉。
**这一步需要改 `CA.kt` 和 manifest，都不在本次写作用域内**（CA.kt 是「不要碰其他现有 CA 文件」）。
如果本次就只留占位，`shellBuildDebug` 出的 APK 里五个编辑器会变成「尚未加载」——那是可见的功能回归。
所以本次取「拆块 + 保行为」的中间态：

`src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt`（19 行，`ca.kotlin.ca` 包）保留 `buildCaAssistModule()` 这个 FQN，
内部 `assembleCaAssistModule()` → `installCaAssistDialogOn/GeoOn/ComponentOn` 补齐五个方法。
主包编译时四块都编进来 → 行为与拆分前一致；lazy chunk 编译时**不编这个文件** → 仍然是
「core 建门面 + B/C/D 覆盖」的方案形态。

集成时按 §6 做两件事（改 CA.kt + 注册 manifest）之后，这个门面文件变成死代码，可以直接删。

### D3 构建方式：同一份源码 + production DCE，不是四个 Gradle 工程

方案 §5.2 设想四份独立工程、各自用 `kotlin.setSrcDirs(...)` 拼出 `common + <part>`。
实际用的是**同一份 `src/jsMain/kotlin/ca/kotlin/ca/assist/` 源码 + 四个不同入口**：

```bash
node scripts/build-lazy-umd.mjs --source src/jsMain/kotlin/ca/kotlin/ca/assist --install installCaAssistCore   --name assist-core   --out split --jar
node scripts/build-lazy-umd.mjs --source src/jsMain/kotlin/ca/kotlin/ca/assist --install installCaAssistDialog --name assist-dialog --out split --jar
# geo / component 同理
```

Kotlin/JS 的 production 编译会按 main 的可达性做 DCE：`installCaAssistCore` 只碰
common+core+api，dialog/geo/component 的顶层函数全被裁掉。证据（同一批产物里解码 `\uXXXX` 后统计）：

| 字符串（只在某一块出现） | core | dialog | geo | component |
|---|---:|---:|---:|---:|
| `使用局部坐标`（坐标编辑器 UI） | 0 | 0 | 1 | 0 |
| `玩家名`（选择器 UI） | 0 | 0 | 3 | 0 |
| `参数编辑器尚未加载`（占位） | 1 | 0 | 0 | 0 |
| `重置参数`（三块共用的字面量） | 2 | 1 | 2 | 1 |

好处：不用维护四个 Gradle 工程的 srcDirs、不会出现「源码和工程配置不一致」；产物也比方案预估小
（见 D6）。代价：**依赖 production DCE**。不带 DCE 的产物会把整份源码编进单块（约 91 KB，
直接超 64 KB 硬线），所以四个 chunk 必须用 `jsProductionExecutableCompileSync` 这条产物线
（`scripts/build-lazy-umd.mjs` 默认就是），不要把 dev 产物拿去打 jar。

### D4 多了 `installCaAssistCore` 和三个 `*On`

方案 §5.2 的 A 块入口是 `--main 'js("CA").Assist = ca.buildCaAssistModule()'`；这里包成
`installCaAssistCore(ca)`，让四块构建命令同形，也方便 manifest/JS 侧统一按「install(CA)」调用。
`*On` 见 §2（主包与 chunk 共用装配代码）。

### D5 `MapScript`：去掉对 `ca.kotlin.core` 的唯一真实依赖

原文件里 `caaEditParamJSON` 用 core 的 `external val MapScript`（`src/jsMain/kotlin/ca/kotlin/core/Interop.kt`）。
方案 §8.1 要求 chunk「不 import core」，而 `scripts/build-lazy-umd.mjs` 只自动剥
`import ca.kotlin.core.*`（显式 import 会直接报错）。改成 `js("MapScript").toSource(...)`
访问同一个宿主全局，行为一致，六块源码里现在没有任何 `ca.kotlin.core` 引用。

### D6 体积比方案预估小

| 块 | 方案预估 | 实测 | 差异 |
|---|---:|---:|---|
| core | 42.9 KB | 33.1 KB | −9.8 |
| dialog | 38.7 KB | 31.8 KB | −6.9 |
| geo | 42.4 KB | 36.3 KB | −6.1 |
| component | 33.9 KB | 23.8 KB | −10.1 |

方案 §4 把每块的公共层记成 21,485 B。实测两件事：

1. **公共层确实整份进块**（方案 §2.2 的判断正确）：另编了一个只引用 `caaObj` 的最小 chunk
   （`--main 'js("CA").x = ca.kotlin.ca.assist.caaObj()'`），产物 7,527 B = UMD 壳 510 B +
   公共层 ~7.0 KB，里面连本块用不到的 `new G.ScrollView` / `new FilterListAdapter` /
   `new java.net.URL` 都在。纯壳的最小 chunk 是 510 B。
2. **但公共层比方案估的小**：7.0 KB 的 init 表 + 各块实际用到的包装函数，块均固定开销约
   11–12 KB，不是 21.5 KB。方案对业务层的逐块体积则估得偏小（它只保证总量 90,910 对得上）。

两者合起来，每块实测比预估小 6–10 KB；四块合计 127,896 B vs 原单块 90,910 B：**+40.7%**
（比方案预估的 +74% 低），多出来的主要是公共层被带四份（方案 §9 已接受的取舍）。

### D7 未改的：`CA.kt`、manifest、cadroid

按写作用域（`src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt`、`src/jsMain/kotlin/ca/kotlin/ca/assist/`、`split/assist-*/`、
`docs/assist-implementation.md`）只动了这些。`CA.kt`、模块清单/manifest、cadroid 的 gradle 都没碰。

## 4. 主包体积账（供集成时对照）

| 状态 | `ca-kotlin.cjs` | 说明 |
|---|---:|---|
| 只留占位（中间态，实测） | 1,777,663 B | 五块业务代码被 DCE 掉，主包里只剩 helper/core/api/占位 |
| 完整装配（本次交付） | 1,813,019 B | 四块都在主包里，行为与拆分前一致；差值 35,356 B 是压缩后的业务代码 + 门面（绝对值会随其它模块的并行改动漂移，看差值即可） |

注意：主包是 webpack production 压缩产物，chunk 是未压缩的 IR 产物，字节数不能直接对比
（90,910 B 的未压缩单块进主包后压到约 35 KB）。按方案 §7.3 把 `CA.kt` 换成 stub 后，主包
应该回到 1.78 MB 那一档。

## 5. 逐块验收证据

### 5.1 体积与 jar

```text
assist-core       js=33,858  jar=171,691  218 class
assist-dialog     js=32,545  jar=171,020  218 class
assist-geo        js=37,133  jar=173,952  220 class
assist-component  js=24,360  jar=130,697  163 class
```

四个 jar 都是 Rhino 1.9.2 `ClassCompiler`（`env.setLanguageVersion(ES6)`、`setOptimizationLevel(9)`）
一次通过。对照：拆分前同一份代码 90,910 B → `IllegalArgumentException: Too big string`
（`ClassCompiler.buildDescriptor`），与方案 §1 的记录一致。

### 5.2 链式安装自检（`split/assist-core/verify-chain.mjs`）

模拟设备端加载顺序（共享 stdlib → core → dialog → geo → component，宿主用全通配 Proxy），检查：

```text
PASS  assist-core / dialog / geo / component 均可执行
PASS  每装一块后 CA.Assist 的 19 个成员齐全、active === false
PASS  editParamDialog / editParamJSON / editParamPosition / editParamSelector / editComponent
      在对应 chunk 装完后不再命中「尚未加载」占位（说明覆盖成功）
PASS  四个 install 可重复执行（幂等），重装后成员仍齐全
PASS  editParamJSON 首次调用后 self.refresh / self.modify 挂在函数对象自身上（缓存语义未变）
```

`scripts/build-lazy-umd.mjs` 自带的 runtime 自检对 B/C/D 会报
`TypeError: Cannot set properties of undefined (setting 'editParamDialog')` —— 那是因为它每次只
加载一块、mock 宿主里没有 `CA.Assist`，正好证明「B/C/D 必须排在 core 之后」。不要误读成产物有问题。

## 6. 还没做的事（按顺序）

0. **流水线顺序：先主构建，再编 chunk。** chunk 的 `kotlin_kotlin.$_$` 索引是按「当前共享 stdlib
   （`build/ca-kotlin/js/packages/ca-kotlin/kotlin/kotlin-kotlin-stdlib.js`，由主包的 DCE 结果决定）」
   重映射的。主包任何改动都可能改变这张表，所以 **改完主包要重编四个 chunk**（本次收尾就重编过一次：
   主包重建后 stdlib 时间戳从 21:30 变到 21:40，chunk 已按新表重出）。顺序反了虽然不一定立刻报错，
   但可能出现静默错绑。

1. **`CA.kt` 换 stub + 删门面**（方案 §7.3，需要改 `CA.kt`，不在本次写作用域）：（方案 §7.3，需要改 `CA.kt`，不在本次写作用域）：
   去掉 `api.Assist = buildCaAssistModule()`，改成极小占位（`{ active:false, show:{}, hide:{} }`），
   同时删掉 `src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt`；主包会由 1.81 MB 回到约 1.78 MB。
2. **manifest 注册四个 chunk**（方案 §7.4），顺序固定 `assist-core → assist-dialog → assist-geo →
   assist-component`，产物就在：

   ```text
   split/assist-core/assist-core.js            33,858 B
   split/assist-dialog/assist-dialog.js        32,545 B
   split/assist-geo/assist-geo.js              37,133 B
   split/assist-component/assist-component.js  24,360 B
   ```

   改完后 `CA.Assist` 由 chunk 提供（每个 chunk 的 main 也会对 `globalThis.CA` 执行一次 install）。
3. **真机 smoke**（方案 §8.2 的六条编辑路径）+ 日志确认四块都 loaded。
4. 可选 P2（方案 §9）：把公共层 59 个 `val XJs = js(...)` 收成单个 `js("({...})")` 对象，
   四块各再省约 11 KB；当前 36.3 KB 的最大块还不需要。

## 7. 复现 / 复核命令

```bash
cd /home/forest/StudioProjects/CA
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64
export ANDROID_HOME=/home/forest/Android/Sdk

# 主构建
node ./tools/main.mjs shellBuildDebug
ls -la build/outputs/debugApk/app-debug.apk

# 四块 lazy UMD + jar
for b in core dialog geo component; do
  n=$(python3 -c "print('$b'.capitalize())")
  node scripts/build-lazy-umd.mjs --source src/jsMain/kotlin/ca/kotlin/ca/assist \
      --install "installCaAssist$n" --name "assist-$b" --out split --jar
done

# 体积
wc -c split/assist-*/assist-*.js

# 链式安装自检
node split/assist-core/verify-chain.mjs

# 搬迁完整性核对（原文件 1,820 行非空行，未出现行只应有 153 行：文件头/改名/占位）
git show HEAD:src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt > /tmp/CAAssistModule.kt.orig   # 拆分前的原始文件
python3 - <<'PY'
import pathlib
orig = pathlib.Path('/tmp/CAAssistModule.kt.orig').read_text().split('\n')
new = [l for p in pathlib.Path('src/jsMain/kotlin/ca/kotlin/ca/assist').glob('*.kt') for l in p.read_text().split('\n')]
newset = {l.rstrip() for l in new}
missing = [(i, l.rstrip()) for i, l in enumerate(orig, 1) if l.strip() and l.rstrip() not in newset]
print(len(missing), '行未出现在新文件里')
for i, l in missing: print(f'{i:5d}| {l}')
PY
```

## 8. 风险

| # | 风险 | 影响 | 现状 / 缓解 |
|---|---|---|---|
| R1 | 主包仍是全量装配（1.81 MB），没走到方案 §7.3 的「主包 DCE 掉 assist」 | 低（体积目标未达成，功能正常） | 本次刻意保行为；§6 第 1、2 步做完就回归方案终态 |
| R2 | 集成窗口期会出现「主包全量 + chunk 全量」双份代码 | 低 | chunk install 幂等，覆盖后行为正确；集成完删门面文件即消失 |
| R3 | chunk 构建依赖 production DCE；不带 DCE 的产物会把整份源码编进单块（约 91 KB，直接超线） | 中 | 只用 `--source src/jsMain/kotlin/ca/kotlin/ca/assist` 的 production 产物（`jsProductionExecutableCompileSync`）；体积门禁 ≤45 KB，某块突然变大先查是不是有新的跨块静态引用让 DCE 失效 |
| R4 | B/C/D 先于 core 加载会 `TypeError: Cannot set properties of undefined` | 中 | core 占位只是兜底（防 undefined is not a function），manifest 顺序必须 A→B→C→D；方案 §6.5 的合并式安装未做 |
| R5 | 这次只在 Node 模拟宿主上验证，没上真机 | 中 | `_init_properties` / DCE / 晚绑定都是编译期+加载期语义；六个编辑路径的真机 smoke 见 §6 第 3 步 |
| R6 | 64 KB 仍是经验线，ClassCompiler 源码不在本仓 | 低 | 最大块 36.3 KB，余量 27.6 KB；四块 jar 都实测通过 |
| R8 | chunk 产物的 stdlib 索引与主包共享 stdlib 绑定，主包重编后不同步会静默错绑 | 中 | §6 第 0 步：主构建之后重编 chunk；`split/assist-core/verify-chain.mjs` 跑一遍能发现调用级异常 |
| R7 | `ca/base/CAAgreement.kt` 里那几个同名 private helper 将来若被改成 internal，会重新撞上公共层命名 | 低 | 公共层已隔离到 `ca.kotlin.ca.assist` 包，撞不到；除非有人把两处挪进同包 |
