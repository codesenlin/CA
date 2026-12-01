# 扩展文件夹

CA 的可选扩展统一放在 `extensions/` 下，由 [extensions.json](extensions.json) 登记。

## 清单格式

```json
{
	"caaccel": {
		"path": "extensions/CAAccel",
		"status": true
	}
}
```

| 字段 | 含义 |
| --- | --- |
| `path` | 扩展目录，相对 CA 仓库根目录 |
| `status` | `true` 已集成；`false` 存在但未集成；`null` 不存在或不可用 |

`extensions.json` 里**没有该条目**与显式写 `null` 等价，都表示该扩展不存在或不可用。读取方应把这两种情况统一按 `null` 处理。

## 当前扩展

| 名称 | 目录 | 用途 |
| --- | --- | --- |
| `caaccel` | `extensions/CAAccel` | Kotlin/JVM 加速库 |
| `chelper` | `extensions/CHelper` | CHelper-Core 解析内核与文档 |
| `myagent` | `extensions/MyAgent` | MyAgent WebSocket 服务端 |
| `pews-api` | `extensions/PEWS-API` | PEWS-API WebSocket 协议库（jar） |

`status: null` 时调用方应回退到内置实现；`status: false` 时目录可以保留，但构建和运行都不应使用。

PEWS-API 是普通 jar，使用方需要按 [MANUAL-DEPS.md](PEWS-API/MANUAL-DEPS.md) 手动补充 `gson` 和 `Java-WebSocket`。

## npm install 链接

`npm install` 的 `postinstall` 会读取 `extensions.json`，在项目根目录
`build/` 下按扩展文件夹名创建源码链接：

```text
build/CAAccel   -> ../extensions/CAAccel
build/CHelper   -> ../extensions/CHelper
build/MyAgent   -> ../extensions/MyAgent
build/PEWS-API  -> ../extensions/PEWS-API
```

已有的同名符号链接会被替换；非空的真实构建目录不会被删除，只打印警告。

手动重建：

```bash
npm run extensions:link
```

`build/` 下的这些链接是生成文件，不纳入版本控制。

## 构建产物

扩展的最终产物统一放在 CA 根目录的 `build/extensions/` 下：

```text
build/extensions/
  ├─ CAAccel/caaccel.jar
  ├─ CHelper/
  │   ├─ arm64-v8a/libCHelperAndroid.so
  │   ├─ armeabi-v7a/libCHelperAndroid.so
  │   ├─ x86/libCHelperAndroid.so
  │   └─ x86_64/libCHelperAndroid.so
  └─ PEWS-API/pews-api.jar
```

这些都和 `build/` 一样不入库，重新构建即可再生。

### CHelper Android ABI

NDK 30 支持：

| ABI | 位数 | 最低 API | 用途 |
| --- | --- | --- | --- |
| `arm64-v8a` | 64 | 21 | 主流 ARM64 真机 |
| `armeabi-v7a` | 32 | 21 | 老 ARM32 真机 |
| `x86` | 32 | 21 | 老模拟器 |
| `x86_64` | 64 | 21 | 模拟器 / Chromebook |
| `riscv64` | 64 | 37 | RISC-V，NDK 30 实验性支持（已编） |

`armeabi`、`mips`、`mips64` 已经移除，不再支持。
