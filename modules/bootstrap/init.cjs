Loader.load(function () {
	// Kotlin bundle 先加载，随后由 installAll() 按原启动顺序安装全部模块。
	Loader.fromFile("../../build/outputs/kotlin-js/Internal.kotlin.cjs")
	CaKotlinPending.installAll();
	// G 的 onCreate 只建立 UI 基础，supportFloat/shouldFloat 需要在全部模块装载后初始化。
	G.initialize();
	// 通知原生：主模块已安装完，可以加载 manifest 里的 lazy chunk。
	ScriptInterface.onModulesReady();
});
