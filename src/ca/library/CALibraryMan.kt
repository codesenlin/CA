@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

/**
 * CA.Library lazy 块：showSourceMan + showLibraryMan 的界面与列表骨架。
 *
 * 管理拓展包的菜单/动作实现在 library-menus：本块只保留五个薄转发
 * （contextMenu / itemMenu / enabledMenu / disabledMenu / errMenu），
 * 打开界面时从 Library.__lazy.menus 取；缺块时退化成一条“菜单尚未加载”，
 * 不抛异常。
 */

// ---------------- showSourceMan ----------------

private fun caShowSourceMan(self: dynamic, api: dynamic) {
    js("G").ui({
        try {
            caShowSourceManUi(self, api)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun caShowSourceManUi(self: dynamic, api: dynamic) {
    if (!clTruthy(self.linear)) {
        self.contextMenu = clArray(
            clMenuItem("添加拓展包源…", { _v: dynamic, _tag: dynamic ->
                self.promptAddSource("")
                js("undefined")
            })
        )
        self.contextMenu[0].description = "填写源站根目录或 info.json 的地址"
        self.promptAddSource = { defaultValue: dynamic ->
            caSourcePromptAddSource(self, api, defaultValue)
            js("undefined")
        }
        self.refresh = {
            self.adpt.setArray(api.Library.getSources().slice())
            js("undefined")
        }
        self.vmaker = { holder: dynamic -> caSourceManVmaker(holder) }
        self.vbinder = { holder: dynamic, src: dynamic, _i: dynamic, _a: dynamic ->
            caSourceManVbinder(holder, src)
            js("undefined")
        }
        self.adpt = clSimpleGetController(
            clNewSimpleListAdapter5(clEmptyArray(), self.vmaker, self.vbinder, js("null"), true)
        )
        caBuildSourceManUi(self, api)
        self.popup = clNewPopupPage(self.linear, "ca.SourceMan")
        js("PWM").registerResetFlag(self, "linear")
    }
    self.refresh()
    self.popup.enter()
}

private fun caSourcePromptAddSource(self: dynamic, api: dynamic, defaultValue: dynamic) {
    val o = clObject()
    o.title = "添加拓展包源"
    o.description = "例如 https://ca.projectxero.top/clib/"
    o.defaultValue = clOr(defaultValue, "")
    o.callback = { text: dynamic ->
        js("Common").showProgressDialog({ dia: dynamic ->
            caSourceAddSource(self, api, text, dia)
            js("undefined")
        })
        js("undefined")
    }
    js("Common").showInputDialog(o)
}

private fun caSourceAddSource(self: dynamic, api: dynamic, text: dynamic, dia: dynamic) {
    var src: dynamic = js("null")
    var err: dynamic = js("null")
    dia.setText("正在读取源信息…")
    try {
        src = api.Library.addSource(text)
    } catch (e: dynamic) {
        err = e
    }
    js("G").ui({
        try {
            if (clTruthy(err)) {
                js("Common").toast(clAdd("添加失败：", err))
                self.promptAddSource(text)
            } else {
                js("Common").toast(clAdd("已添加源：", src.name))
                self.refresh()
            }
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun caSourceManVmaker(holder: dynamic): dynamic {
    val layout = clNewLinearLayout()
    val text1 = clNewTextView()
    val text2 = clNewTextView()
    holder.text1 = text1
    holder.text2 = text2
    layout.setLayoutParams(clNewAbsParams(-1, -2))
    layout.setOrientation(js("G.LinearLayout.VERTICAL"))
    layout.setPadding(clDp(15), clDp(15), clDp(15), clDp(15))
    text1.setLayoutParams(clNewLinearParams2(-1, -2))
    text1.setEllipsize(js("G.TextUtils.TruncateAt.MIDDLE"))
    text1.setSingleLine(true)
    layout.addView(text1)
    text2.setPadding(0, clDp(5), 0, 0)
    text2.setLayoutParams(clNewLinearParams2(-1, -2))
    js("Common").applyStyle(text2, "textview_prompt", 1)
    layout.addView(text2)
    return layout
}

private fun caSourceManVbinder(holder: dynamic, src: dynamic) {
    val title = clEmptyArray()
    val detail = clEmptyArray()
    val name = clOr(src.name, src.url)
    if (clTruthy(src.builtin)) title.push("[官方] ")
    title.push(if (clTruthy(src.note)) src.note else name)
    title.push(if (clTruthy(src.enabled)) "（已启用）" else "（已禁用）")
    holder.text1.setText(title.join(""))
    js("Common").applyStyle(
        holder.text1,
        if (clTruthy(src.enabled)) "item_default" else "item_disabled",
        3
    )
    if (clTruthy(src.note)) detail.push(clAdd("原名：", name))
    detail.push(clAdd("地址 : ", src.url))
    detail.push("", if (clTruthy(src.builtin)) "内置源，不能禁用" else "点按可修改备注或禁用")
    holder.text2.setText(detail.join("\n"))
}

private fun caBuildSourceManUi(self: dynamic, api: dynamic) {
    self.linear = clNewLinearLayout()
    self.linear.setOrientation(js("G.LinearLayout.VERTICAL"))
    self.linear.setPadding(clDp(15), clDp(15), clDp(15), 0)
    js("Common").applyStyle(self.linear, "message_bg")

    self.header = clNewLinearLayout()
    self.header.setOrientation(js("G.LinearLayout.HORIZONTAL"))
    self.header.setPadding(0, 0, 0, clDp(10))
    self.header.setOnClickListener(clNewClickListener({ _v: dynamic ->
        try {
            val tag = clObject()
            tag.callback = {
                js("G").ui({
                    try {
                        self.refresh()
                    } catch (e: dynamic) {
                        js("erp")(e)
                    }
                    js("undefined")
                })
                js("undefined")
            }
            js("Common").showOperateDialog(self.contextMenu, tag)
            true
        } catch (e: dynamic) {
            js("erp")(e)
            js("undefined")
        }
    }))

    self.title = clNewTextView()
    self.title.setText("管理拓展包源")
    self.title.setGravity(clAdd(js("G.Gravity.LEFT"), js("G.Gravity.CENTER")))
    self.title.setPadding(clDp(10), 0, clDp(10), 0)
    js("Common").applyStyle(self.title, "textview_default", 4)
    self.header.addView(self.title, clNewLinearParams3(0, -2, 1.0))

    self.menu = clNewTextView()
    self.menu.setText("▼")
    self.menu.setPadding(clDp(10), 0, clDp(10), 0)
    self.menu.setGravity(js("G.Gravity.CENTER"))
    js("Common").applyStyle(self.menu, "button_highlight", 3)
    self.header.addView(self.menu, clNewLinearParams2(-2, -1))
    self.linear.addView(self.header, clNewLinearParams2(-1, -2))

    self.list = clNewListView()
    self.list.setAdapter(self.adpt.self)
    self.list.setOnItemClickListener(clNewItemClickListener({
        parent: dynamic, _view: dynamic, pos: dynamic, _id: dynamic ->
        try {
            caSourceManItemClick(self, api, parent, pos)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    }))
    self.linear.addView(self.list, clNewLinearParams3(-1, 0, 1.0))

    self.exit = clNewTextView()
    self.exit.setText("关闭")
    self.exit.setGravity(js("G.Gravity.CENTER"))
    self.exit.setPadding(clDp(10), clDp(20), clDp(10), clDp(20))
    js("Common").applyStyle(self.exit, "button_critical", 3)
    self.exit.setOnClickListener(clNewClickListener({ _v: dynamic ->
        try {
            self.popup.exit()
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    }))
    self.linear.addView(self.exit, clNewLinearParams2(-1, -2))
}

private fun caSourceManItemClick(self: dynamic, api: dynamic, parent: dynamic, pos: dynamic) {
    val src = parent.getAdapter().getItem(pos)
    val mnu = clEmptyArray()
    val noteItem = clObject()
    noteItem.text = if (clTruthy(src.note)) "编辑备注…" else "添加备注…"
    noteItem.onclick = { _v: dynamic, _tag: dynamic ->
        val o = clObject()
        o.title = "拓展包源备注"
        o.description = src.url
        o.defaultValue = clOr(src.note, "")
        o.callback = { text: dynamic ->
            api.Library.setSourceNote(src.url, text)
            js("Common").toast(if (clTruthy(src.note)) "备注已保存" else "已清除备注")
            js("undefined")
        }
        js("Common").showInputDialog(o)
        js("undefined")
    }
    mnu.push(noteItem)
    if (!clTruthy(src.builtin)) {
        val enabledItem = clObject()
        enabledItem.text = if (clTruthy(src.enabled)) "禁用该拓展包源" else "启用该拓展包源"
        enabledItem.onclick = { _v: dynamic, _tag: dynamic ->
            try {
                api.Library.setSourceEnabled(src.url, !clTruthy(src.enabled))
            } catch (err: dynamic) {
                js("Common").toast(clString(err))
            }
            js("undefined")
        }
        mnu.push(enabledItem)

        val removeItem = clObject()
        removeItem.text = "删除该拓展包源"
        removeItem.onclick = { _v: dynamic, _tag: dynamic ->
            val o = clObject()
            o.title = "删除拓展包源？"
            o.description = src.url
            o.callback = { id: dynamic ->
                if (clLooseNe(id, 0)) {
                    js("undefined")
                } else {
                    try {
                        api.Library.removeSource(src.url)
                        js("Common").toast("已删除")
                    } catch (err: dynamic) {
                        js("Common").toast(clString(err))
                    }
                    js("undefined")
                }
            }
            js("Common").showConfirmDialog(o)
            js("undefined")
        }
        mnu.push(removeItem)
    }
    val tag = clObject()
    tag.data = src
    tag.callback = {
        js("G").ui({
            try {
                self.refresh()
            } catch (e: dynamic) {
                js("erp")(e)
            }
            js("undefined")
        })
        js("undefined")
    }
    js("Common").showOperateDialog(mnu, tag)
}

// ---------------- showLibraryMan ----------------

private fun caShowLibraryMan(self: dynamic, api: dynamic, callback: dynamic) {
    js("G").ui({
        try {
            caShowLibraryManUi(self, api, callback)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun caShowLibraryManUi(self: dynamic, api: dynamic, callback: dynamic) {
    if (!clTruthy(self.linear)) {
        self.contextMenu = caLibraryContextMenu(self, api)
        self.itemMenu = caLibraryItemMenu(self, api)
        self.enabledMenu = caLibraryEnabledMenu(self, api)
        self.disabledMenu = caLibraryDisabledMenu(self, api)
        self.errMenu = caLibraryErrMenu(self, api)
        self.vmaker = { holder: dynamic -> caLibraryManVmaker(holder) }
        self.vbinder = { holder: dynamic, e: dynamic, _i: dynamic, _a: dynamic ->
            caLibraryManVbinder(api, holder, e)
            js("undefined")
        }
        self.refresh = {
            caLibraryManRefresh(self, api)
            js("undefined")
        }
        self.postTask = { f: dynamic ->
            caLibraryManPostTask(self, api, f)
        }
        self.processing = false
        self.adpt = clSimpleGetController(
            clNewSimpleListAdapter5(clEmptyArray(), self.vmaker, self.vbinder, js("null"), true)
        )
        caBuildLibraryManUi(self, api)
        self.popup = clNewPopupPage(self.linear, "ca.LibraryManage")
        self.popup.on("exit", {
            if (clTruthy(self.callback)) self.callback()
            js("undefined")
        })
        js("PWM").registerResetFlag(self, "linear")
    }
    self.refresh()
    self.callback = callback
    self.popup.enter()
}

private fun caBuildLibraryManUi(self: dynamic, api: dynamic) {
    self.linear = clNewLinearLayout()
    self.linear.setOrientation(js("G.LinearLayout.VERTICAL"))
    self.linear.setPadding(clDp(15), clDp(15), clDp(15), 0)
    js("Common").applyStyle(self.linear, "message_bg")

    self.header = clNewLinearLayout()
    self.header.setOrientation(js("G.LinearLayout.HORIZONTAL"))
    self.header.setPadding(0, 0, 0, clDp(10))
    self.header.setOnClickListener(clNewClickListener({ _v: dynamic ->
        try {
            val tag = clObject()
            tag.callback = {
                js("G").ui({
                    try {
                        self.refresh()
                    } catch (e: dynamic) {
                        js("erp")(e)
                    }
                    js("undefined")
                })
                js("undefined")
            }
            js("Common").showOperateDialog(self.contextMenu, tag)
            true
        } catch (e: dynamic) {
            js("erp")(e)
            js("undefined")
        }
    }))

    self.title = clNewTextView()
    self.title.setText("管理拓展包")
    self.title.setGravity(clAdd(js("G.Gravity.LEFT"), js("G.Gravity.CENTER")))
    self.title.setPadding(clDp(10), 0, clDp(10), 0)
    js("Common").applyStyle(self.title, "textview_default", 4)
    self.header.addView(self.title, clNewLinearParams3(0, -2, 1.0))

    self.menu = clNewTextView()
    self.menu.setText("▼")
    self.menu.setPadding(clDp(10), 0, clDp(10), 0)
    self.menu.setGravity(js("G.Gravity.CENTER"))
    js("Common").applyStyle(self.menu, "button_highlight", 3)
    self.header.addView(self.menu, clNewLinearParams2(-2, -1))
    self.linear.addView(self.header, clNewLinearParams2(-1, -2))

    self.list = clNewListView()
    self.list.setAdapter(self.adpt.self)
    self.list.setOnItemClickListener(clNewItemClickListener({
        parent: dynamic, _view: dynamic, pos: dynamic, _id: dynamic ->
        try {
            caLibraryManItemClick(self, api, parent, pos)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    }))
    self.linear.addView(self.list, clNewLinearParams3(-1, 0, 1.0))

    self.exit = clNewTextView()
    self.exit.setText("关闭")
    self.exit.setGravity(js("G.Gravity.CENTER"))
    self.exit.setPadding(clDp(10), clDp(20), clDp(10), clDp(20))
    js("Common").applyStyle(self.exit, "button_critical", 3)
    self.exit.setOnClickListener(clNewClickListener({ _v: dynamic ->
        try {
            self.popup.exit()
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    }))
    self.linear.addView(self.exit, clNewLinearParams2(-1, -2))
}

private fun caLibraryManVmaker(holder: dynamic): dynamic {
    val layout = clNewLinearLayout()
    val text1 = clNewTextView()
    val text2 = clNewTextView()
    holder.text1 = text1
    holder.text2 = text2
    layout.setLayoutParams(clNewAbsParams(-1, -2))
    layout.setOrientation(js("G.LinearLayout.VERTICAL"))
    layout.setPadding(clDp(15), clDp(15), clDp(15), clDp(15))
    text1.setLayoutParams(clNewLinearParams2(-1, -2))
    text1.setEllipsize(js("G.TextUtils.TruncateAt.MIDDLE"))
    text1.setSingleLine(true)
    layout.addView(text1)
    text2.setPadding(0, clDp(5), 0, 0)
    text2.setLayoutParams(clNewLinearParams2(-1, -2))
    js("Common").applyStyle(text2, "textview_prompt", 1)
    layout.addView(text2)
    return layout
}

private fun caLibraryManVbinder(api: dynamic, holder: dynamic, e: dynamic) {
    val title = clEmptyArray()
    val detail = clEmptyArray()
    if (clTruthy(e.installer)) {
        title.push("[安装器] ")
    } else if (clLooseEq(e.mode, 0)) {
        title.push("[内置] ")
    } else if (clLooseEq(e.mode, 2)) {
        title.push("[锁定] ")
    } else if (clLooseEq(e.mode, 3)) {
        title.push(if (clTruthy(e.community)) "[社区] " else "[官方] ")
    }
    title.push(e.name)
    if (!clTruthy(e.disabled) && !clTruthy(e.hasError) && !clTruthy(e.installer)) {
        if (clTruthy(e.core)) {
            title.push(" (已优先启用)")
        } else {
            title.push(" (已启用)")
        }
    }
    holder.text1.setText(title.join(""))
    js("Common").applyStyle(
        holder.text1,
        if (clTruthy(e.disabled)) {
            "item_disabled"
        } else if (clTruthy(e.hasError) || clTruthy(e.deprecated)) {
            "item_critical"
        } else {
            "item_default"
        },
        3
    )
    if (clTruthy(e.disabled)) {
        detail.push("已禁用")
    } else if (clTruthy(e.hasError)) {
        detail.push("加载出错 :", e.error)
    } else {
        if (clLooseEq(e.updateState, "ready") || clLooseEq(e.updateState, "waitForUser") ||
            clLooseEq(e.updateState, "error")
        ) {
            detail.push(clAdd("检测到更新 : ", api.Library.versionToString(e.updateInfo.version)))
        } else if (clLooseEq(e.updateState, "finished")) {
            detail.push(
                clAdd(
                    clAdd("已经更新至最新版本 ", api.Library.versionToString(e.updateInfo.version)),
                    "，重启命令助手生效"
                )
            )
        }
        if (clTruthy(e.deprecated)) {
            detail.push("目前该拓展包不适合在您的设备上使用")
        }
        if (clLength(detail) > 0) detail.push("")
        detail.push(
            clAdd("版本 : ", api.Library.versionToString(e.version)),
            clAdd("作者 : ", e.author)
        )
        if (clTruthy(e.sourceName)) {
            detail.push(
                clAdd(
                    clAdd("来源 : ", e.sourceName),
                    if (clTruthy(e.sourceNote)) clAdd(clAdd("（", e.sourceNote), "）") else ""
                )
            )
        }
        if (clTruthy(e.description) && clLength(e.description) > 0) {
            detail.push(clAdd("\n", e.description))
        }
    }
    holder.text2.setText(detail.join("\n"))
}

private fun caLibraryManRefresh(self: dynamic, api: dynamic) {
    if (clTruthy(api.Library.loadingStatus)) {
        js("Common").toast("命令库加载中，请加载完成后手动刷新")
        return
    }
    val arr = api.IntelliSense.library.info.concat(
        api.settings.disabledLibrarys.map({ e: dynamic, i: dynamic, _a: dynamic ->
            val isInternal = clIn(e, api.Library.inner)
            val name = if (isInternal) {
                api.Library.inner[e].name
            } else {
                js("ExternalStorage").uriToName(js("ExternalStorage").toUri(e))
            }
            val o = clObject()
            o.src = e
            o.index = i
            o.mode = if (isInternal) 0 else -1
            o.name = name
            o.disabled = true
            o
        })
    )
    self.adpt.setArray(arr)
}

private fun caLibraryManPostTask(self: dynamic, api: dynamic, f: dynamic): dynamic {
    if (clTruthy(self.processing)) {
        js("Common").toast("处理中，请稍候……")
        return true
    }
    val progress = js("Common").showProgressDialog()
    progress.setText("正在处理……")
    self.processing = true
    f { success: dynamic, callback: dynamic ->
        caLibraryPostTaskDone(self, api, progress, success, callback)
        js("undefined")
    }
    return js("undefined")
}

private fun caLibraryPostTaskDone(
    self: dynamic, api: dynamic, progress: dynamic, success: dynamic, callback: dynamic
) {
    if (!clTruthy(success)) {
        progress.close()
        js("G").ui({
            try {
                self.adpt.notifyChange(true)
            } catch (e: dynamic) {
                js("erp")(e)
            }
            js("undefined")
        })
        self.processing = false
        return
    }
    progress.setText("正在刷新命令库……")
    val done = {
        progress.close()
        js("G").ui({
            try {
                self.refresh()
                self.processing = false
                callback()
            } catch (e: dynamic) {
                js("erp")(e)
            }
            js("undefined")
        })
        js("undefined")
    }
    if (!clTruthy(api.Library.initLibrary(done))) {
        progress.close()
        js("Common").toast("无法加载拓展包，请稍后重试")
        self.processing = false
        return
    }
}

private fun caLibraryManItemClick(self: dynamic, api: dynamic, parent: dynamic, pos: dynamic) {
    val data = parent.getAdapter().getItem(pos)
    var mnu = if (clTruthy(data.disabled)) {
        self.disabledMenu
    } else if (clTruthy(data.hasError)) {
        self.errMenu
    } else {
        self.enabledMenu
    }
    if (clTruthy(data.menu)) {
        mnu = data.menu.concat(mnu)
    }
    val tag = clObject()
    tag.pos = clParseInt(pos)
    tag.data = data
    tag.callback = {
        js("G").ui({
            try {
                self.refresh()
                // 启用/禁用/删除/设为核心都改了 CA.settings，必须立刻落盘
                api.trySave()
            } catch (e: dynamic) {
                js("erp")(e)
            }
            js("undefined")
        })
        js("undefined")
    }
    js("Common").showOperateDialog(mnu, tag)
}

// ---------------- showLibraryMan 依赖的菜单入口（实现由 library-menus 注入） ----------------

private fun caLibLazyMenus(api: dynamic): dynamic {
    val lib = api.Library
    if (!clTruthy(lib)) return js("null")
    val lazy = lib.__lazy
    if (!clTruthy(lazy)) return js("null")
    return lazy.menus
}

/** 缺 library-menus 时给一个可见但不抛异常的菜单项。 */
private fun caLazyMenusMissing(name: dynamic): dynamic {
    return clArray(clMenuItem(name, { _v: dynamic, _tag: dynamic ->
        try {
            js("Common").toast("模块尚未加载：library-menus")
        } catch (e: dynamic) {
            // 提示失败也不能影响菜单
        }
        js("undefined")
    }))
}

private fun caLibraryContextMenu(self: dynamic, api: dynamic): dynamic {
    val menus = caLibLazyMenus(api)
    if (clTruthy(menus)) return menus.contextMenu(self, api)
    return caLazyMenusMissing("拓展包管理菜单尚未加载")
}

private fun caLibraryItemMenu(self: dynamic, api: dynamic): dynamic {
    val menus = caLibLazyMenus(api)
    if (clTruthy(menus)) return menus.itemMenu(self, api)
    return caLazyMenusMissing("拓展包菜单尚未加载")
}

private fun caLibraryEnabledMenu(self: dynamic, api: dynamic): dynamic {
    val menus = caLibLazyMenus(api)
    if (clTruthy(menus)) return menus.enabledMenu(self, api)
    return caLazyMenusMissing("拓展包菜单尚未加载")
}

private fun caLibraryDisabledMenu(self: dynamic, api: dynamic): dynamic {
    val menus = caLibLazyMenus(api)
    if (clTruthy(menus)) return menus.disabledMenu(self, api)
    return caLazyMenusMissing("拓展包菜单尚未加载")
}

private fun caLibraryErrMenu(self: dynamic, api: dynamic): dynamic {
    val menus = caLibLazyMenus(api)
    if (clTruthy(menus)) return menus.errMenu(self, api)
    return caLazyMenusMissing("拓展包菜单尚未加载")
}

// ---------------- 安装（man 块） ----------------

fun installCaLibraryMan(api: dynamic) {
    api.showSourceMan = clSelf0Js { self: dynamic ->
        caShowSourceMan(self, api)
    }
    api.showLibraryMan = clSelf1Js { self: dynamic, callback: dynamic ->
        caShowLibraryMan(self, api, callback)
    }
}
