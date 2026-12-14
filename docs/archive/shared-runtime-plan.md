# CA 共享运行时拆分方案

## 目标

```text
core.js    只加载一次 Kotlin runtime + CA 启动基础
lazy-*.js  只带业务代码，通过 external 引用 core
```

lazy 包不再各自打包 Kotlin stdlib / core，避免“拆了但重复加载”。

## 产物契约

### core

```text
assets/js/core.js
```

负责：

```text
Kotlin stdlib 初始化
CA 基础对象
CaKotlinBridge
MapScript / bootstrap
```

暴露全局：

```text
globalThis.CaKotlin
globalThis.CA
```

### lazy

```text
assets/js/lazy/ca-library.js
assets/js/lazy/ca-intellisense.js
...
```

只包含该组的 Kotlin 代码，引用 core 的全局对象：

```js
CaKotlin.installLazy(CA)
```

禁止：

```text
再次初始化 Kotlin runtime
再次执行 installAll
再次加载 script.cjs
```

### manifest

```json
{
  "core": "js/core.js",
  "lazy": [
    "js/lazy/ca-library.js",
    "js/lazy/ca-intellisense.js"
  ]
}
```

## 构建方式

1. `core` 作为 Kotlin/JS library 构建，输出 UMD/IIFE，挂 `CaKotlin`。
2. `lazy` 依赖 core 的 klib 编译，但 webpack 配置：
   ```js
   externals: {
     "ca-core": "CaKotlin"
   }
   ```
3. lazy 输出不包含 Kotlin runtime。
4. 每次构建校验 lazy 产物里没有 `kotlin-kotlin-stdlib`。

## 迁移顺序

```text
1. core 固化：bootstrap + Kotlin runtime + core + ca/base
2. ca/library / intellisense / assist / idlist / batch / favorite / settings 逐个 lazy
3. ui/extra
4. network / game
5. manifest 切换
6. 真机回归 + 冷启动对比
```

## 风险

```text
Kotlin/JS library 的模块名和 webpack external 映射需要实测
Rhino 没有原生 ES module，必须走 UMD/IIFE 全局
lazy 包编译期仍能看到 core klib，需确保运行时只引用一份
```

## 当前进度

```text
✅ CaKotlin 全局桥
✅ manifest / onModulesReady 时序
✅ ca 启动组 / 延迟组
⚪ 尚未产出共享 runtime 的 core/lazy 包
```


## 硬约束修正：jar/dex 是最终目标

性能优先不等于放弃 dex。每个 chunk 必须同时满足：

```text
JS 产物 <= 64 KB
ClassCompiler -> jar 成功
单方法字节码 <= 64K
单 UTF-8 常量 <= 64K
```

不满足就不能进 dex，只能留在 JS fallback / hotfix。

因此共享 runtime 的目的不是“只共享 JS 对象”，而是：

```text
core dex 里 Kotlin runtime 只一份
lazy jar 引用 core 的类
lazy dex 首屏后加载
```

构建顺序：

```text
JS chunk
-> Rhino ClassCompiler
-> jar
-> dex
-> core dex 先加载
-> lazy dex 首屏后加载
```

当前不能直接成 jar 的：

```text
startup core 621 KB
ca/base      96 KB
ca/batch     78 KB
ca 整组     694 KB
```


## dex 小量验证

`core` chunk 已转 dex 并做加载探针：

```text
core-chunk.jar  72 KB
classes.dex     94 KB
DEX_PROBE size=96016 read=1ms load=1ms class=ca.generated.CoreMain
```

只测了 asset 读取 + DexClassLoader + 主类加载，不含执行；94 个 class 的类加载约 2ms。

结论：小量 dex 路线可行，下一步才是执行 core dex 并与 JS 冷启动对比。


## 重要更正：当前是解释模式

`RhinoEngine` 配置：

```kotlin
cx.optimizationLevel = -1
```

所以现在的 `Script Compiled in 7000ms` 是**解释模式下的解析/构建**，不是 ClassCompiler 生成 class。

之前 `DEX_PROBE` 的 2ms 只证明：

```text
DexClassLoader 能加载 94 个 class 的 core chunk
```

不能证明完整 CA 能 dex 化。当前：

```text
core 8 KB       可 ClassCompiler，但不是完整应用
startup 621 KB  ClassCompiler 失败
ca/base 96 KB   ClassCompiler 失败
ca 整组 694 KB  ClassCompiler 失败
```

因此 dex 路线的前置条件是：

```text
启动必需的每一个 chunk 都能独立 ClassCompiler 成 jar
并且共享 runtime 只保留一份
```

这不是“先解释、后 dex”的两条路，而是同一条流水线：

```text
源码分组
-> JS chunk
-> ClassCompiler
-> jar
-> dex
```

启动子集合计 621 KB 并不要求一次编译；要求的是每个 chunk 单独 <=64 KB 且能 ClassCompiler。拆分 JS 正是让全量 jar/dex 化的前置动作。


## 共享 runtime PoC 结论

最小 PoC：

```text
core   Kotlin/JS library + @JsExport
lazy   Kotlin/JS executable，不依赖 core，直接读 globalThis['shared-poc:core']
```

结果：

```text
core UMD 导出 coreHello        ✅
lazy UMD 依赖 kotlin-kotlin-stdlib.$_$  ❌
stdlib UMD 没有导出 $_$
```

