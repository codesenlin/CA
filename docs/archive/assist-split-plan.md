# CA.Assist 拆分方案（90.9 KB → 4 块，每块 ≤ 43 KB）

> 任务：task-3（只读分析，未改动 `src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt`）。
> 现状：`src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt` 2001 行 / 69,177 B 源码，去掉 `ca.kotlin.core.*` import、补
> `Shim.kt`（`android` / `MapScript` / `com`）后可单独编译，lazy UMD **90,910 B**，
> ClassCompiler 失败：`IllegalArgumentException: Too big string`（`ClassCompiler.buildDescriptor`）。
> 目标：拆成 2–4 个 ≤64 KB chunk，每块能独立 ClassCompiler → jar。

## 0. 结论

拆 **4 块**，全部远低于 64 KB：

| chunk | 内容 | 源码字节 | 预计 JS | 预计 jar 状态 |
|---|---|---:|---:|---|
| `split/assist-core.js` | 公共 helper + show/hide/刷新/分派 + 查询 + `buildCaAssistModule` | 27,389 | **≈42.9 KB** | 目标通过 |
| `split/assist-dialog.js` | 通用参数对话框 + JSON 编辑 | 24,198 | **≈38.7 KB** | 目标通过 |
| `split/assist-geo.js` | 坐标编辑 + 选择器编辑 | 28,034 | **≈42.4 KB** | 目标通过 |
| `split/assist-component.js` | 组件参数编辑 | 20,168 | **≈33.9 KB** | 目标通过 |

四点关键判断：

1. **压垮 ClassCompiler 的不是某个业务大字符串。** 90.9 KB 产物里最长的字符串常量只有
   167 B，源文件最长行 108 字符；而 78–96 KB 的块全部报 `Too big string`、62.5–64 KB 的块
   能过。证据指向「ClassCompiler 按整块合成/描述时产生的大串」，所以只能靠**降整块体积**解决，
   删个别长字符串没有用（详见 §1）。
2. **公共 helper 层（L34–263）本身占 21,485 B（产物的 23.6%）**，且因为
   `_init_properties_CAAssistModule_kt__ts432l` 是一个整函数、把所有 `js("...")` 顶层 val 一次性
   赋值，DCE 无法按需裁剪。每个 chunk 必须各带一份 → 4 块合计约 158 KB（比现在大 74%），
   但**每块都小**，这正是 jar 化要的（取舍见 §9）。
3. **协调器可以保留在 core 块**：`caaEditParam` 是按 `e.param.type` 在运行时查
   `asApi.editParamXxx` 的，所以那 5 个跨块方法天然支持「先留占位、后由 B/C/D 覆盖」的晚绑定，
   不需要改调用点，也不需要 registry。
4. 唯一一条「非 helper 的跨组依赖」是 `COMPONENT → caaSelectorReset`（8 行），把它上提到
   COMMON 即可消除（§3）。

## 1. 实测与硬约束

### 1.1 本次实测

```text
源文件      src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt            2,001 行 / 69,177 B
lazy 工程   /tmp/lazy-assist（去 core import + Shim.kt）
产物        /tmp/lazy-assist/build/js/packages/lazy-assist/kotlin/lazy-assist.js   90,910 B
            （compileSync 产物同尺寸）
ClassCompiler  java.lang.IllegalArgumentException: Too big string
               at ClassCompiler.buildDescriptor(...)
```

### 1.2 历史边界（docs 里已记录 + 本次）

| chunk | JS | jar / ClassCompiler |
|---|---:|---|
| ca/base/main | 62.5 KB | ✅ 679 class |
| ca/settings | 64 KB | ✅ 668 class |
| ca/idlist | 59.1 KB | ✅ 306 class |
| ca/favorite | 72 KB | 只验了真机加载，未报 jar 结果 |
| ca/batch | 78–80 KB | ❌ `Too big string` |
| ca/base 整组 | 96 KB | ❌ `Too big string` |
| ca/assist（本次） | 90.9 KB | ❌ `Too big string` |

→ 经验安全线就是 **64 KB**；62.5 / 64 KB 能过，78 KB 起就挂。本方案把每块压到 **≤43 KB**，
相对 64 KB 留 21 KB（33%）余量。

### 1.3 为什么不是「删大字符串」的活

