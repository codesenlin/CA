@file:Suppress("LocalVariableName")

package ca.kotlin.ca.settings

/**
 * settings-performance：「性能与兼容性」页（方案 C 块，原 L456–816，
 * 其中 L527–577 的支持判断 helper 已提到 SettingsCommon.kt，与外观块共用）。
 */

private fun casPerformanceBoolItem(
    api: dynamic,
    id: String,
    name: String,
    description: String,
    onChange: dynamic
): dynamic {
    val o = casObj()
    o.id = id
    o.name = name
    o.type = "boolean"
    o.description = description
    o.get = { !casLooseEq(api.settings[id], false) }
    o.set = { v: dynamic ->
        api.settings[id] = casBool(v)
        if (casTruthy(onChange)) onChange(o)
        js("undefined")
    }
    return o
}

private val casAccelAbisJs: dynamic = js(
    "function () { try { return android.os.Build.SUPPORTED_ABIS.join('/'); } catch (e) { return '未知'; } }"
)

private fun casAccelJavaAvailable(): Boolean = try {
    casTruthy(js("Accel").available())
} catch (e: dynamic) {
    false
}

private fun casAccelQuickNative(): Boolean = try {
    casTruthy(js("ScriptInterface").quickWorkerAvailable())
} catch (e: dynamic) {
    false
}

private fun casRefreshSettingsPage() {
    try {
        js("Common").showSettings.refreshText()
    } catch (e: dynamic) {
        js("erp")(e)
    }
}

private fun casAdSupported(): Boolean = try {
    casTruthy(js("ScriptInterface").isAdSupported())
} catch (e: dynamic) {
    false
}

private fun casPrefBoolItem(
    name: String,
    description: String,
    getValue: dynamic,
    setValue: dynamic,
    onChange: dynamic
): dynamic {
    val o = casObj()
    o.name = name
    o.type = "boolean"
    o.description = description
    o.get = { casTruthy(getValue()) }
    o.set = { v: dynamic ->
        setValue(casBool(v))
        if (casTruthy(onChange)) onChange(o)
        js("undefined")
    }
    return o
}

private fun casSupportItem(
    api: dynamic,
    id: String,
    name: String,
    available: Boolean,
    availableDesc: String,
    unavailableDesc: String,
    onChange: dynamic
): dynamic {
    val o = casObj()
    o.name = name + (if (available) "" else " ✗")
    o.type = "boolean"
    o.disabled = !available
    o.description = if (available) availableDesc else unavailableDesc
    o.get = { available && !casLooseEq(api.settings[id], false) }
    o.set = { v: dynamic ->
        if (available) {
            api.settings[id] = casBool(v)
            if (casTruthy(onChange)) onChange(casBool(v))
        }
        js("undefined")
    }
    return o
}

private fun casIntegrationSection(page: dynamic, title: String) {
    page.push(casTagItem(title))
}

private fun casIntegrationText(page: dynamic, name: String, get: () -> String) {
    val o = casObj()
    o.name = name
    o.type = "custom"
    o.description = get()
    page.push(o)
}

