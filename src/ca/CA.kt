package ca.kotlin.ca

import ca.kotlin.core.*


/**
 * modules/CA.js 的总装入口。
 *
 * 大模块已拆成 lazy chunk（assist ×4、settings ×7、library ×3，见 docs/integration.md）：
 * 主包只保留首屏需要的启动组，以及一组不会抛异常的空壳；manifest 里的 chunk
 * 加载后由各自 installCaXxx 覆盖到同一个 CA 对象上。
 *
 * Library 的 manager / Icon / Features / checkPackVer 依赖启动链路，留在主包；
 * 源管理、拓展包管理、在线/模式/背景/图标/捐赠 UI 拆到 library-man /
 * library-menus / library-views 三块，启动期先由 installCaLibraryStub 占位。
 */
private val caApi: dynamic = js("({})")

/** lazy chunk 缺失时的保底提示；首屏不依赖它，出错也不能打断启动。 */
private fun caLazyMissing(feature: dynamic): dynamic {
    try {
        js("Common").toast("模块尚未加载：" + feature)
    } catch (e: dynamic) {
        // 提示失败也不能影响调用方
    }
    return js("undefined")
}

/**
 * CA.Assist 的占位对象。
 *
 * assist-* 四个 chunk 加载后，assist-core 会整体替换 CA.Assist；chunk 缺失或安装
 * 失败时，首屏对 active / show / hide 的读写仍然可用，编辑入口只 toast 不抛异常。
 * 这里刻意不引用 ca.kotlin.ca.assist：否则主包会把四块实现一起编进来。
 */
private fun buildCaAssistStub(): dynamic {
    val asApi = js("({})")
    asApi.active = false
    asApi.show = {
        asApi.active = true
        js("undefined")
    }
    asApi.hide = {
        asApi.active = false
        js("undefined")
    }
    asApi.refreshCommand = { js("undefined") }
    asApi.paramAdapter = { _e: dynamic, _i: dynamic, _a: dynamic -> js("undefined") }
    asApi.editParam = { _e: dynamic, _c: dynamic, _o: dynamic -> js("undefined") }
    asApi.editParamDialog = { _s: dynamic, _e: dynamic, _c: dynamic, _o: dynamic ->
        caLazyMissing("editParamDialog")
    }
    asApi.editParamEnum = { _e: dynamic, _c: dynamic, _o: dynamic -> js("undefined") }
    asApi.editParamJSON = { _e: dynamic, _c: dynamic, _o: dynamic ->
        caLazyMissing("editParamJSON")
    }
    asApi.editParamPosition = { _s: dynamic, _e: dynamic, _c: dynamic, _o: dynamic ->
        caLazyMissing("editParamPosition")
    }
    asApi.editParamSelector = { _s: dynamic, _e: dynamic, _c: dynamic, _o: dynamic ->
        caLazyMissing("editParamSelector")
    }
    asApi.smallVMaker = { _h: dynamic -> js("null") }
    asApi.smallVBinder = { _h: dynamic, _s: dynamic -> js("undefined") }
    asApi.getParamType = { _cp: dynamic -> "文本" }
    asApi.formatPattern = { _cmd: dynamic, _p: dynamic -> "" }
    asApi.getPatternDescription = { _cmd: dynamic, _p: dynamic -> "" }
    asApi.chooseCommand = { _cb: dynamic, _o: dynamic -> caLazyMissing("chooseCommand") }
    asApi.choosePatterns = { _cmd: dynamic, _cb: dynamic, _o: dynamic ->
        caLazyMissing("choosePatterns")
    }
    asApi.editComponent = { _s: dynamic, _e: dynamic, _c: dynamic, _o: dynamic ->
        caLazyMissing("editComponent")
    }
    return asApi
}

