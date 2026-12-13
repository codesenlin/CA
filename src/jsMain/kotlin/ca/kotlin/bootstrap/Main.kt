package ca.kotlin.bootstrap

/**
 * Kotlin/JS 入口。
 *
 * 只做两件事：
 *   1. 安装 Rhino 启动壳（hooks / MapScript / ctx / Log / Loader），
 *      让后面的 Kotlin 模块和 lazy chunk 都能按旧约定访问全局；
 *   2. 暴露 CaKotlinBootstrap.start()。
 *
 * 实际的模块安装由构建产物末尾的启动层调用 start() 触发，并通过
 * Loader.load 在自己的线程里执行，保持原 init.cjs 的启动时序。
 */
fun main() {
    installShell()
    exposeBootstrap()
}