private fun casBuildIntegrationDetail(api: dynamic): dynamic {
    val page = casArray()
    val abi = casPrimaryAbi()
    val sdk = casAndroidSdk()

    casIntegrationSection(page, "功能状态")
    casIntegrationText(page, "ID 缓存") { "内置" }

    val javaText = if (casAccelJavaAvailable()) "CAAccel 已集成" else "CAAccel 未集成"
    casIntegrationText(page, "Java 加速") { javaText }

    val quickText = when {
        sdk < 23 -> "需要 SDK 23"
        !casAccelQuickNative() -> "已达到 SDK 23\n原生库未加载 $abi"
        else -> "已达到 SDK 23\n原生库已加载 $abi"
    }
    casIntegrationText(page, "QuickJS 侧载") { quickText }

    val chelperRequired = if (abi.startsWith("riscv")) 37 else 21
    val chelperText = when {
        !casExtensionSupported("isCHelperAvailable") -> "未集成"
        sdk < chelperRequired -> "已集成\n需要 SDK $chelperRequired"
        !casCHelperRuntimeAvailable() -> "已集成\n已达到 SDK $chelperRequired\n原生库未加载 $abi"
        else -> "已集成\n已达到 SDK $chelperRequired\n原生库已加载 $abi"
    }
    casIntegrationSection(page, "扩展支持")
    casIntegrationText(page, "CHelper 解析内核") { chelperText }
    casIntegrationText(page, "PEWS-API") {
        if (casExtensionSupported("isPewsAvailable")) "已装配" else "未装配"
    }
    casIntegrationText(page, "安全粘贴控件") {
        val sdk = casAndroidSdk()
        val enabled = !casLooseEq(api.settings.enableSecurePaste, false)
        val osSupported = casTruthy(js("ScriptInterface").isSecurePasteSystemAvailable())
        val sdkLine = when {
            sdk < 23 -> "未达到 SDK 23"
            sdk < 36 -> "仅达到 SDK 23"
            else -> "已达到 SDK 36"
        }
        val osLine = if (osSupported) {
            "Android 操作系统支持安全粘贴"
        } else {
            "Android 操作系统不支持安全粘贴"
        }
        val capabilityLine = when {
            !enabled -> "粘贴操作完全不可用"
            osSupported -> "安全粘贴可用"
            sdk in 23..35 -> "常规粘贴可用"
            else -> "粘贴操作完全不可用"
        }
        "已集成\n$sdkLine\n$osLine\n$capabilityLine"
    }
    casIntegrationSection(page, "广告与统计")
    casIntegrationText(page, "开屏广告") {
        if (casAdSupported()) "优量汇 SDK 已装配\n原生库已加载 $abi" else "优量汇 SDK 未装配"
    }
    casIntegrationText(page, "匿名统计") {
        "TalkingDataSDK " + (if (casAnalyticsSupported()) "已集成" else "未集成")
    }
    return page
}

