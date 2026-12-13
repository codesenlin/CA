@file:Suppress("LocalVariableName")

package ca.kotlin.ca.settings

/**
 * settings-appearance-intellisense：「外观」+「智能补全」两页（方案 D 块，原 L1218–1759）。
 * 这两块共用输入框/主题相关 helper，合并成一个 chunk 是方案里实测最大的 42.5 KB 块。
 */

private fun casSystemDarkTheme(): String = try {
    if (casTruthy(js("ScriptInterface").isSystemDarkMode())) "dark" else "light"
} catch (e: dynamic) {
    "light"
}

private fun casReopenAppearance(api: dynamic, self: dynamic) {
    // 每次主题/跟随切换都真正重建，不能依赖只重置一次的 self.refresh。
    api.resetGUI()
    api.showMain(true)
    api.showIcon()
    js("Common").showSettingsAfterReset(self.root, self.appearance)
}

private fun casBuildAppearance(api: dynamic, self: dynamic): dynamic {
    val appearance = casArray()

    appearance.push(casTagItem("主题和动画"))

    val theme = casObj()
    theme.name = "界面主题"
    theme.type = "custom"
    theme.get = {
        if (casLooseEq(api.settings.followSystemTheme, false)) {
            js("Common").theme.name
        } else if (!casLooseEq(api.settings.themeAuto, false)) {
            js("Common").theme.name
        } else {
            "跟随系统（" + js("Common").theme.name + "）"
        }
    }
    theme.onclick = {
        js("Common").showChangeTheme({
            val picked = casString(js("Common").theme.id)
            val auto = casLooseEq(picked, "auto")
            api.settings.followSystemTheme = auto
            api.settings.themeAuto = auto
            if (!auto) api.settings.theme = picked
            casReopenAppearance(api, self)
            js("undefined")
        })
        js("undefined")
    }
    appearance.push(theme)

    val follow = casObj()
    follow.name = "跟随系统深色模式"
    follow.type = "boolean"
    follow.description = "按 Android 系统的深色模式自动切换浅色/深色主题"
    follow.get = { !casLooseEq(api.settings.followSystemTheme, false) }
    follow.set = { v: dynamic ->
        val enabled = casBool(v)
        api.settings.followSystemTheme = enabled
        if (enabled) {
            api.settings.themeAuto = true
            js("Common").loadTheme("auto")
        } else {
            api.settings.themeAuto = false
            val base = try {
                casString(js("Common").theme.baseId)
            } catch (e: dynamic) {
                api.settings.theme
            }
            api.settings.theme = base
            js("Common").loadTheme(base)
        }
        casReopenAppearance(api, self)
        js("undefined")
    }
    appearance.push(follow)

    appearance.push(casBoolSettingsItem("noAnimation", "关闭动画", "关闭部分动画以减轻卡顿", self))
    appearance.push(casTagItem("悬浮图标"))

    val iconStyle = casObj()
    iconStyle.name = "图标样式"
    iconStyle.type = "custom"
    iconStyle.get = { "点击以修改" }
    iconStyle.onclick = {
        api.showIconChooser({
            if (casTruthy(api.showIcon.refresh)) api.showIcon.refreshIcon()
            js("undefined")
        })
        js("undefined")
    }
    appearance.push(iconStyle)

    val iconSize = casObj()
    iconSize.name = "图标大小"
    iconSize.type = "seekbar"
    iconSize.values = casArray(0.25, 0.5, 0.75, 1, 1.25, 1.5, 1.75, 2, 2.5, 3, 4)
    iconSize.current = casThis1Js { it: dynamic, p: dynamic ->
        casAdd(casParseInt(casMul(it.values[p], 100)), "%")
    }
    iconSize.max = 10
    iconSize.get = casThis0Js { it: dynamic ->
        val i = it.values.indexOf(api.settings.iconSize)
        if (casGe(i, 0)) i else 3
    }
    iconSize.set = casThis1Js { it: dynamic, v: dynamic ->
        api.settings.iconSize = it.values[v]
        if (casTruthy(api.showIcon.refresh)) {
            api.showIcon.refreshIcon()
            api.showIcon.refreshPos()
        }
        js("undefined")
    }
    appearance.push(iconSize)

    val alpha = casObj()
    alpha.name = "不透明度"
    alpha.type = "seekbar"
    alpha.current = { p: dynamic -> if (casLooseEq(p, 0)) "自动" else casAdd(p, "0%") }
    alpha.max = 10
    alpha.get = { if (casIsNaN(api.settings.iconAlpha)) 0 else api.settings.iconAlpha }
    alpha.set = { v: dynamic ->
        api.settings.iconAlpha = v
        if (casTruthy(api.showIcon.refresh)) api.showIcon.refreshAlpha()
        js("undefined")
    }
    appearance.push(alpha)

    val drag = casObj()
    drag.name = "拖动方式"
    drag.type = "custom"
    drag.list = casArray("自由拖动", "自动贴边", "固定")
    drag.get = casThis0Js { it: dynamic ->
        if (casIn(api.settings.iconDragMode, it.list)) {
            it.list[api.settings.iconDragMode]
        } else {
            api.settings.iconDragMode = 0
            it.list[0]
        }
    }
    drag.onclick = casThis1Js { it: dynamic, fset: dynamic ->
        js("Common").showListChooser(it.list, { i: dynamic ->
            api.settings.iconDragMode = i
            if (casTruthy(api.showIcon.refresh)) api.showIcon.refreshPos()
            fset()
            js("undefined")
        })
        js("undefined")
    }
    appearance.push(drag)

    val autoHide = casBoolSettingsItem("autoHideIcon", "自动隐藏悬浮窗", null, self)
    autoHide.hidden = { !casLooseEq(js("MapScript").host, "BlockLauncher") }
    appearance.push(autoHide)

    val quickBar = casObj()
    quickBar.name = "快捷栏动作菜单"
    quickBar.type = "custom"
    quickBar.get = { casAdd(casLength(api.settings.quickBarActions), "个动作") }
    quickBar.onclick = { fset: dynamic ->
        api.showActionEdit(api.settings.quickBarActions, fset, api.quickBarDefaultActions)
        js("undefined")
    }
    appearance.push(quickBar)

    appearance.push(casTagItem("悬浮窗"))

    val unfocused = casObj()
    unfocused.name = "不活跃时不透明度"
    unfocused.type = "seekbar"
    unfocused.current = { p: dynamic -> casAdd(p, "%") }
    unfocused.max = 100
    unfocused.get = {
        if (casIsNaN(api.settings.unfocusedAlpha)) 70 else casMul(api.settings.unfocusedAlpha, 100)
    }
    unfocused.set = { v: dynamic ->
        val value = casDiv(v, 100)
        api.settings.unfocusedAlpha = value
        js("PopupPage").setAlpha(1, value)
        js("undefined")
    }
    appearance.push(unfocused)

    appearance.push(casTagItem("命令生成器"))

    val bgImage = casObj()
    bgImage.name = "背景图片"
    bgImage.type = "custom"
    bgImage.get = { "点击选择" }
    bgImage.onclick = {
        api.showManageBgImage({
            self.refresh(true)
            js("undefined")
        })
        js("undefined")
    }
    appearance.push(bgImage)

    appearance.push(casBoolSettingsItem("keepWhenIME", "禁用压缩列表栏", "当输入法弹出时不再压缩列表栏", self))

    val split = casBoolSettingsItem("splitScreenMode", "双栏模式", "推荐大屏手机/Pad使用", self)
    split.refresh = self.refresh
    appearance.push(split)

    val longClick = casBoolSettingsItem("openMenuByLongClick", "长按输入栏打开菜单", null, self)
    longClick.refresh = self.refresh
    appearance.push(longClick)

    val clear = casBoolSettingsItem("showClearButton", "显示输入栏右侧的删除图标", null, self)
    clear.refresh = self.refresh
    appearance.push(clear)

    appearance.push(casBoolSettingsItem("noWebImage", "不加载图片", "加载网页时不加载图片", self))

    return appearance
}

