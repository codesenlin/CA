# CA.Settings

> 实现细节与历史方案已归档：[settings-implementation.md](archive/settings-implementation.md)、[settings-split-plan.md](archive/settings-split-plan.md)。

## 源码

```text
src/jsMain/kotlin/ca/kotlin/ca/settings/
  common/SettingsCommon.kt
  core/SettingsCore.kt
  about/SettingsAbout.kt
  performance/SettingsPerformance.kt
  appearance-intellisense/SettingsAppearanceIntellisense.kt
  userdata-io/SettingsUserdataIo.kt
  fcs-custom/SettingsFcsCustom.kt
  paste/SettingsPaste.kt
```

## 七块 lazy

```text
settings-core
  → settings-about
  → settings-performance
  → settings-appearance-intellisense
  → settings-userdata-io
  → settings-fcs-custom
  → settings-paste
```

- `settings-core` 必须先加载：API 成员、页面注册表、协调器。
- 其余页面块只向同一个页面注册表追加，不替换 `CA.Settings` 对象身份。
- `SettingsCommon.kt` 由构建 staging 分别打进各块，源码唯一。

## 构建

```bash
node scripts/build-settings-lazy.mjs        # 七块全跑
node scripts/build-settings-lazy.mjs --only paste
node scripts/build-settings-lazy.mjs --no-jar
```

全量构建：

```bash
node scripts/build-lazy-all.mjs
```

## 验证

- 每块 UMD ≤ 64 KiB，ClassCompiler jar 非空。
- `build-settings-lazy.mjs` 内置跨块冒烟（`--smoke`）。
- 真机 24 块：`npm run device:suite -- --no-build`。
