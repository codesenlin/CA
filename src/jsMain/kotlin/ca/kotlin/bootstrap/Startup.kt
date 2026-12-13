package ca.kotlin.bootstrap

import ca.kotlin.core.Loader
import ca.kotlin.core.installEventSender
import ca.kotlin.core.installGlobalUtils
import ca.kotlin.core.installInternal
import ca.kotlin.core.installMemSaver
import ca.kotlin.ui.installUIHelp

/**
 * 启动编排（原 modules/bootstrap/init.cjs 的 Kotlin/JS 版本）。
 *
 * 构建产物在 Kotlin bundle 之后调用 CaKotlinBootstrap.start()；这里再用
 * Loader.load 开异步线程，按旧顺序执行：
 *
 *   installEntry()   // 原 bundle main()：Internal/EventSender/MemSaver/UIHelp/GlobalUtils
 *   installAll()     // Pending.kt 维护的唯一安装顺序
 *   G.initialize()   // UI 基础（supportFloat/shouldFloat 需要全部模块）
 *   ScriptInterface.onModulesReady()  // 原生开始加载 manifest 里的 lazy chunk
 *
 * 之后 Loader.load 自己会调用 MapScript.initialize()，与旧引导链一致。
 */
private var started = false

/** 原 bundle 入口的轻量安装：只注册小模块，不产生 UI/文件系统副作用。 */
private fun installEntry() {
    installInternal()
    installEventSender()
    installMemSaver()
    installUIHelp()
    installGlobalUtils()
    exposePending()
}

/** 由构建产物末尾的启动层调用；重复调用是空操作。 */
fun start() {
    if (started) return
    started = true
    val installer: () -> Unit = {
        installEntry()
        installAll()
        js("G").initialize()
        js("ScriptInterface").onModulesReady()
    }
    Loader.load(installer)
}

/** 把启动入口挂到 Rhino 的脚本全局，供构建产物末尾直接调用。 */
fun exposeBootstrap() {
    val api = js("({})")
    api.start = { start() }
    // Rhino 的脚本全局是 MapScript.global；Kotlin/JS 的 globalThis 在宿主里不一定等同。
    val global = if (js("typeof MapScript !== 'undefined'")) js("MapScript").global else js("globalThis")
    global.CaKotlinBootstrap = api
}