在 90,910 B 产物里扫所有引号字面量，最大 167 B（第二 84 B）；源文件 2001 行里最长行 108 字符。
也就是说：**单条字符串常量离 64 KB 差两个数量级**，但 ClassCompiler 仍然报 `Too big string`。
所以那个超限的串只能是 ClassCompiler 自己按整块合成的东西（描述符/类源串一类）。
`docs/shared-runtime-plan.md` 把约束写成「单 UTF-8 常量 ≤64K」是同一现象的另一面。

结论：

- 不要花时间找「哪个业务字符串太大」——找不到，也没有。
- 验收只看**整块产物体积**：`wc -c` + ClassCompiler 结果。
- 目标线定 **≤45 KB/块**，硬线 64 KB。

### 1.4 大字符串 / 大函数排查（对应 lead 的补充要求）

| 疑似诱因 | 实测 | 结论 |
|---|---|---|
| 某个超长字符串常量 | 90,910 B 产物里最大的引号字面量 **167 B**；源文件最长行 108 字符 | 不存在 |
| 某个大函数 → 单方法字节码 >64K | 最大 JS 函数 `caaEditParamDialogUi` **5,525 B**（按 1:1.2–1.5 估算字节码约 6.6–8.3 KB） | 不存在 |
| 122 个 lambda / 297 个顶层函数抬高「整块描述符」 | 未知权重，但 62.5/64 KB 的块也是几百函数 | 不是主因 |
| **整块 JS 体积** | **90,910 B** | **← 唯一超限项** |

所以本次的「大字符串风险」不是业务字符串，而是 **chunk 级**的：只要单块 ≤64 KB 就不触发，
单块内部不存在会被挑出来的大字面量。拆块后每块 33.9–42.9 KB，最大的单函数仍是 5,525 B，
不会因为拆分而新增方法/常量维度的问题。

## 2. 现状剖面

### 2.1 规模

```text
顶层声明        170 个（169 个 private + 1 个 public buildCaAssistModule）
生成 JS 顶层函数 297 个（含 122 个 $lambda 与 60 个 helper 的 get_ 包装器）
最大单函数      caaEditParamDialogUi  5,525 B（远小于 64 KB，单方法风险可忽略）
```

### 2.2 三层结构

| 层 | 行号 | 源字节 | 生成 JS | 说明 |
|---|---|---:|---:|---|
| helper 层 | 34–263 | 10,791 | **21,485** | JS 语义 helper + Android UI helper（118 个声明：59 个 `js("...")` val + 59 个包装函数） |
| 业务层 | 265–1831 | 50,471 | 59,056 | 对话框 / 坐标 / 选择器 / 组件四套编辑器 |
| 协调器 + 查询 | 1833–2001 | 6,154 | 9,009 | `buildCaAssistModule` + 5 个查询/选择函数 |
| UMD 壳 + Shim | — | — | 1,360 | 每个产物固定约 1.0 KB |

`_init_properties_CAAssistModule_kt__ts432l` 一个函数 5,457 B：所有 `js("...")` 顶层 val 的
赋值都堆在里面。只要块里用到任意一个 helper，这个整函数就不能被 DCE → **helper 层必然整份
进每个 chunk**。这是 §9 取舍的核心数字。

### 2.3 最大的函数（按源码字节）

| 函数 | 行号 | 行数 | 源字节 | 生成 JS |
|---|---|---:|---:|---:|
| `caaEditParamDialogUi` | 703–888 | 186 | 6,879 | 5,525 |
| `caaEditParamSelectorUi` | 1367–1522 | 156 | 5,178 | 3,765 |
| `caaEditParamPositionUi` | 1026–1149 | 124 | 4,256 | 3,601 |
| `caaEditComponentUi` | 1697–1814 | 118 | 4,187 | 3,084 |
| `buildCaAssistModule` | 1835–1910 | 76 | 2,855 | 1,506 |
| `caaShow` | 483–545 | 63 | 2,518 | 131 + lambda 2,611 |
| `caaEditParamJSON` | 909–981 | 73 | 2,282 | 1,283 |
| `caaShowRefresh` | 426–481 | 56 | 1,935 | 1,682 |
| `caaParamAdapter` | 563–606 | 44 | 1,739 | 1,693 |
| `caaSelectorEditLabel` | 1170–1214 | 45 | 1,455 | 867 |
| `caaComponentAddParam` | 1573–1617 | 45 | 1,426 | 653 + lambda |

