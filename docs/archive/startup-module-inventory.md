# Kotlin/JS 模块边界扫描

> 生成：`node scripts/analyze-modules.mjs`
> 日期：2026-12-05
> 目的：为 core/lazy 拆分确定实际边界

## 一、体积

| 分组 | 文件 | 行数 | 字节 |
|---|---:|---:|---:|
| ca | 13 | 22844 | 844858 |
| ui | 22 | 13999 | 514893 |
| network | 7 | 7301 | 258369 |
| android | 8 | 5641 | 220142 |
| json | 7 | 4545 | 167017 |
| core | 12 | 1757 | 65433 |
| bootstrap | 3 | 135 | 3522 |
| text | 4 | 1035 | 41591 |
| game | 2 | 775 | 34321 |

对照产物：

```text
Internal.kotlin.cjs  约 1.8 MB
modules/ 全部        约 44 KB
```

结论：

```text
要拆的是 Kotlin/JS bundle
不是 modules/ 里的 loader
```

## 二、跨组 import

| 方向 | 次数 |
|---|---:|
| ui -> core | 22 |
| ca -> core | 13 |
| android -> core | 8 |
| json -> core | 7 |
| network -> core | 7 |
| text -> core | 4 |
| bootstrap -> core | 6 |
| bootstrap -> ui | 3 |
| bootstrap -> ca | 2 |
| bootstrap -> network | 2 |
| game -> core | 2 |
| bootstrap -> android | 1 |
| bootstrap -> game | 1 |
| bootstrap -> json | 1 |
| bootstrap -> text | 1 |

## 三、边界判断

### 明确的 core 候选

```text
core
```

`bootstrap` 已从 `core` 移出：

```text
src/jsMain/kotlin/ca/kotlin/bootstrap/Main.kt
src/jsMain/kotlin/ca/kotlin/bootstrap/Pending.kt
src/jsMain/kotlin/ca/kotlin/bootstrap/LockClasses.kt
```

现在 `core` 不再 import `ui` / `ca`，只被其他组依赖。
`bootstrap` 负责聚合入口和 installAll，依赖所有组是合理的。

### 明确的 lazy 候选

```text
network
game
```

理由：

```text
网络、更新、用户、反馈、推送
游戏适配器
都不是首屏必需
```

### 暂不确定

```text
ca
ui
```

原因：

```text
ca 最大（845 KB）
ui 次大（515 KB）
core 又反向依赖 ui / ca
```

`core -> ui` 3 次、`core -> ca` 2 次，说明当前边界并不干净。  
不能直接按目录切，否则 core 仍会把 ui/ca 拖进来。

## 四、拆分前置重构

先把 core 对 ui/ca 的依赖改成接口或回调：

```text
core -> ui
  UI 注册 / 事件回调 / 通用容器

core -> ca
  CA 基础类型 / 设置读取 / 生命周期
```

否则 core chunk 无法独立编译。

## 五、快照单文件

快照仍然输出一个 `main.js`，但可以内嵌逻辑 chunk：

```js
const __CA_CHUNKS__ = {
  core: "...",
  lazySettings: "...",
  lazyNetwork: "..."
};

loadChunk("core");
```

运行时：

```text
Rhino 先解析 bootstrap + 字符串常量
core 通过 eval 执行
lazy 等首屏后再 eval
```

这样：

```text
物理上仍是一个 JS 文件
逻辑上是多个 chunk
不需要改 snapshot.js / .lib 打包格式
```

dex 路径不能使用字符串 chunk，必须是真正的 `core.cjs` / `lazy-*.cjs` 文件。

## 六、下一步

```text
1. 解掉 core -> ui / core -> ca 的反向依赖
2. 把 ca / ui 再切成启动必需和低频两部分
3. 先做 core chunk 的 ClassCompiler PoC
4. 再决定快照是否启用内嵌 chunk
```


## 七、core chunk PoC

已建独立工程：

```text
build/split/core/（历史 PoC，已移除）
  settings.gradle.kts
  build.gradle.kts
  src/Main.kt
```

只引用 `src/core`，产物：

```bash
./gradlew -p build/split/core jsBrowserProductionWebpack  # 历史命令，目录已移除
# build/kotlin-webpack/js/productionExecutable/ca-split-core.js
```

结果：

```text
ca-split-core.js  约 8 KB
```