private fun casReloadIntellisenseSettings(self: dynamic) {
    // 只刷新动态区，外层输入框/拓展包不重建。
    js("Common").showSettings.refreshText()
}

private fun casChooserItem(text: dynamic, description: dynamic): dynamic {
    val item = casObj()
    item.text = text
    item.description = description
    return item
}

private fun casCHelperPackList(): dynamic {
    val result = casArray()
    try {
        val names = js("ctx").getAssets().list("cpack")
        val nameCount = names.length as Int
        var i = 0
        while (i < nameCount) {
            val n = casString(names[i])
            val m = js("new RegExp('^([a-z]+)-(vanilla|experiment)-(.+)\\.cpack$')").exec(n)
            if (casTruthy(m)) {
                val kind = casString(m[1])
                val variant = casString(m[2])
                val version = casString(m[3])
                val item = casObj()
                item.id = kind + "-" + variant
                item.pack = n
                val title = when {
                    casLooseEq(kind, "release") -> "正式版"
                    casLooseEq(kind, "beta") -> "测试版"
                    casLooseEq(kind, "netease") -> "网易版"
                    else -> kind
                }
                item.name = title + " " + version +
                    (if (casLooseEq(variant, "experiment")) " 实验性玩法" else "")
                result.push(item)
            }
            i++
        }
    } catch (e: dynamic) {
        js("erp")(e)
    }
    return result
}

