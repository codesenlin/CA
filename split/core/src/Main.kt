package ca.kotlin.splitcore

import ca.kotlin.core.installEventSender
import ca.kotlin.core.installGlobalUtils
import ca.kotlin.core.installInternal
import ca.kotlin.core.installMemSaver

/**
 * core chunk PoC：只包含 core 包，验证它可以独立编译成 JS。
 * 还不是最终入口；后续再把 UI/CA 基础接进来。
 */
fun main() {
    installInternal()
    installEventSender()
    installMemSaver()
    installGlobalUtils()
}