说明：

```text
@JsExport 的公开 API 可以通过全局共享
Kotlin 内部符号（$_$）不会通过 UMD 导出
```

所以：

```text
A. lazy 自带 stdlib，只共享 CA 业务对象
   可行，但每包多 30-70 KB

B. 改 webpack external / module 机制
   让 core 暴露 Kotlin internal 模块

C. 自定义 shared stdlib 包
   风险最高
```

在选定 B 的具体构建方式前，不能声称“共享 runtime 已完成”。

## B 方案实际推进路径

### 1. 注入 webpack external

Kotlin 的 `KotlinWebpackConfig` 没有 `externals` 字段，不能直接 DSL 配置。可行入口：

```text
webpackConfigApplier
extraJs
自定义 webpack.config.js
```

需要先验证生成配置里 external 的映射名，尤其是：

```text
./shared-poc-core.js
kotlin-kotlin-stdlib
```

### 2. 共享 stdlib

当前 PoC 的硬点：

```text
@JsExport 可以共享
Kotlin 内部 $_$ 不能通过 UMD 共享
```

B 必须解决其中之一：

```text
A. core 暴露 stdlib 的内部模块对象
B. 自定义 shared stdlib 包
C. 改用 webpack module federation / shared runtime
```

### 3. 加载方式

Rhino 没有 DOM，不能直接靠 `<script>`：

```text
native 按 manifest 顺序 eval
或
webpack runtime + JSONP chunk
```

如果走 webpack runtime，需要 native 能执行 chunk 的 JSONP 注册函数。

### 4. 验收标准

```text
lazy 产物里没有 kotlin-kotlin-stdlib
core 只初始化一次
lazy 通过 global / webpack runtime 调 core
每个 chunk 仍能 ClassCompiler -> jar
```

### 工作量判断

```text
改 CA 源码：小
改构建系统：大
改 native 加载器：中
```

所以 B 不是“继续拆文件”，而是换模块链接方式。


## 共享 stdlib 突破（2026-12-06）

之前用 `dist/js/productionLibrary/kotlin-kotlin-stdlib.js` 测试，导出为空。  
改用 `compileSync` 产物后：

```js
const k = require(".../compileSync/.../kotlin-kotlin-stdlib.js");
globalThis["kotlin-kotlin-stdlib"] = k;
```

结果：

```text
shared stdlib keys [ '$_$' ] true
shared true
CORE
```

说明：

```text
共享 stdlib 可行
lazy 不需要自带 stdlib
之前“UMD 不能共享 stdlib”的结论是产物选错了
```

B 的运行时路径：

```text
1. native 以 fake module/exports 载入共享 stdlib
2. 挂到 globalThis["kotlin-kotlin-stdlib"]
3. 加载 core UMD
4. 加载 lazy UMD
```

剩余工程：

```text
CA 构建产出 compileSync UMD 产物
native manifest 支持 shared stdlib 条目
core/lazy 的模块边界与 CaKotlin 桥接
```


## CA core UMD 验证

`split/core`（历史 PoC，已移除）曾产出 UMD，并用共享 stdlib 执行：

```text
shared stdlib  ✅
ca-split-core UMD 15.9 KB
core UMD executed
```

说明 CA 的 core 代码可以只依赖全局共享 stdlib，不需要自带一份。

下一步是 lazy UMD：
```text
core UMD 先加载
lazy UMD 只引用 core 的公开接口 / CaKotlin 桥
```


## lazy UMD 验证

最小 lazy UMD（不含 core、不含 stdlib）：

```text
ca-lazy-umd-poc.js  1.1 KB
LAZY_UMD_OK
lazy chunk loaded: split/lazy-umd-poc.js
```

它只做：

```text
CaKotlin.installLazy(CA)
```

说明共享 stdlib + core 全局桥 + lazy UMD 的链路已经成立。


## favorite lazy 真机通过

```text
script manifest core=script.cjs lazy=[split/favorite.js]
shared stdlib loaded: script-stdlib.js
Script Compiled in 6715ms
lazy chunk loaded: split/favorite.js
```

`ca/favorite` 已去掉 core 源码依赖，lazy UMD 72 KB，在真机加载成功。

这是第一条真实业务组的 B1 lazy 链路。


## idlist lazy 验证

`CAIdList.kt` 去掉 core import，lazy 项目补宿主 shim：

```kotlin
val android: dynamic = js("android")
val MapScript: dynamic = js("MapScript")
```

结果：

```text
lazy-idlist.js  59.1 KB
jar             306 class
```

ClassCompiler 通过，已低于 64 KB。

真机加载这轮因设备掉线未完成。


## settings lazy 候选

`CASettings.kt` 去掉 core import，lazy 项目补宿主 shim 后可单独编译：

```text
lazy-settings.js  148 KB
```

超过 64 KB，不能直接 jar/dex，需要继续拆。


## idlist 真机通过

```text
script manifest core=script.cjs lazy=[split/idlist.js]
shared stdlib loaded: script-stdlib.js
Script Compiled in 7803ms
lazy chunk loaded: split/idlist.js
IDList init 969ms, 4434 项
```

`lazy-idlist.js` 59.1 KB，306 class，真机加载和初始化都正常。