单个大函数只是分布不均，**没有任何一个函数接近 64 KB**；切分依据是功能边界，不是函数大小。

## 3. 引用关系

### 3.1 `buildCaAssistModule` 的 19 个成员

| API 成员 | 行 | 实现 | 归属 |
|---|---:|---|---|
| `active` | 1838 | 字段 | core |
| `show` | 1839 | `caaShow` | core |
| `hide` | 1843 | `caaHide` | core |
| `paramAdapter` | 1847 | `caaParamAdapter` | core |
| `refreshCommand` | 1850 | `caaRefreshCommand` | core |
| `editParam` | 1854 | `caaEditParam`（分派器） | core |
| **`editParamDialog`** | **1858–1861** | `caaEditParamDialog` | **dialog** |
| `editParamEnum` | 1862 | `caaEditParamEnum` | core |
| **`editParamJSON`** | **1866–1868** | `caaEditParamJSON` | **dialog** |
| **`editParamPosition`** | **1869–1872** | `caaEditParamPosition` | **geo** |
| **`editParamSelector`** | **1873–1876** | `caaEditParamSelector` | **geo** |
| `smallVMaker` | 1877 | 内联 | core |
| `smallVBinder` | 1885 | 内联 | core |
| `getParamType` | 1889 | `caaGetParamType` | core |
| `formatPattern` | 1890 | `caaFormatPattern` | core |
| `getPatternDescription` | 1893 | `caaGetPatternDescription` | core |
| `chooseCommand` | 1896 | `caaChooseCommand` | core |
| `choosePatterns` | 1900 | `caaChoosePatterns` | core |
| **`editComponent`** | **1904–1907** | `caaEditComponent` | **component** |

### 3.2 调用图（组间）

```text
                  ┌──────────────────────────────┐
                  │ COMMON  L34-263（helper 层） │
                  └──────────────▲───────────────┘
                                 │ 被所有组引用
   ┌─────────┐   ┌─────────┐   ┌─────────┐   ┌───────────┐
   │ CORE    │   │ DIALOG  │   │ GEO     │   │ COMPONENT │
   │ 8 函数  │   │14 函数  │   │13 函数  │   │ 10 函数   │
   └────▲────┘   └────▲────┘   └────▲────┘   └─────▲─────┘
        │             │             │              │
        └─────────────┴──────┬──────┴──────────────┘
                             │
                    ┌────────┴─────────┐
                    │ API  buildCaAssistModule │
                    └──────────────────┘
```

静态扫描结果（按行区间归属函数、再匹配标识符）：

| 组 | 对外引用 |
|---|---|
| COMMON | 0 |
| CORE | 28 个，全部是 COMMON helper |
| DIALOG（两段） | 17 + 37 个；其中 37 里 26 个是 COMMON，11 个是同块 `caaInitTextBox` 等 |
| POSITION | 22 个，全部是 COMMON |
| SELECTOR | 25 个，全部是 COMMON |
| COMPONENT | 21 个，其中 20 个 COMMON，**1 个是 `caaSelectorReset`（SELECTOR）** |
| API | 28 个：17 个 COMMON + 11 个各块实现（分派器的目标） |

**唯一需要处理的跨组依赖**：`caaEditComponentUi`（1783 行）调用 `caaSelectorReset`。
把 `caaSelectorReset`（1323–1330，204 B JS）上提到 COMMON 并改名 `caaDialogReset`，
选择器块和组件块各用一份即可（行为完全一致：`try { onReset(); popup.exit() } catch { erp }`）。
`caaPositionReset`（985–992）只被坐标块使用，留在原地。

### 3.3 其它调用点

- `caaEditParam`（626–654）按 `e.param.type` 调 `asApi.editParamDialog / editParamJSON /
  editParamEnum / editParamPosition / editParamSelector` —— **运行时查表**，这是晚绑定的基础。
