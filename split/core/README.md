# core chunk PoC

只引用 `src/core`，验证 core 可以独立编译成 JS。

```bash
./gradlew -p split/core jsBrowserProductionWebpack
```

产物：

```text
split/core/build/dist/js/productionExecutable/ca-split-core.js
```

这不是正式入口；只用来确认 core 边界和产物体积。
