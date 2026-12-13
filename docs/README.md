# CA 开发文档

根目录 [README.md](../README.md) 负责安装、构建和命令库使用说明；本目录记录当前架构、字段约定和维护规则。

## 构建与发布

| 文档 | 内容 |
| --- | --- |
| [branches.md](branches.md) | `canary → dev → beta → main` 四条分支的定位与推送约定 |
| [../config/README.md](../config/README.md) | `config/` 下构建配置字段与用法 |
| [flavor-build.md](flavor-build.md) | 风味构建（`-huangyxHUTAO` / `-flavor`）、主题与产物命名 |

## 架构

| 文档 | 内容 |
| --- | --- |
| [kotlin-readme.md](kotlin-readme.md) | 当前 Kotlin/JS 工程结构、构建与调试 |
| [kotlin-migration.md](kotlin-migration.md) | 迁移路线与各阶段收尾状态 |
| [ca-migration.md](ca-migration.md) | CA 主对象 9 组共享 `caApi` 的组装约定 |
| [json-language-service-migration.md](json-language-service-migration.md) | JSONLanguageService 的 Kotlin 实现与兼容边界 |
| [data-and-accel.md](data-and-accel.md) | 数据外置、caaccel / QuickJS 加速与实测 |
| [language-boundaries.md](language-boundaries.md) | cadroid 原生资源与 CA JS 语言包的分工边界 |
| [startup-performance.md](startup-performance.md) | 冷启动脚本引擎实测、瓶颈与优化路线 |
| [dex-failure-report.md](dex-failure-report.md) | Rhino 1.9 ClassCompiler → dex 失败原因、证据与替代路线 |

| [intellisense-selector.md](intellisense-selector.md) | 选择器补全返回值结构 |
| [ISegment.md](ISegment.md) | ISegment 补全引擎说明 |
| [chelper-engine.md](chelper-engine.md) | CHelper 内核接入、引擎互斥与候选回写约定 |
| [../extensions/README.md](../extensions/README.md) | 扩展目录、清单状态与产物路径 |
| [../extensions/PEWS-API/MANUAL-DEPS.md](../extensions/PEWS-API/MANUAL-DEPS.md) | PEWS-API 普通 jar 的手动依赖 |
| [../extensions/CHelper/Compose/README.md](../extensions/CHelper/Compose/README.md) | CHelper Android AAR 独立构建 |

## 数据

| 文档 | 内容 |
| --- | --- |
| [data-notes/README.md](data-notes/README.md) | `data/` 下公共数据的逐文件说明 |

## 运行时代码位置

```text
src/jsMain/kotlin/ca/kotlin/bootstrap/           启动壳：hooks、MapScript、ctx、Log、Loader、启动顺序
src/<分类>/              Kotlin/JS 业务源码
build/outputs/kotlin-js/ 构建产物（Loader AST 的构建根，不提交）
```

`assembleSource*` 直接以 `build/outputs/kotlin-js/Internal.kotlin.cjs` 为构建根，
在前后拼上最小 `globalThis` shim 与 `CaKotlinBootstrap.start()` 启动层。