- `caaEditParamJSON`（969 行）调 `asApi.editComponent` —— dialog → component 的跨块边。
- 选择器/组件 UI 里调 `asApi.editParam` —— geo/component → core 的边。
- 外部调用方（全仓 grep）：`CAMain.kt` 用 `Assist.active / show / hide`；
  `src/jsMain/kotlin/ca/kotlin/ca/intellisense/IntelliSenseCore.kt`（原 `CAIntelliSenseModule.kt:2284`）用 `Assist.editParamJSON`；`CAFavorite.kt:667` 用 `Assist.hide`。
  全部都是**调用时取属性**，没有缓存对象引用 → 替换/挂载法安全。

## 4. 拆分边界（4 块）

### A. `split/assist-core.js` —— 门面块（必须最先加载）

| 段 | 行号 | 源字节 | JS | 函数 |
|---|---:|---:|---:|---|
| COMMON | 34–263 | 10,791 | 21,485 | 59 个 helper val + 59 个包装函数（+ 上提的 `caaDialogReset`） |
| CORE | 383–700 | 10,444 | 11,429 | `caaShowItemClick`(385) `caaShowRefresh`(426) `caaShow`(483) `caaHide`(547) `caaParamAdapter`(563) `caaRefreshCommand`(608) `caaEditParam`(626) `caaEditParamEnum`(656) |
| API | 1833–2001 | 6,154 | 9,009 | `buildCaAssistModule`(1835) `caaGetParamType`(1914) `caaFormatPattern`(1935) `caaGetPatternDescription`(1947) `caaChooseCommand`(1957) `caaChoosePatterns`(1979) |
| 合计 | | 27,389 | 41,923 | + 壳 ≈ **42.9 KB** |

### B. `split/assist-dialog.js` —— 通用参数对话框

| 段 | 行号 | 源字节 | JS | 函数 |
|---|---:|---:|---:|---|
| COMMON | 34–263 | 10,791 | 21,485 | 同上 |
| DIALOG 公共 | 265–381 | 3,787 | 4,266 | `caaInitTextBox`(267) `caaInitListener`(282) `caaDialogIntText`(300) `caaDialogUintText`(308) `caaDialogFloatText`(316) `caaDialogCustomText`(324) `caaDialogPlainText`(331) `caaRelativeGetText`(335) `caaRelativeSetText`(349) `caaParamDialogOk`(356) `caaParamFilterText`(373) |
| DIALOG UI | 701–981 | 9,620 | 11,975 | `caaEditParamDialogUi`(703) `caaEditParamDialog`(890) `caaEditParamJSON`(909) |
| 合计 | | 24,198 | 37,726 | + 壳 ≈ **38.7 KB** |

> `caaEditParamEnum`（656–699，719 B JS）放 core：它只依赖 `js("CA").IntelliSense` 和
> `Common.showListChooser`，放 core 可以让枚举编辑不受 B 块加载状态影响，也把 B 块再压小一点。

### C. `split/assist-geo.js` —— 坐标 + 选择器

| 段 | 行号 | 源字节 | JS | 函数 |
|---|---:|---:|---:|---|
| COMMON | 34–263 | 10,791 | 21,485 | 同上（含上提的 `caaDialogReset`） |
| POSITION | 983–1169 | 5,882 | 5,977 | `caaPositionReset`(985) `caaPositionOk`(994) `caaEditParamPositionUi`(1026) `caaEditParamPosition`(1151) |
| SELECTOR | 1170–1539 | 11,361 | 13,979 | （含待上提的 `caaSelectorReset` 1323–1330）`caaSelectorEditLabel`(1170) `caaSelectorCheckPar`(1216) `caaSelectorRefresh`(1222) `caaSelectorAddParam`(1232) `caaSelectorEditParam`(1270) `caaSelectorAdapter`(1278) `caaSelectorOk`(1332) `caaEditParamSelectorUi`(1367) `caaEditParamSelector`(1524) |
| 合计 | | 28,034 | 41,441 | + 壳 ≈ **42.4 KB** |

> C 的合计是「上提前」口径：`caaSelectorReset` 上提后 C 减 204 B，四个块的 COMMON 各加 204 B，
> 对每块体积的影响 <0.2%。

### D. `split/assist-component.js` —— 组件编辑器

