package ca.kotlin.bootstrap

import ca.kotlin.core.installEventSender
import ca.kotlin.core.installGlobalUtils
import ca.kotlin.core.installInternal
import ca.kotlin.core.installMemSaver
import ca.kotlin.ui.installUIHelp

/**
 * Kotlin/JS 入口。
 *
 * 聚合 installAll / LockClasses 也在这里，core 包不再反向依赖 ui/ca，
 * 方便后续把 core 拆成独立 chunk。
 */
fun main() {
    installInternal()
    installEventSender()
    installMemSaver()
    installUIHelp()
    installGlobalUtils()
    exposePending()
}
