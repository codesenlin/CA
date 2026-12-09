@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.ca.settings.installCaSettingsAbout
import ca.kotlin.ca.settings.installCaSettingsAppearanceIntellisense
import ca.kotlin.ca.settings.installCaSettingsCore
import ca.kotlin.ca.settings.installCaSettingsFcsCustom
import ca.kotlin.ca.settings.installCaSettingsPaste
import ca.kotlin.ca.settings.installCaSettingsPerformance
import ca.kotlin.ca.settings.installCaSettingsUserdataIo

/**
 * CA.Settings 的门面（主包侧，兼容入口）。
 *
 * 拆块说明见 docs/settings-split-plan.md 与 docs/settings-implementation.md：
 * settings 的源码已拆到 src/ca/settings/ 下，包名 `ca.kotlin.ca.settings`。
 * 主包构建时七块都会编进来，这里按「core（15 个 API 占位）→ 五个页面块 → 三个 API 覆盖块」
 * 的顺序安装，最终状态与拆分前的单文件 installCaSettings 等价。
 *
 * lazy 场景不编译本文件：由 split/settings-*.js 各自的 installCaSettingsXxx 入口安装。
 * 主包移除（方案 §5.4）需要改 src/ca/CA.kt 与 cabuildtools 的 manifest，不在本次改动范围内。
 */
fun installCaSettings(api: dynamic) {
    installCaSettingsCore(api)
    installCaSettingsAbout(api)
    installCaSettingsPerformance(api)
    installCaSettingsAppearanceIntellisense(api)
    installCaSettingsUserdataIo(api)
    installCaSettingsFcsCustom(api)
    installCaSettingsPaste(api)
}