| 段 | 行号 | 源字节 | JS | 函数 |
|---|---:|---:|---:|---|
| COMMON | 34–263 | 10,791 | 21,485 | 同上 |
| COMPONENT | 1541–1831 | 9,377 | 11,430 | `caaComponentExtendComponent`(1543) `caaComponentGetJSON`(1560) `caaComponentRefresh`(1569) `caaComponentAddParam`(1573) `caaComponentEditParam`(1619) `caaComponentVmaker`(1635) `caaComponentVbinder`(1668) `caaComponentOk`(1673) `caaEditComponentUi`(1697) `caaEditComponent`(1816) |
| 合计 | | 20,168 | 32,915 | + 壳 ≈ **33.9 KB** |

### 边界总览

```text
A core       L34-263 + L383-700 + L1833-2001   42.9 KB
B dialog     L34-263 + L265-381 + L701-981     38.7 KB
C geo        L34-263 + L983-1539               42.4 KB
D component  L34-263 + L1541-1831              33.9 KB
```

行区间连续、无遗漏：383–700 / 265–381 / 701–981 / 983–1539 / 1541–1831 / 1833–2001，
只剩 1–33（文件头注释）和分节注释/空行：263–265、381–383、700–701、981–983、1539–1541、1831–1833。

> 尺寸口径：先按行区间统计源码字节，再用整文件实测比值校准；并用生成的 297 个 JS 函数
> 逐个归属（含 `$lambda` 与 `get_` 包装器）交叉验证。预计误差 ±10%。**真实数字以每块
> `wc -c` 为准**（§8）。

## 5. 源文件落位与构建工程

### 5.1 源码（建议）

```text
src/jsMain/kotlin/ca/kotlin/ca/assist/
  CAAssistCommon.kt      L34-263    helper + caaDialogReset（从 L1323 上提）
  CAAssistCore.kt        L383-700   show/hide/刷新/分派/enum
  CAAssistDialog.kt      L265-381 + L701-981
  CAAssistGeo.kt         L983-1539
  CAAssistComponent.kt   L1541-1831
  CAAssistApi.kt         L1833-2001 buildCaAssistModule + 查询/选择（install 函数可放这里，也可放各自块文件）
```

`CAAssistApi.kt` 里不再有跨块实现；三个 install 函数（`installCaAssistDialog` /
`installCaAssistGeo` / `installCaAssistComponent`）放在各自块的源文件里更内聚，二选一均可。

### 5.2 四个 split 工程

照 `/tmp/lazy-assist` 的形态复制四份（每份独立 `settings.gradle.kts` + `build.gradle.kts`）：

```kotlin
kotlin {
    js(IR) { browser(); binaries.executable() }
    sourceSets { getByName("jsMain") {
        kotlin.setSrcDirs(listOf("../../src/jsMain/kotlin/ca/kotlin/ca/assist/common", "../../src/jsMain/kotlin/ca/kotlin/ca/assist/<part>", "src"))
    } }
}
```

每份 `src/`：

```kotlin
// Shim.kt —— 与 /tmp/lazy-assist/src/Shim.kt 相同
package ca.kotlin.ca
val android: dynamic = js("android")
val MapScript: dynamic = js("MapScript")
val com: dynamic = js("com")
```

```kotlin
// Main.kt —— A
package ca.kotlin.assist.core
import ca.kotlin.ca.buildCaAssistModule
fun main() { js("CA").Assist = buildCaAssistModule() }
```

```kotlin
// Main.kt —— B / C / D
package ca.kotlin.assist.dialog
import ca.kotlin.ca.installCaAssistDialog
fun main() { installCaAssistDialog(js("CA")) }
```

注意：`CAAssistCommon.kt` 会被四个块各编一次（**必然重复 21.5 KB**，见 §9）。
不要试图把它做成第五个共享块——那要走 `globalThis` 动态查表，每次 helper 调用多一层属性查找，
且会变成 5 块，超出本轮「2–4 块」的范围。

## 6. 协调器怎么拆、怎么桥接

### 6.1 保留 vs 移出

`buildCaAssistModule`（1835–1910）**留在 core**，只改 5 处赋值（行号即上表加粗项）：

