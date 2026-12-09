# Assist / Settings lazy 集成记录（task-7）

把已经拆好的 assist ×4、settings ×7 真正接进 CA 启动与 cadroid 的 manifest：主包只留
stub，11 个 chunk 由 `script.manifest.json` 的 `lazy` 顺序加载；真机冷启动 + 设置页验证通过。

## 0. 结果速览

| 项目 | 结果 |
|---|---|
| `src/ca/CA.kt` | Assist / Settings 改为稳定 stub；启动装配不再引用 `buildCaAssistModule` / `installCaSettings` |
| 主包 DCE | `ca-kotlin.cjs` 1,815,368 → **1,667,942 B（−147,426 B，−8.1%）**；`script.cjs` 3,850,930 → **3,636,731 B（−214,199 B，−5.6%）** |
| 11 个 lazy asset | 全部重建，UMD 24,360–42,543 B（合计 347,527 B），jar 全部通过（1.63 MB，127–241 class） |
| manifest | 主资源 `assets/script.manifest.json` 的 `lazy` 固定 11 项，顺序 assist-core → … → settings-paste |
| 真机 | PERM10 / Android 14 冷启动：`Script Compiled in 6030ms`，11/11 `lazy chunk loaded`，0 failed；设置根页 + 关于页打开正常 |
| 缺块降级 | 真机去掉 `settings-about`：设置仍可打开、关于页空、日志 `settings page chunk not loaded: about`，不崩 |
| APK | 21,445,797 → **20,757,542 B（−688,255 B，−3.2%）**（clean package 后测量） |

## 1. 改动清单

| 文件 | 改动 |
|---|---|
| `src/ca/CA.kt` | 新增 `buildCaAssistStub()`（19 个成员的空壳）与 `installCaSettingsStub()`（15 个 CA 级设置 API 占位）；`installCaStartup` 先挂 stub；`installCaLazy` 删掉 `installCaSettings(api)`。不再引用 assist/settings 两个包的实现 |
| `cabuildtools/lib/lazyAssets.mjs` | **新增**。`LAZY_CHUNKS` 为 manifest 顺序的唯一来源；`syncLazyAssets()` 把 `split/<name>/<name>.js` 复制到 cadroid 的 `app/src/main/assets/split/`，并写 `script.manifest.json` |
| `cabuildtools/tasks/shell/shellWriteScript.mjs` | 写完 `script.cjs` / stdlib 后调用 `syncLazyAssets()`；缺块只告警，manifest 仍按完整顺序登记 |
| `scripts/build-lazy-all.mjs` | **新增**。按 manifest 顺序构建 11 块（assist 走 `build-lazy-umd.mjs`，settings 走 `build-settings-lazy.mjs --smoke`），逐块验收 UMD ≤ 64 KiB / jar 非空，然后同步资产 |
| `scripts/device-lazy-suite.sh` | **新增**。11 块真机冒烟：校验 APK manifest 与 assets、安装、冷启动、等待 11 条 `lazy chunk loaded`、抓日志与截图；会先把残留的 debug manifest 改名，避免覆盖主 manifest |
| `split/` | 11 个交付副本（`*.js` / `*.jar`；仍被 `split/.gitignore` 忽略，不提交） |
| `docs/integration.md` | 本文 |

未改：`src/ca/assist/`、`src/ca/settings/`（一行没动）、`src/ca/CAAssistModule.kt`、
`src/ca/CASettings.kt`（变成死代码，未删除）、cadroid 的 gradle 文件。没有 git commit。

### stub 的边界

- **Assist**：`assist-core` 的 `installCaAssistCore(ca)` 会整体替换 `CA.Assist`；stub 只保证
  chunk 缺失/失败时 `active`、`show()`、`hide()`、`editParamJSON()` 等入口不抛异常。
- **Settings**：settings-core 的 `installCaSettingsCore(api)` 覆盖 CA 上的 15 个成员；stub 提供
  `showSettings`（toast）、`resetGUI`（no-op）以及 13 个覆盖块成员的占位。
- 页级降级由 settings 现有的 `casSettingsRegistry().pages[name]` 兜底（缺 builder → 空页 + `erp`）。

## 2. 主包体积与 DCE 验证

