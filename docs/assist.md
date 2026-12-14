# CA.Assist

> 实现细节与历史方案已归档：[assist-implementation.md](archive/assist-implementation.md)、[assist-split-plan.md](archive/assist-split-plan.md)。

## 源码

```text
src/jsMain/kotlin/ca/kotlin/ca/assist/
  CAAssistApi.kt
  CAAssistCommon.kt
  CAAssistCore.kt
  CAAssistDialog.kt
  CAAssistGeo.kt
  CAAssistComponent.kt
```

## 四块 lazy

按清单顺序加载：

```text
assist-core → assist-dialog → assist-geo → assist-component
```

| 块 | 内容 |
|---|---|
| `assist-core` | API 门面、协调器、参数适配、刷新、编辑入口 |
| `assist-dialog` | 参数编辑弹窗、JSON 参数 |
| `assist-geo` | 坐标、选择器、位置相关编辑 |
| `assist-component` | 组件相关 UI 与适配 |

`CAAssistCommon.kt` 由 `build-lazy-all.mjs` 在 staging 时分别打进四块，源码只有一份。

## 构建

```bash
node scripts/build-lazy-all.mjs
# 只编 assist 时可用 --skip-settings 等参数；具体参数见脚本头部
```

每块产物的 UMD 必须 ≤ 64 KiB；`--jar` 时同时生成 Rhino ClassCompiler jar。

## 约定

- 四块共用同一个 `CA.Assist` 对象；跨块调用只通过该对象晚绑定。
- 主包只保留门面/占位，具体入口在加载对应块后补齐。
- 缺块时由宿主按 manifest 顺序逐块加载，失败只记录日志，不阻断其他块。
- 真机验证：`npm run device:suite -- --no-build`。