| 行号 | 现在 | 改成 |
|---|---|---|
| 1858–1861 | `asApi.editParamDialog = caaSelf3Js { ... caaEditParamDialog(...) }` | core 里留占位；B 的 install 覆盖 |
| 1866–1868 | `asApi.editParamJSON = caaSelf3Js { ... }` | 同上 |
| 1869–1872 | `asApi.editParamPosition = caaSelf3Js { ... }` | core 里留占位；C 的 install 覆盖 |
| 1873–1876 | `asApi.editParamSelector = caaSelf3Js { ... }` | 同上 |
| 1904–1907 | `asApi.editComponent = caaSelf3Js { ... }` | core 里留占位；D 的 install 覆盖 |

其余 14 个成员原样保留（`smallVMaker` / `smallVBinder` 也留 core：dialog 块通过
`asApi.smallVMaker` 用它，走的是同一张表）。

### 6.2 为什么可以晚绑定

`caaEditParam` 的 5 个分支都是**调用时才取属性**：

```kotlin
} else if (caaLooseEq(type, "position")) {
    asApi.editParamPosition(e, callback, onReset)     // 626-654，运行时查表
}
```

所以「core 先建对象 → B/C/D 后覆盖方法」与原来的行为完全等价；没有闭包捕获，也没有缓存引用。

### 6.3 占位（防加载顺序错）

```kotlin
/** 跨块方法在对应 chunk 安装前的占位，避免 undefined is not a function。 */
private fun caaUninstalled(name: String): dynamic = caaSelf3Js {
        _self: dynamic, _a: dynamic, _b: dynamic, _c: dynamic ->
    js("Common").toast("参数编辑器尚未加载（" + name + "）")
    js("undefined")
}
```

在 `buildCaAssistModule` 里：

```kotlin
asApi.editParamDialog   = caaUninstalled("editParamDialog")
asApi.editParamJSON     = caaUninstalled("editParamJSON")
asApi.editParamPosition = caaUninstalled("editParamPosition")
asApi.editParamSelector = caaUninstalled("editParamSelector")
asApi.editComponent     = caaUninstalled("editComponent")
```

占位必须是 `caaSelf3Js` 生成的 3 参 `function self(...)`：`editParam*` 系列靠函数对象自身
缓存 `self.initTextBox` / `self.refresh` / `self.editmenu` 等（原实现的「一次性初始化守卫」），
arity 和 `self` 语义都得保持一致。

### 6.4 install 函数（B / C / D）

```kotlin
// CAAssistDialog.kt
fun installCaAssistDialog(ca: dynamic) {
    val a = ca.Assist
    a.editParamDialog = caaSelf3Js { self: dynamic, e: dynamic, callback: dynamic, onReset: dynamic ->
        caaEditParamDialog(a, self, e, callback, onReset)
        js("undefined")
    }
    a.editParamJSON = caaSelf3Js { self: dynamic, e: dynamic, callback: dynamic, onReset: dynamic ->
        caaEditParamJSON(a, self, e, callback, onReset)   // 原实现无尾随 js("undefined")，保持一致
    }
}
```

```kotlin
// CAAssistGeo.kt
fun installCaAssistGeo(ca: dynamic) {
    val a = ca.Assist
    a.editParamPosition = caaSelf3Js { self: dynamic, e: dynamic, callback: dynamic, onReset: dynamic ->
        caaEditParamPosition(a, self, e, callback, onReset)
        js("undefined")
    }
    a.editParamSelector = caaSelf3Js { self: dynamic, e: dynamic, callback: dynamic, onReset: dynamic ->
        caaEditParamSelector(a, self, e, callback, onReset)
        js("undefined")
    }
}
```

```kotlin
// CAAssistComponent.kt
fun installCaAssistComponent(ca: dynamic) {
    val a = ca.Assist
    a.editComponent = caaSelf3Js { self: dynamic, e: dynamic, callback: dynamic, onReset: dynamic ->
        caaEditComponent(a, self, e, callback, onReset)
        js("undefined")
    }
}
```

要点：

- 三个 install **幂等**（重复执行只是重新赋值同一个对象上的方法），manifest 重载/热修不会积累状态。
- `a` 就是 `ca.Assist`，原函数签名第一参 `asApi` 原样传入 → 业务函数体**一行不用改**。
- 每次 install 会新建 wrapper，`self` 上的缓存随之重建——只在加载时发生一次，可接受；
  如果将来支持「卸载再加载」，需要额外清缓存，当前不在范围。

### 6.5 加载顺序

```text
assist-core  →  assist-dialog  →  assist-geo  →  assist-component
```