/** settings 的 15 个 API 占位；settings-core chunk 加载后逐个覆盖。 */
private fun installCaSettingsStub(api: dynamic) {
    api.showSettings = { caLazyMissing("showSettings") }
    api.resetGUI = { js("undefined") }
    api.importSettings = { _f: dynamic -> caLazyMissing("importSettings") }
    api.exportSettings = { caLazyMissing("exportSettings") }
    api.manageErrors = { caLazyMissing("manageErrors") }
    api.listErrors = { caLazyMissing("listErrors") }
    api.showFCS = { _v: dynamic -> caLazyMissing("showFCS") }
    api.hideFCS = { caLazyMissing("hideFCS") }
    api.showCustomExpression = { caLazyMissing("showCustomExpression") }
    api.showCustomExpEdit = { _cb: dynamic -> caLazyMissing("showCustomExpEdit") }
    api.isMinecraftTextbox = { _p: dynamic -> false }
    api.performPaste = { _cmd: dynamic, _warn: dynamic -> caLazyMissing("performPaste") }
    api.showPaste = { caLazyMissing("showPaste") }
    api.hidePaste = { caLazyMissing("hidePaste") }
    api.showPasteDelaySet = { _cb: dynamic -> caLazyMissing("showPasteDelaySet") }
}

/** favorite 的 API 占位；lazy 加载后由 installCaFavorite 覆盖。 */
private fun installCaFavoriteStub(api: dynamic) {
    api.showFavEditDialog = { _s: dynamic, _o: dynamic -> caLazyMissing("showFavEditDialog") }
    api.showAssist = { _s: dynamic -> caLazyMissing("showAssist") }
    api.hideAssist = { js("undefined") }
    api.showHistoryEdit = { _s: dynamic, _p: dynamic, _cb: dynamic ->
        caLazyMissing("showHistoryEdit")
    }
    api.showFavoriteEdit = { _s: dynamic, _d: dynamic, _cb: dynamic ->
        caLazyMissing("showFavoriteEdit")
    }
    api.performExit = {
        try {
            js("ScriptInterface").quit()
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    }
}

/** idlist 的 API 占位；lazy 加载后由 installCaIdList 覆盖。 */
private fun installCaIdListStub(api: dynamic) {
    api.checkFeatures = { js("undefined") }
    api.hasFeature = { _f: dynamic -> false }
    api.Features = js("({})")
    api.drawQRCode = { _b: dynamic, _c: dynamic, _d: dynamic -> js("undefined") }
    api.showDonateDialog = { _s: dynamic, _d: dynamic -> js("undefined") }
    api.chooseIDList = { _cb: dynamic -> js("undefined") }
    api.buildIDList = { list: dynamic -> list }
    api.idListCachePath = { "" }
    api.idListCacheKey = { _n: dynamic -> "" }
    api.loadIDListDiskCache = { _k: dynamic -> js("null") }
    api.saveIDListDiskCache = { _k: dynamic, _b: dynamic -> js("undefined") }
    api.prewarmIDList = { js("undefined") }
    api.filterIDList = { texts: dynamic, _s: dynamic -> texts }
    api.showIDList = { _s: dynamic, _l: dynamic, _cb: dynamic -> js("undefined") }
    api.SpecialTips = js("[]")
    api.getTip = { "" }
}

/**
 * batch 的 API 占位；lazy 加载后由 batch-core（SpecialTips/getTip/参数表/showActions）、
 * batch-pattern（BatchPattern）、batch-builder（showBatchBuilder）三块分别覆盖。
 */
private fun installCaBatchStub(api: dynamic) {
    api.SpecialTips = js("[]")
    api.getTip = { "" }
    api.showBatchBuilder = { _s: dynamic, _t: dynamic, _r: dynamic -> caLazyMissing("showBatchBuilder") }
    api.BatchPattern = js("({})")
    api.createParamTable = { t: dynamic -> t }
    api.createParamRow = { _t: dynamic, v: dynamic -> v }
    api.createParamTextbox = { o: dynamic -> o }
    api.createVariableSelector = { _o: dynamic, _w: dynamic, _t: dynamic, _h: dynamic -> js("null") }
    api.PluginMenu = js("[]")
    api.PluginExpression = js("[]")
    api.showActions = { _s: dynamic, _a: dynamic, _d: dynamic -> caLazyMissing("showActions") }
}

/** agreement 的 API 占位；lazy 加载后由 installCaAgreement 覆盖。 */
private fun installCaAgreementStub(api: dynamic) {
    api.showActions = { _s: dynamic, _a: dynamic, _d: dynamic -> caLazyMissing("showActions") }
    api.showActionEdit = { _s: dynamic, _a: dynamic, _cb: dynamic, _da: dynamic ->
        caLazyMissing("showActionEdit")
    }
    api.Actions = js("[]")
    api.showAgreement = { _cb: dynamic -> caLazyMissing("showAgreement") }
    api.showAgreementSync = { caLazyMissing("showAgreementSync") }
}

/**
 * IntelliSense 的启动占位。
 *
 * smart 输入补全已拆成三个 lazy chunk（intellisense-core / -param / -ui）：
 * 启动期只保留 initLibrary 写入的 `library` 引用；三块都在这同一个对象上原地补
 * 方法（不换对象），所以这里给完整公开 API 面挂空实现——缺任意一块时调用退化
 * 为 undefined，不会因为属性不存在而抛错。
 */
private fun buildCaIntelliSenseStub(): dynamic {
    val noop = { js("undefined") }
    val isApi = js("({})")
    isApi.library = js("null")
    isApi.show = noop
    isApi.hide = noop
    isApi.showHelp = noop
    isApi.showMoreUsage = noop
    isApi.apply = noop
    isApi.callDelay = { _s: dynamic -> js("undefined") }
    isApi.proc = { _s: dynamic -> js("undefined") }
    isApi.procCmd = { _s: dynamic -> js("undefined") }
    isApi.procParams = { _c: dynamic -> js("undefined") }
    isApi.matchParam = { _cp: dynamic, _ps: dynamic, _pp: dynamic -> js("undefined") }
    isApi.getParamTag = { _cp: dynamic, _ms: dynamic, _mt: dynamic, _md: dynamic ->
        js("undefined")
    }
    isApi.procSelector = { _cp: dynamic, _ps: dynamic -> js("undefined") }
    isApi.procPosition = { _cp: dynamic, _ps: dynamic -> js("undefined") }
    isApi.matchString = { _ps: dynamic, _a: dynamic, _r: dynamic -> js("undefined") }
    isApi.assistJSON = { _p: dynamic -> js("undefined") }
    isApi.getParserCompletions =
        { _t: dynamic, _ps: dynamic, _o: dynamic, _n: dynamic -> js("undefined") }
    isApi.isSelectorComplete = { _s: dynamic -> js("undefined") }
    isApi.parseSelectorPath = { _s: dynamic -> js("undefined") }
    isApi.getSelectorParamCompletions =
        { _i: dynamic, _b: dynamic, _s: dynamic, _a: dynamic, _o: dynamic -> js("undefined") }
    isApi.getSchemaByContext = { _c: dynamic, _t: dynamic -> js("undefined") }
    isApi.removeKeysFromSchema = { _s: dynamic, _k: dynamic -> js("undefined") }
    return isApi
}

/** 启动组：UI 首屏需要的 CA 基础。 */
fun installCaStartup(api: dynamic = caApi) {
    // 大块实现不在主包里：先挂空壳，manifest 的 lazy chunk 加载后覆盖。
    api.Assist = buildCaAssistStub()
    installCaSettingsStub(api)
    installCaFavoriteStub(api)
    installCaIdListStub(api)
    installCaBatchStub(api)
    installCaAgreementStub(api)

    // 原 CA.js 末尾的对象字面量属性；先挂好，避免组安装期读到缺失字段。
    api.Library = buildCaLibraryModule()
    api.IntelliSense = buildCaIntelliSenseStub()
    // Library 的 UI 三块在 manifest 里；启动期先给同一 CA 对象挂不会抛异常的空壳。
    installCaLibraryStub(api)

    installCaCore(api)
    installCaIcon(api)
    installCaMain(api)
}

/** 延迟组：只装启动链必需、又不值得进 startup 的 Library core（Icon / Features）。 */
fun installCaLazy(api: dynamic = caApi) {
    installCaLibraryCore(api)
}

fun installCA() {
    installCaStartup(caApi)
    installCaLazy(caApi)
    // 供后续 lazy chunk 通过 globalThis.CaKotlin.installLazy(CA) 继续安装。
    val bridge = js("({})")
    bridge.installLazy = { api: dynamic ->
        installCaLazy(api)
        js("undefined")
    }
    // Rhino 的脚本全局是 MapScript.global；不能只挂 Kotlin/JS 的 globalThis。
    js("(typeof MapScript !== 'undefined' ? MapScript.global : globalThis).CaKotlin = bridge")

    if (js("typeof MapScript !== 'undefined'")) {
        MapScript.loadModule("CA", caApi)
    }
}