private fun casBuildPerformance(api: dynamic, self: dynamic): dynamic {
    val page = casArray()
    page.push(casTagItem("设备信息"))

    val info = casObj()
    info.type = "text"
    info.get = {
        "平台：Android SDK " + casAndroidSdk() + "\n" +
            "CPU：" + casAccelAbisJs()
    }
    page.push(info)

    self.integrationDetail = casBuildIntegrationDetail(api)
    page.push(casTagItem("集成信息"))
    val integration = casNavItem(
        "查看集成信息",
        "QuickJS、CHelper、PEWS、广告与统计",
        {
            js("Common").showSettings("集成信息", self.integrationDetail)
            js("undefined")
        }
    )
    page.push(integration)

    page.push(casTagItem("功能状态"))

    val cacheItem = casPerformanceBoolItem(
        api, "enableIdCache", "启用 ID 列表缓存",
        casPerformanceStatus(true, "")
    ) {
        casRefreshSettingsPage()
    }
    page.push(cacheItem)

    val javaAvailable = casAccelJavaAvailable()
    val javaItem = casPerformanceBoolItem(
        api, "enableJavaAccel", "启用 Java 加速" + (if (javaAvailable) "" else " ✗"),
        casPerformanceStatus(javaAvailable, "caaccel.jar 未加载")
    ) {
        casRefreshSettingsPage()
    }
    page.push(javaItem)

    val sdk = casAndroidSdk()
    val quickNative = casAccelQuickNative()
    val quickAvailable = sdk >= 23 && quickNative
    val quickReason = when {
        sdk < 23 -> "需要 Android 6.0（SDK 23）及以上"
        !quickNative -> "QuickJS 原生库未加载"
        else -> ""
    }
    val quickDescription = casPerformanceStatus(quickAvailable, quickReason)
    val quickItem = casPerformanceBoolItem(
        api, "enableQuickWorker", "启用 QuickJS 侧载" + (if (quickAvailable) "" else " ✗"), quickDescription
    ) { item: dynamic ->
        self.performanceRestartHint = true
        item.description = "$quickDescription\n需要重启命令助手后生效"
        casRefreshSettingsPage()
    }
    if (casTruthy(self.performanceRestartHint)) {
        quickItem.description = "$quickDescription\n需要重启命令助手后生效"
    }
    page.push(quickItem)
    page.push(casTagItem("扩展支持"))

    val chelperIntegrated = casCHelperRuntimeAvailable()
    page.push(casSupportItem(
        api, "enableCHelperSupport", "启用 CHelper 解析内核",
        chelperIntegrated,
        "状态：可用\n关闭后将强制使用内置解析器",
        "状态：不可用\n需要 CHelper AAR 及当前 ABI 对应的 so"
    ) { enabled: Boolean ->
        if (!enabled && casLooseEq(api.settings.commandEngine, "chelper")) {
            api.settings.commandEngine = "builtin"
        }
        casRefreshSettingsPage()
    })

    val pewsIntegrated = casExtensionSupported("isPewsAvailable")
    page.push(casSupportItem(
        api, "enablePewsSupport", "启用 PEWS-API 支持",
        pewsIntegrated,
        "状态：可用\n关闭后 WebSocket 服务器不可用",
        "状态：不可用\n需要 pews-api.jar 及其依赖"
    ) { enabled: Boolean ->
        if (!enabled) {
            try {
                js("WSServer").unload()
            } catch (e: dynamic) {
                js("erp")(e)
            }
        }
        casRefreshSettingsPage()
    })

    val securePasteItem = casPerformanceBoolItem(
        api, "enableSecurePaste", "启用安全粘贴控件",
        "Android 16+ 厂商系统可用\n关闭后输入栏不再显示粘贴按钮"
    ) {
        try {
            js("CA").refreshSecurePaste()
        } catch (e: dynamic) {
            js("erp")(e)
        }
        casRefreshSettingsPage()
    }
    page.push(securePasteItem)

    page.push(casTagItem("广告与信息收集"))

    val adsSupported = casAdSupported()
    val adsDescription = casPerformanceStatus(adsSupported, "未装配优量汇 SDK")
    val adsItem = casPrefBoolItem(
        "开屏广告" + (if (adsSupported) "" else " ✗"),
        adsDescription,
        { js("ScriptInterface").getAdsEnabled() },
        { v: dynamic -> js("ScriptInterface").setAdsEnabled(casBool(v)) },
    ) { item: dynamic ->
        self.adRestartHint = true
        item.description = "$adsDescription\n需要重启命令助手后生效"
        casRefreshSettingsPage()
    }
    if (casTruthy(self.adRestartHint)) {
        adsItem.description = "$adsDescription\n需要重启命令助手后生效"
    }
    page.push(adsItem)

    val analyticsSupported = casAnalyticsSupported()
    val analyticsItem = casPrefBoolItem(
        "匿名统计" + (if (analyticsSupported) "" else " ✗"),
        casPerformanceStatus(analyticsSupported, "TalkingDataSDK 未集成"),
        { js("ScriptInterface").getAnalyticsEnabled() },
        { v: dynamic -> js("ScriptInterface").setAnalyticsEnabled(casBool(v)) },
    ) {
        casRefreshSettingsPage()
    }
    page.push(analyticsItem)
    return page
}

// ---------------- 安装（页面注册） ----------------

/** 注册「性能与兼容性」页 builder；API 成员由 settings-core 负责。 */
fun installCaSettingsPerformance(api: dynamic) {
    casSettingsRegistry().pages.performance = { a: dynamic, s: dynamic ->
        casBuildPerformance(a, s)
    }
}