- A 必须最先：B/C/D 的 install 都要求 `CA.Assist` 已存在。
- 加固（可选）：A 的 `main` 不整体替换，而是把新对象合并到已有 `CA.Assist` 上
  （`js("function (t, s) { for (var k in s) t[k] = s[k]; }")`），这样即使 B/C/D 先到，
  覆盖也落在同一个对象上，不会因 A 后到替换对象而丢失。代价是 `CA.Assist` 里会留着 stub 的
  `active/show/hide` 被覆盖后的结果，无副作用。
- B→D 的边（`caaEditParamJSON` → `asApi.editComponent`）只在用户点开 JSON/组件编辑器时触发，
  四个块同一批加载完就够了，不要求 D 在 B 之前。
- C 内部的 SELECTOR→POSITION 没有互相调用，只有共享 helper。

## 7. 集成步骤

1. **源码重排**：按 §5.1 拆文件、`caaSelectorReset` → COMMON `caaDialogReset`。此步不改变主包产物
   行为（还是同一份代码一起编译），先跑一遍回归最稳。
2. **建四个 split 工程**，产物落到 `split/assist-*.js`。
3. **`CA.kt` 改两行**（`installCaStartup` 在 15–24 行，Assist 赋值在 19 行）：

   ```kotlin
   // 移除： api.Assist = buildCaAssistModule()
   api.Assist = buildCaAssistStub()   // 极小占位：{ active:false, show:{}, hide:{} }
   ```

   `buildCaAssistStub()` 建议放在 `CA.kt` 或 `CAMain.kt`，返回
   `{ active:false, show:{}, hide:{} }`；`buildCaAssistModule()` 的调用点从主包消失后，
   主包里的 assist 代码会被 DCE 掉（预期 `ca-kotlin.cjs` 减 ≈90 KB，需实测）。
4. **manifest**：

   ```text
   script manifest core=script.cjs
                   lazy=[split/assist-core.js, split/assist-dialog.js,
                         split/assist-geo.js, split/assist-component.js]
   ```

5. **`CAMain` 不用改**：`api.Assist.active / show / hide` 在占位上都是安全的空操作；
   等 A 加载后整体替换成真对象。全仓已确认没有缓存 `CA.Assist` 对象引用的地方（§3.3）。
6. 若首屏交互早于 lazy 批加载，可选把 `assist-core` 提到「先于首屏的 lazy 槽」；
   42.9 KB 的体积允许这么做，B/C/D 仍然延迟。

## 8. 验收

### 8.1 硬验收（逐块）

| 项 | 标准 |
|---|---|
| 产物体积 | `wc -c` ≤ 64 KB（目标 ≤45 KB） |
| ClassCompiler | 每块单独 → jar 成功，无 `Too big string` |
| 方法/常量 | 单方法 ≤64K、单 UTF-8 常量 ≤64K（本文件最大函数 5,525 B，预期无风险，仍逐块记录） |
| 独立性 | 每块只依赖 `CA` / `Common` / `G` / `android` 等运行时全局，不 import core |

复现命令（以 core 为例）：

```bash
./gradlew -p split/assist-core jsBrowserProductionWebpack
wc -c split/assist-core/build/js/packages/assist-core/kotlin/assist-core.js
```

### 8.2 真机 smoke（6 条编辑路径全过）

```text
1 参数类型 int/uint/float/custom/plain → 通用对话框（B），含 suggestion 过滤列表
2 relative → 对话框 + 相对坐标勾选（B）
3 nbt / json → JSON 编辑菜单（B）→ 组件入口（D）
4 position → 坐标编辑器（C），含「使用局部坐标」联动
5 selector → 选择器编辑器（C），含玩家名输入、@p/@a 合法性提示
6 component（json + component）→ 组件编辑器（D），含添加/删除/重置
另外：命令面板 show / 参数列表 paramAdapter / refreshCommand（A）
```

日志确认：

```text
lazy chunk loaded: split/assist-core.js
lazy chunk loaded: split/assist-dialog.js
lazy chunk loaded: split/assist-geo.js
lazy chunk loaded: split/assist-component.js
```

### 8.3 回归重点

- 同一个对话框**打开→取消→再打开**：验证 `self.initTextBox` / `self.refresh` / `self.editmenu`
  缓存语义没变。
