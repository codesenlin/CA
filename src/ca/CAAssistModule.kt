@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.ca.assist.buildCaAssistModule as assembleCaAssistModule
import ca.kotlin.ca.assist.installCaAssistComponentOn
import ca.kotlin.ca.assist.installCaAssistDialogOn
import ca.kotlin.ca.assist.installCaAssistGeoOn

/**
 * CA.Assist 的门面（主包侧，兼容入口）。
 *
 * 拆分说明见 docs/assist-implementation.md：assist 的源码已按方案拆到 src/ca/assist/ 下，
 * 包名是 `ca.kotlin.ca.assist`（与主包分开：拆出来的公共层 helper 变成 internal 后，会和
 * ca/base 里同名 private helper 在同一包里互相遮蔽，Kotlin 没有更细的隔离粒度，拆包是最小改动）。
 *
 * 这里保留 `ca.kotlin.ca.buildCaAssistModule()` 这个 FQN 给 CA.kt 用（CA.kt 未改动）：
 * 主包把四块全部编进来，因此在这里直接补齐五个跨块方法，行为与拆分前一致。
 *
 * lazy chunk 场景不编这个文件：assist-core 用带占位的 buildCaAssistModule 建门面，
 * B/C/D 再通过 installCaAssistDialog / Geo / Component 覆盖（方案 §6.3/§6.4）。
 * 等方案 §7.3/§7.4 的集成（CA.kt 换 stub + manifest 注册四个 chunk）落地后，这个文件可以删掉。
 */
fun buildCaAssistModule(): dynamic {
    val asApi = assembleCaAssistModule()
    installCaAssistDialogOn(asApi)
    installCaAssistGeoOn(asApi)
    installCaAssistComponentOn(asApi)
    return asApi
}
