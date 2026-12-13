# 语言与资源分工

本文约定 cadroid 与 CA 各自负责的语言资源边界，避免同一段文案在 Android 资源和 JS 语言包之间重复或互相覆盖。

## 原则

| 层 | 负责方 | 资源位置 | 使用场景 |
| --- | --- | --- | --- |
| Android 原生层 | cadroid | `app/src/main/res/values*/` | Activity、Service、通知、原生 Toast、权限页、启动页、模式落地页 |
| JS 脚本层 | CA | `data/intl/*/main.json` | CA 设置页、主题名、教程、命令提示、脚本 UI、通用对话框 |

一句话：

```text
Android 资源归 cadroid，JS 语言包归 CA。
```

## cadroid 负责

- `res/values/strings.xml`：中文默认资源
- `res/values-en/strings.xml`：英文资源
- `res/xml/locales_config.xml`：声明支持 `zh-CN` / `en`
- 原生日志以外的用户可见文案必须用 `getString()` / `getQuantityString()`
- 原生页面的语言跟随 Android 系统/应用语言（API 33+ 可用 per-app language）

cadroid 不维护 `data/intl`，也不解析 CA 的 `Intl` 命名空间。

## CA 负责

- `data/intl/zh_CN/main.json`
- `data/intl/en_US/main.json`
- `src/jsMain/kotlin/ca/kotlin/text/Intl.kt`、`src/jsMain/kotlin/ca/kotlin/text/IntlIndex.kt`
- CA 的 JS UI 通过 `Intl.get()` / `Intl.getNamespace()` 取文案
- 语言选择由 `Intl.lookupLang()` 根据系统/应用 locale 决定

CA 不直接读取 `res/values`，也不把 Android `R.string` 当脚本 API。

## 边界规则

### 1. 原生文案不要写死在 Kotlin 里

用户可见的原生文案应放进 `res/values`：

```kotlin
// 不推荐
button.text = "检查悬浮窗权限"

// 推荐
button.text = getString(R.string.check_overlay_permission)
```

调试日志、异常信息、内部 tag 可以保持英文/中文硬编码，但不要出现在用户界面。

### 2. JS 文案不要依赖 Android 资源

CA 侧统一走：

```js
Intl.get("common.settings.appearance")
Intl.getNamespace("common.ChangeTheme").title
```

不要为了一个文案去调用 `ScriptInterface` 读 `R.string`。

### 3. 共享概念保持键名一致

同一个概念在两边的命名要能对上，例如：

```text
native: R.string.theme_dark
js:     common.theme.dark
```

不要求值完全相同，但翻译含义要一致。

### 4. 功能状态文案由调用方负责

例如：

```text
cadroid LandingActivity  → 自己用 res 显示“悬浮窗模式”
CA 集成信息               → 自己用 data/intl 显示“原生库已加载”
```

两边可以描述同一状态，但不互相读取对方的语言资源。

## 当前实现

### cadroid

```text
app/src/main/res/values/strings.xml
app/src/main/res/values-en/strings.xml
app/src/main/res/xml/locales_config.xml
```

### CA

```text
data/intl/zh_CN/main.json
data/intl/en_US/main.json
src/jsMain/kotlin/ca/kotlin/text/Intl.kt
src/jsMain/kotlin/ca/kotlin/text/IntlIndex.kt
```

CA 的语言资源在构建时由 `Loader.fromFile` 内联，`installIntlIndex()` 根据
`Intl.lookupLang()` 选择 `zh_CN` 或 `en_US`。

## 新增语言检查清单

- [ ] cadroid 增加 `values-<locale>/strings.xml`
- [ ] cadroid 更新 `locales_config.xml`
- [ ] CA 增加 `data/intl/<locale>/main.json`
- [ ] CA 更新 `Intl.lookupLang()` 可识别的语言列表
- [ ] 原生页面与 CA 设置页分别切换语言验证
- [ ] 通知、Toast、权限页、模式落地页一起回归

## 迁移状态

已迁移到 `res/values`：

```text
LandingActivity        模式说明、权限按钮、退出按钮
ScriptService          前台服务通知
GameBridgeService      游戏连接通知
BugReportActivity      错误报告对话框
```

仍有少量调试/诊断文案保留在 Kotlin 中，不进入用户主界面。

CA 侧硬编码则统一进 `data/intl`，不要反向塞进 Android 资源。

## 验证

```bash
# 切换系统语言
adb shell settings put system system_locales zh-CN
adb shell settings put system system_locales en-US

# 或使用 Android 13+ 的应用语言设置
# 设置 → 应用 → 命令助手 → 语言
```

分别检查：

```text
原生启动页/模式页
CA 设置页
CA 主题选择
通知与 Toast
```
