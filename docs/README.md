# CA 开发文档

根目录 [README.md](../README.md) 负责安装、构建和命令库使用；本目录记录当前架构、构建约定和专项说明。

## 总览

| 文档 | 内容 |
| --- | --- |
| [architecture.md](architecture.md) | 当前源码树、AAR 构建、启动与 lazy 机制 |
| [lazy-build-pipeline.md](lazy-build-pipeline.md) | 24 块 lazy UMD、manifest、size 约束与同步 |
| [aar-startup-interface.md](aar-startup-interface.md) | AAR Java 启动接口、CaAarStartup 契约、单/多文件 JS |

## 构建与发布

| 文档 | 内容 |
| --- | --- |
| [branches.md](branches.md) | `canary → dev → beta → main` 分支定位与推送约定 |
| [flavor-build.md](flavor-build.md) | 风味构建、主题与产物命名 |
| [../config/README.md](../config/README.md) | `config/` 字段与用法 |
| [../extensions/README.md](../extensions/README.md) | 扩展目录、清单状态与产物路径 |
| [../extensions/PEWS-API/MANUAL-DEPS.md](../extensions/PEWS-API/MANUAL-DEPS.md) | PEWS-API 手动依赖 |
| [../extensions/CHelper/Compose/README.md](../extensions/CHelper/Compose/README.md) | CHelper Android AAR 独立构建 |

## 运行与模块

| 文档 | 内容 |
| --- | --- |
| [assist.md](assist.md) | Assist 四块 lazy 与源码边界 |
| [settings.md](settings.md) | Settings 七块 lazy 与页面注册表 |
| [intellisense-selector.md](intellisense-selector.md) | 选择器补全返回值结构 |
| [ISegment.md](ISegment.md) | ISegment 补全引擎 |
| [chelper-engine.md](chelper-engine.md) | CHelper 内核、引擎互斥与候选回写 |
| [language-boundaries.md](language-boundaries.md) | cadroid 原生资源与 CA 语言包分工 |
| [json-language-service-migration.md](json-language-service-migration.md) | JSONLanguageService 当前实现与兼容边界 |
| [data-and-accel.md](data-and-accel.md) | 数据外置、caaccel / QuickJS 加速 |
| [startup-performance.md](startup-performance.md) | 冷启动实测与优化 |
| [dex-failure-report.md](dex-failure-report.md) | Rhino 1.9 ClassCompiler → dex 失败报告 |
| [data-notes/README.md](data-notes/README.md) | `data/` 公共数据逐文件说明 |

## 历史归档

迁移过程、拆分方案和已完成的实施记录统一在：

- [archive/README.md](archive/README.md)

当前操作以本页“总览/构建与运行”里的文档为准。