- 选择器 / 组件里的「重置参数」：验证 `caaDialogReset` 上提后两处都正常。
- `CA.IntelliSense` 里编辑 JSON 参数（`Assist.editParamJSON`）与组件参数（`editComponent`）联通。
- 冷启动：对比 `Script Compiled in` 与首屏时间；主包应因 DCE 变小。

## 9. 备选方案与取舍

| 方案 | 块数 | 最大块 | 合计 | 评价 |
|---|---:|---:|---:|---|
| **本方案（4 块）** | 4 | **42.9 KB** | ≈158 KB | 推荐：余量 21 KB，边界干净 |
| 3 块：core / dialog / geo+component | 3 | 53.9 KB | ≈135 KB | 少一个文件、少 21.5 KB 重复，但最大块离 64 KB 只剩 10 KB，增长一次就危险 |
| 2 块：core / 其余 | 2 | 70.1 KB | — | ❌ 超限，不可行 |
| 共享 COMMON 第 5 块 | 5 | ~22.5 KB | ≈94.5 KB | 需要 `globalThis.caa = {...}` 动态查表；helper 调用全部变属性查找，且超出 2–4 块范围 |
| **P2**：COMMON 合并成单个 `js("({...})")` | 4 | ~31.9 KB | ≈118 KB | 把 59 个 `val XJs = js(...)` 收成一个对象，估计每块再省 ~11 KB；不动业务代码，机械改动；**不是过线必需**，留给将来涨体积时用 |

3 块的边界（供对比）：A core 42.9 / B dialog 38.7 / C geo+component 53.9。

## 10. 风险

| # | 风险 | 影响 | 缓解 |
|---|---|---|---|
| R1 | 64 KB 边界是经验值，ClassCompiler 不在本仓、无法读源码确认 `Too big string` 的确切来源 | 中 | 每块 ≤43 KB，留 33% 余量；逐块跑 ClassCompiler 记录 class 数；若仍失败，先上 §9 的 P2 压缩 |
| R2 | COMMON 4 份重复，总产物 ≈158 KB（+74%） | 低 | 只影响总体积，不影响单块过线；主包 DCE 后总量反而下降 |
| R3 | 加载顺序错 / 某块缺载时调用 → `undefined is not a function` | 中 | core 留 `caaUninstalled` 占位；manifest 固定 A→B→C→D；A 可改为合并式安装（§6.5）；smoke 覆盖 6 条路径 |
| R4 | 首屏交互早于 lazy 批 → `CA.Assist` 还是 stub | 低 | stub 的 `active/show/hide` 是安全空操作；必要时把 `assist-core` 提前 |
| R5 | 拆分时误改 wrapper / 丢掉 `self` 缓存语义 | 中 | 只搬 5 段赋值，保持 `caaSelf3Js` 与尾随 `js("undefined")` 原样；回归「打开→取消→再打开」 |
| R6 | 新增 helper 或编辑器代码后单块重新逼近 64 KB | 中 | 目标线 45 KB；超过 50 KB 就按 §4 的边界再切（dialog 可再拆 JSON / 通用两段） |
| R7 | `CAAssistCommon.kt` 同时被主包与四个块编译，同名顶层声明冲突 | 低 | 各块是独立编译单元；主包 DCE 后不再引用；`private` 顶层声明文件内可见，不冲突 |

---

### 附：本方案怎么算出来的（可复核）

1. `wc -l -c src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt` → 2,001 行 / 69,177 B。
2. 实测 `/tmp/lazy-assist` 产物 90,910 B；该副本与仓库文件只差第 5 行 `import ca.kotlin.core.*`。
3. 用正则提取产物里 297 个顶层 `function` 的字节跨度，按名字映射回 170 个顶层声明
   （`$lambda` 记到父函数、`get_*` 记到对应 `val`），得到每组实测 JS 字节；
   再按行区间汇总源码字节，两种口径互相校验。
4. 组间引用：在每组行区间内扫其它组的声明名，得到 §3.2 的表（唯一跨组业务依赖是
   `caaSelectorReset`）。
5. 体积结论以「实测归属 + 1.0 KB UMD 壳」给出；拆分后的真实体积需按 §8.1 重新 `wc -c`。