基线取改前的 21:47 构建产物；改后取最终 `shellBuildDebug`（webpack UP-TO-DATE，产物与改后首次构建一致）。

| 产物 | 改前 | 改后 | 差值 |
|---|---:|---:|---:|
| `build/outputs/kotlin-js/ca-kotlin.cjs` | 1,815,368 | 1,667,942 | −147,426（−8.1%） |
| `cadroid/app/src/main/assets/script.cjs` | 3,850,930 | 3,636,731 | −214,199（−5.6%） |
| `build/outputs/debugApk/app-debug.apk` | 21,445,797 | 20,757,542 | −688,255（−3.2%） |

DCE 检查（在 `ca-kotlin.cjs` 里搜实现特征串）：

```text
参数编辑器尚未加载   0
设置模块尚未加载     0
installCaSettingsAbout 0
caaUninstalled       0
```

`buildCaAssistModule` / `installCaSettings` 两个门面文件还在源码里，但已没有任何调用点，
webpack production 把 assist/settings 两个包整链路摇掉。`CaSettings` 的 1 次命中是
`installCaSettingsStub` 自身，不是设置注册表。

## 3. 11 个 lazy chunk

重建顺序即 manifest 顺序；每块均通过 Rhino `ClassCompiler`。

| # | chunk | UMD B | jar B | class |
|---:|---|---:|---:|---:|
| 1 | assist-core | 33,858 | 171,691 | 218 |
| 2 | assist-dialog | 32,545 | 171,020 | 218 |
| 3 | assist-geo | 37,133 | 173,952 | 220 |
| 4 | assist-component | 24,360 | 130,697 | 163 |
| 5 | settings-core | 25,289 | 129,446 | 162 |
| 6 | settings-about | 28,968 | 137,122 | 170 |
| 7 | settings-performance | 28,975 | 130,602 | 156 |
| 8 | settings-appearance-intellisense | 42,543 | 205,321 | 241 |
| 9 | settings-userdata-io | 26,226 | 147,318 | 184 |
| 10 | settings-fcs-custom | 32,112 | 150,167 | 185 |
| 11 | settings-paste | 35,518 | 165,936 | 207 |

合计 UMD 347,527 B（339.4 KiB），jar 1.63 MB。settings 的 `--smoke` 跨块冒烟 9 项全部 PASS
（15 个成员、5 个页面注册、arity/self、根页分派、仅 core 降级、缺 about 降级）。

共享 stdlib 本轮从 `760ba9ef…` 变成 `5156c18f…`，因此 **chunk 必须在主包重编之后重建**；
本轮先主构建、再重建 11 块，最后第二次 `shellBuildDebug` 的 webpack 是 UP-TO-DATE
（`ca-kotlin.cjs` hash 44ee612b…、stdlib hash 5156c18f… 前后一致），chunk 绑定有效。

## 4. manifest

`cadroid/app/src/main/assets/script.manifest.json`：

```json
{
  "core": "script.cjs",
  "stdlib": "script-stdlib.js",
  "lazy": [
    "split/assist-core.js",
    "split/assist-dialog.js",
    "split/assist-geo.js",
    "split/assist-component.js",
    "split/settings-core.js",
    "split/settings-about.js",
    "split/settings-performance.js",
    "split/settings-appearance-intellisense.js",
    "split/settings-userdata-io.js",
    "split/settings-fcs-custom.js",
    "split/settings-paste.js"
  ]
}
```

顺序约束：assist 必须 core → dialog → geo → component；settings-core 必须最先。
manifest 与 asset 复制都由 `shellWriteScript` 在每次 `shellBuildDebug` 时重写，缺块只告警。

## 5. 真机验证

设备：`adb-7b58edb0-alm03g._adb-tls-connect._tcp`（PERM10 / Android 14，1080×2412）。
APK：`com.xero.ca.debug`，`scripts/device-lazy-suite.sh`（主 manifest、非 debug 覆盖层）。

冷启动（`build/logs/final-device-cold-start.log`）：

