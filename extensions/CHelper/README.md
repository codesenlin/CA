# CHelper 集成

CA 内嵌的 [CHelper-Core](https://github.com/Yancey2023/CHelper-Core) 命令解析内核与 Android 集成。

## 目录

| 目录 | 内容 |
| --- | --- |
| `Core/` | C++ 原生内核、CMake 构建与测试 |
| `Compose/` | Android Library：Kotlin 桥接、AAR 构建、`src/main/jniLibs` 各 ABI 原生库 |
| `Doc/` | VitePress 文档站点 |
| `scripts/` | 内核与 Web 内核的基准脚本 |

## 构建

```bash
# Android Library / AAR
cd Compose
./gradlew assembleRelease

# 原生内核（需要 Android NDK，详见 Core/README.md）
cmake --preset <preset>
```

- 原生内核的 CMake 构建缓存、`3rdparty_downloads/`、各 ABI 的中间 `.so` 与 AAR 产物均为本地生成物，已在 `.gitignore` 中排除。
- `Compose/src/main/jniLibs/<abi>/libCHelperAndroid.so` 是随仓库跟踪的最终运行库，供 CA 构建直接打包。