说明 core 边界已经能独立编译。  
这还不是正式入口，只验证 core 可以单独成 chunk。


## 八、按目录常规拆分

不做“首屏/低频”的主观分类，直接按包目录切：

```text
core
android
json
text
ui
ca
network
game
```

依赖方向：

```text
其他组 -> core
```

`bootstrap` 只负责聚合入口，不参与 chunk 划分。

每个 chunk 打包时带上 core 作为运行时依赖；能不能独立成 jar，用 ClassCompiler 实测决定。


## 九、ca 子目录

`src/ca` 已按功能进一步分组（包名暂时保持 `ca.kotlin.ca`）：

| 子目录 | 行数 | 内容 |
|---|---:|---|
| base | 4408 | CA / CACore / CAIcon / CAMain / CAAgreement |
| library | 5281 | CALibrary / CALibraryModule |
| intellisense | 3185 | CAIntelliSenseModule |
| assist | 2001 | CAAssistModule |
| idlist | 1183 | CAIdList |
| batch | 2382 | CABatch |
| favorite | 1448 | CAFavorite |
| settings | 2910 | CASettings |

这些目录只是源码边界；下一步每个目录单独构建 JS，再跑 ClassCompiler 判断是否还需要继续拆。


## 十、jar 边界实测

| chunk | JS 大小 | jar 结果 |
|---|---:|---|
| core | 8 KB | ✅ 94 class / 463 方法 |
| ca/idlist | 30 KB | ✅ 324 class |
| ca/favorite | 31 KB | ✅ 350 class |
| ca/intellisense | 50 KB | ✅ 351 class |
| ca/settings | 64 KB | ✅ 668 class |
| ca/base | 96 KB | ❌ `IllegalArgumentException: Too big string` |
| ca 整组 | 694 KB | ❌ method exceeds 64K |

结论：

```text
安全上限先按 64 KB 源码/产物走
```

`ca/base` 96 KB 仍然太大，需要继续按文件拆成：

```text
CACore / CAIcon / CAMain / CAAgreement
```


## 十一、base 再拆

`src/jsMain/kotlin/ca/kotlin/ca/base` 已继续按文件分目录：

```text
src/jsMain/kotlin/ca/kotlin/ca/base/CACore.kt
src/jsMain/kotlin/ca/kotlin/ca/base/CAIcon.kt
src/jsMain/kotlin/ca/kotlin/ca/base/CAMain.kt
src/jsMain/kotlin/ca/kotlin/ca/base/CAAgreement.kt
```

96 KB 的 base chunk 不再作为一个整体；下一步逐文件跑 ClassCompiler。


## 十二、base/main jar 通过

`ca/base` 整组 96 KB 失败，但拆到 `CAMain` 单文件后通过：

```text
ca/base/main.js  62.5 KB
jar              502 KB
679 class
```

说明 base 继续按文件拆是正确方向：

```text
CACore
CAIcon
CAMain   ✅
CAAgreement
```


## 十三、ca 其余 chunk

| chunk | JS 大小 | jar 结果 |
|---|---:|---|
| base/core | 16 KB | ✅ |
| base/icon | 14 KB | ✅ |
| base/main | 62 KB | ✅ |
| base/agreement | 17 KB | ✅ |
| library | 57 KB | ✅ |
| assist | 37 KB | ✅ |
| batch | 80 KB | ❌ `Too big string` |

`batch` 仍超过边界，需要继续拆 `CABatch.kt`。  
其余 `ca` 子模块目前都能单独成 jar。


## 十四、batch 分段结果

`CABatch.kt` 已拆为：

```text
CABatchCore.kt     903 行
CABatchBuilder.kt  517 行
CABatchPattern.kt  765 行
CABatchUi.kt       213 行
```

单独构建：

| chunk | JS 大小 | jar |
|---|---:|---|
| batch/builder | 18 KB | ✅ 141 KB |
| batch/pattern | 16 KB | ✅ 135 KB |
| batch 整组 | 78 KB | ❌ Too big string |


## 十五、batch 核心块

`CABatchCore.kt` + `CABatchBuilder.kt` 组合：

```text
JS   12.9 KB
jar  151 class
```

已通过 ClassCompiler。`CABatchPattern` 之前单独 16 KB 也通过。  
`batch` 整组仍失败，剩下的是 `CABatchUi.kt` 里的安装器组合。