```text
I/Script: shared stdlib loaded: script-stdlib.js
D/Script: Script Compiled in 6030ms
I/Script: lazy chunk loaded: split/assist-core.js
I/Script: lazy chunk loaded: split/assist-dialog.js
I/Script: lazy chunk loaded: split/assist-geo.js
I/Script: lazy chunk loaded: split/assist-component.js
I/Script: lazy chunk loaded: split/settings-core.js
I/Script: lazy chunk loaded: split/settings-about.js
I/Script: lazy chunk loaded: split/settings-performance.js
I/Script: lazy chunk loaded: split/settings-appearance-intellisense.js
I/Script: lazy chunk loaded: split/settings-userdata-io.js
I/Script: lazy chunk loaded: split/settings-fcs-custom.js
I/Script: lazy chunk loaded: split/settings-paste.js
```

loaded=11，failed=0，无 `FATAL EXCEPTION`。随后点悬浮球打开主界面（`/say` 历史页），
CA 菜单 → 设置：根页 5 个 chunk 页面（外观/智能补全/用户数据/性能与兼容性/关于命令助手）
全部出现，进入关于页正常（版本 1.2.20）。截图：

- `build/logs/final-main-ui.png`
- `build/logs/final-settings.png`
- `build/logs/final-settings-about.png`

### 缺块降级（真机）

用 debug 覆盖层把 manifest 改成 10 块（去掉 `settings-about`），其余不变，重装冷启动：

```text
loaded=10（无 settings-about）
E/CA: Error: settings page chunk not loaded: about
```

设置根页仍正常打开；点「关于命令助手」得到空白页（标题栏「关于」在，内容为空），
无崩溃。截图：`build/logs/device-neg-settings.png`、`build/logs/device-neg-about.png`。
测完已删除 debug 覆盖层、重装 11 块的最终 APK。

## 6. 复现

```bash
cd /home/forest/StudioProjects/CA
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64
export ANDROID_HOME=/home/forest/Android/Sdk

# 1) 主构建：产出新 stdlib + 带 stub 的 script.cjs（首次 chunk 可能缺失，只告警）
node ./cabuildtools/main.mjs shellBuildDebug

# 2) 构建 11 块（assist 4 + settings 7 + settings 冒烟），并同步到 cadroid assets
node scripts/build-lazy-all.mjs

# 3) 再跑一次主构建：webpack UP-TO-DATE，shellWriteScript 把 11 块和 manifest 打进 APK
node ./cabuildtools/main.mjs shellBuildDebug

# 4) 真机 11 块冒烟（--no-build 复用上一步 APK）
scripts/device-lazy-suite.sh --no-build --serial <设备>
```

注意：`split/` 下的产物被 `.gitignore` 忽略；换机器/清构建后必须先做主构建拿到共享
stdlib，再重建 chunk，顺序反了会出现静默错绑（`docs/lazy-build-pipeline.md` 的已知限制 3/8）。

## 7. 剩余风险 / 缺口

| # | 风险 | 说明 |
|---|---|---|
| R1 | `CAAssistModule.kt` / `CASettings.kt` 还留着 | 已是死代码，DCE 已移除；删除需另开写作用域，本次未动 |
| R2 | assist 的缺块场景只做了加载期验证 | 4 块都成功加载；没有在真机做「去掉 assist-core」的 UI 降级测试（stub 的 show/hide/active 路径只在代码层保证） |
| R3 | 设置根页首次打开后缓存 | 若在 chunk 加载前打开设置（实际不可能，lazy 在 onModulesReady 同步加载），空页会缓存到 `resetGUI` |
| R4 | debug 覆盖层会盖主 manifest | `device-lazy-test.sh` 会写单块 debug manifest；跑完必须清掉，`device-lazy-suite.sh` 已自动改名处理 |
| R5 | APK 体积测量受增量缓存影响 | 22:09 的一次 package 得到 21.44 MB，clean asset/package 后为 20.76 MB；本文采用 clean 数值，主包体积以 `ca-kotlin.cjs` 为准 |
| R6 | chunk 与 stdlib 绑定 | 主包任何源码改动都可能改 stdlib 导出表，必须重跑第 2/3 步；本轮已用 hash 对比确认稳定 |
| R7 | `build-lazy-all.mjs` 的 `--sync` 需要 cadroid 可解析 | 依赖 `config/shell.json` 的自动探测；CI 上需设 `CADROID`/目录约定 |