private fun casCHelperPackInfo(api: dynamic): dynamic {
    val packs = casCHelperPackList()
    val packCount = packs.length as Int
    var i = 0
    while (i < packCount) {
        if (casLooseEq(packs[i].id, api.settings.chelperPack)) return packs[i]
        i++
    }
    if ((packs.length as Int) > 0) return packs[0]
    val fallback = casObj()
    fallback.id = ""
    fallback.pack = ""
    fallback.name = "未找到内核资源"
    return fallback
}

private fun casCHelperPackName(api: dynamic): String = casString(casCHelperPackInfo(api).pack)

private fun casBuildIntellisense(api: dynamic, self: dynamic): dynamic {
    val intellisense = casArray()

    intellisense.push(casTagItem("解析器"))

    if (casLooseEq(api.settings.commandEngine, "chelper") &&
        (!casExtensionSupported("isCHelperAvailable") || casLooseEq(api.settings.enableCHelperSupport, false))) {
        api.settings.commandEngine = "builtin"
    }

    val iiEngine = casObj()
    iiEngine.name = "命令引擎"
    iiEngine.description = "选择命令解析与补全使用的引擎"
    iiEngine.type = "custom"
    iiEngine.get = {
        if (casLooseEq(api.settings.commandEngine, "chelper")) "CHelper（Alpha）" else "内置解析器"
    }
                            iiEngine.onclick = {
                                js("Common").showListChooser(casArray(
            casChooserItem("内置解析器", "命令助手自带的解析器"),
            casChooserItem("CHelper（Alpha）", "实验性，来自 Yancey/CHelper 的解析内核")
        ), { i: dynamic ->
            if (casLooseEq(i, 1)) {
                try {
                      if (!casCHelperRuntimeAvailable()) {
                          js("Common").toast("CHelper 内核资源缺失或当前 ABI/SDK 不支持")
                      } else if (casLooseEq(api.settings.enableCHelperSupport, false)) {
                          js("Common").toast("请先在性能与兼容性中启用 CHelper 支持")
                      } else {
                          api.settings.commandEngine = "chelper"
                          js("Common").toast("已切换为 CHelper（Alpha）")
                      }
                } catch (e: dynamic) {
                    js("erp")(e)
                    js("Common").toast("切换失败：$e")
                }
            } else {
                api.settings.commandEngine = "builtin"
                js("Common").toast("已切换为内置解析器")
            }
            casReloadIntellisenseSettings(self)
            js("undefined")
        })
        js("undefined")
    }
    intellisense.push(iiEngine)

    val iiPack = casObj()
    iiPack.name = "内核版本"
    iiPack.description = "CHelper 使用的命令库版本，与拓展包无关"
    iiPack.type = "custom"
    iiPack.hidden = { !casLooseEq(api.settings.commandEngine, "chelper") }
    iiPack.get = { casCHelperPackInfo(api).name }
                        iiPack.onclick = {
                            val packs = casCHelperPackList()
        val options = casArray()
        val count = packs.length as Int
        var i = 0
        while (i < count) {
            options.push(casChooserItem(packs[i].name, packs[i].pack))
            i++
        }
        js("Common").showListChooser(options, { index: dynamic ->
            if (casGe(index, 0) && casLt(index, packs.length as Int)) {
                api.settings.chelperPack = packs[index].id
            }
            casReloadIntellisenseSettings(self)
            js("undefined")
        })
        js("undefined")
    }
    intellisense.push(iiPack)

    val iiMode = casObj()
    iiMode.name = "智能模式"
    iiMode.type = "custom"
    iiMode.hidden = { casLooseEq(api.settings.commandEngine, "chelper") }
    iiMode.get = {
        val t = api.settings.iiMode
        if (casLooseEq(t, 1)) "初学者模式"
        else if (casLooseEq(t, 2)) "专家模式"
        else if (casLooseEq(t, 3)) "自动选择"
        else "关闭"
    }
    iiMode.onclick = {
        api.showModeChooser({
            self.refresh(true)
            js("undefined")
        })
        js("undefined")
    }
    intellisense.push(iiMode)

    val senseDelay = casBoolSettingsItem("senseDelay", "启用多线程", "IntelliSense 将不会即时输出结果以避免卡顿", self)
    senseDelay.hidden = { casLooseEq(api.settings.commandEngine, "chelper") }
    intellisense.push(senseDelay)

    intellisense.push(casTagItem("输入框"))

    intellisense.push(casBoolSettingsItem("autoFormatCmd", "启用样式代码显示", "输入框会自动解释输入命令中的样式代码", self))

    val pasteMode = casObj()
    pasteMode.name = "粘贴模式"
    pasteMode.type = "custom"
    pasteMode.list = casArray(casTextItem("仅复制"), casTextItem("复制并显示粘贴栏"), casTextItem("复制并立即粘贴"))
    pasteMode.get = casThis0Js { it: dynamic ->
        if (casIn(api.settings.pasteMode, it.list)) {
            it.list[api.settings.pasteMode].text
        } else {
            api.settings.pasteMode = 1
            it.list[1].text
        }
    }
    pasteMode.onclick = casThis1Js { it: dynamic, fset: dynamic ->
        js("Common").showListChooser(it.list, { i: dynamic ->
            api.settings.pasteMode = i
            fset()
            js("undefined")
        })
        js("undefined")
    }
    intellisense.push(pasteMode)

    val pasteGravity = casObj()
    pasteGravity.name = "粘贴栏位置"
    pasteGravity.type = "custom"
    pasteGravity.list = casArray(casTextItem("左侧"), casTextItem("右侧"))
    pasteGravity.get = casThis0Js { it: dynamic ->
        if (casIn(api.settings.pasteBarGravity, it.list)) {
            it.list[api.settings.pasteBarGravity].text
        } else {
            api.settings.pasteBarGravity = 0
            it.list[0].text
        }
    }
    pasteGravity.onclick = casThis1Js { it: dynamic, fset: dynamic ->
        js("Common").showListChooser(it.list, { i: dynamic ->
            api.settings.pasteBarGravity = i
            fset()
            api.hidePaste()
            js("undefined")
        })
        js("undefined")
    }
    intellisense.push(pasteGravity)

    val pasteDelay = casObj()
    pasteDelay.name = "粘贴延迟"
    pasteDelay.type = "custom"
    pasteDelay.hidden = {
        casLooseEq(js("MapScript").host, "AutoJs") || casLooseEq(js("MapScript").host, "Android")
    }
    pasteDelay.get = {
        val v = if (casIsNaN(api.settings.pasteDelay)) 2 else casDiv(api.settings.pasteDelay, 20)
        if (casGt(v, 0)) casAdd(v, "秒") else "无"
    }
    pasteDelay.onclick = { fset: dynamic ->
        api.showPasteDelaySet(fset)
        js("undefined")
    }
    intellisense.push(pasteDelay)

    val overwrite = casBoolSettingsItem(
        "overwriteMCTextbox",
        "替换MC文本框文本",
        "粘贴文本时会自动将文本框中原来的文本替换为新的文本，而不是直接粘贴",
        self
    )
    overwrite.hidden = {
        !(casLooseEq(js("MapScript").host, "AutoJs") || casLooseEq(js("MapScript").host, "Android"))
    }
    intellisense.push(overwrite)

    intellisense.push(casTagItem("拓展包"))

    val localLib = casObj()
    localLib.name = "本地拓展包"
    localLib.type = "custom"
    localLib.get = { casAdd(casLength(api.settings.enabledLibrarys), "个已启用") }
    localLib.onclick = { fset: dynamic ->
        api.showLibraryMan({
            fset()
            js("undefined")
        })
        js("undefined")
    }
    intellisense.push(localLib)

    val gameVersion = casObj()
    gameVersion.name = "游戏版本"
    gameVersion.description = "命令助手只会解析适合该游戏版本的内容"
    gameVersion.type = "custom"
    gameVersion.get = { js("NeteaseAdapter").getMinecraftVersion() }
    gameVersion.onclick = { fset: dynamic ->
        js("NeteaseAdapter").switchVersion({
            val progress = js("Common").showProgressDialog()
            progress.setText("正在重新加载拓展包……")
            api.checkFeatures()
            if (!casTruthy(api.Library.initLibrary({ _fl: dynamic ->
                    js("Common").toast(casAdd(casAdd("版本已切换为", js("getMinecraftVersion")()), "。"))
                    progress.close()
                    fset()
                    js("undefined")
                }))
            ) {
                progress.close()
                js("Common").toast("无法加载拓展包，请稍后重试")
                fset()
            }
            js("undefined")
        })
        js("undefined")
    }
    intellisense.push(gameVersion)

    val autoUpdate = casObj()
    autoUpdate.name = "自动更新"
    autoUpdate.type = "custom"
    autoUpdate.list = casArray(casTextItem("关闭"), casTextItem("检测更新并提示"), casTextItem("检测更新并下载"))
    autoUpdate.get = casThis0Js { it: dynamic ->
        if (casIn(api.settings.libraryAutoUpdate, it.list)) {
            it.list[api.settings.libraryAutoUpdate].text
        } else {
            api.settings.libraryAutoUpdate = 1
            it.list[1].text
        }
    }
    autoUpdate.onclick = casThis1Js { it: dynamic, fset: dynamic ->
        js("Common").showListChooser(it.list, { i: dynamic ->
            api.settings.libraryAutoUpdate = i
            fset()
            js("undefined")
        })
        js("undefined")
    }
    intellisense.push(autoUpdate)

    val source = casObj()
    source.name = "拓展包源"
    source.type = "custom"
    source.get = {
        val srcs = api.Library.enabledSources()
        casAdd(casLength(srcs), "个已启用")
    }
    source.onclick = { fset: dynamic ->
        api.showSourceMan()
        if (casTruthy(fset)) fset()
        js("undefined")
    }
    intellisense.push(source)

    val online = casObj()
    online.name = "在线拓展包"
    online.type = "custom"
    online.onclick = { fset: dynamic ->
        if (casLt(api.settings.securityLevel, 4)) {
            api.showOnlineLib(fset)
        } else {
            js("Common").toast("当前安全级别下不加载外部拓展包")
        }
        js("undefined")
    }
    intellisense.push(online)

    return intellisense
}

// ---------------- 安装（页面注册） ----------------

/** 注册「外观」「智能补全」两个页面 builder；API 成员由 settings-core 负责。 */
fun installCaSettingsAppearanceIntellisense(api: dynamic) {
    casSettingsRegistry().pages.appearance = { a: dynamic, s: dynamic ->
        casBuildAppearance(a, s)
    }
    casSettingsRegistry().pages.intellisense = { a: dynamic, s: dynamic ->
        casBuildIntellisense(a, s)
    }
}
