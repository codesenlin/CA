@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

/**
 * CA.Library lazy 块：在线拓展包 / 模式选择 / 背景管理 / 图标选择 / 自定义图标 /
 * 二维码绘制 / 捐赠对话框。
 *
 * 捐赠实现通过 installCaLibraryViews 注入 Library.__lazy.donate：
 * showDonateDialog 在启动期被 LockClasses 锁住，core 保留委托，本块只填实现，
 * 不替换公开方法。drawQRCode 在 idlist 块之前安装，idlist 仍会按旧顺序覆盖。
 */

// ---------------- showOnlineLib ----------------

private fun caShowOnlineLib(self: dynamic, api: dynamic, callback: dynamic) {
    js("G").ui({
        try {
            caShowOnlineLibUi(self, api, callback)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun caShowOnlineLibUi(self: dynamic, api: dynamic, callback: dynamic) {
    if (!clTruthy(self.linear)) {
        self.contextMenu = caOnlineContextMenu(self, api)
        self.itemMenu = caOnlineItemMenu(self)
        self.vmaker = { holder: dynamic -> caOnlineVmaker(holder) }
        self.vbinder = { holder: dynamic, e: dynamic, _i: dynamic, _a: dynamic ->
            caOnlineVbinder(api, holder, e)
            js("undefined")
        }
        self.reload = {
            caOnlineReload(self, api)
            js("undefined")
        }
        self.downloadLib = { data: dynamic ->
            caOnlineDownload(self, api, data)
            js("undefined")
        }
        val libs = clEmptyArray()
        self.libs = libs
        self.adpt = clSimpleGetController(
            clNewSimpleListAdapter5(libs, self.vmaker, self.vbinder, js("undefined"), js("undefined"))
        )
        caBuildOnlineLibUi(self, api)
        self.popup = clNewPopupPage(self.linear, "ca.OnlineLibSource")
        self.popup.on("exit", {
            if (clTruthy(self.callback)) self.callback()
            js("undefined")
        })
        js("PWM").registerResetFlag(self, "linear")
    }
    self.callback = callback
    self.popup.enter()
    self.reload()
}

private fun caBuildOnlineLibUi(self: dynamic, api: dynamic) {
    self.linear = clNewLinearLayout()
    self.linear.setOrientation(js("G.LinearLayout.VERTICAL"))
    self.linear.setPadding(clDp(15), clDp(15), clDp(15), 0)
    js("Common").applyStyle(self.linear, "message_bg")

    self.header = clNewLinearLayout()
    self.header.setOrientation(js("G.LinearLayout.HORIZONTAL"))
    self.header.setPadding(0, 0, 0, clDp(10))
    self.header.setOnClickListener(clNewClickListener({ _v: dynamic ->
        try {
            js("Common").showOperateDialog(self.contextMenu)
            true
        } catch (e: dynamic) {
            js("erp")(e)
            js("undefined")
        }
    }))

    self.title = clNewTextView()
    self.title.setText("在线拓展包")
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
            val data = parent.getAdapter().getItem(pos)
            if (!clTruthy(data.installed)) {
                val tag = clObject()
                tag.pos = clParseInt(pos)
                tag.data = data
                js("Common").showOperateDialog(self.itemMenu, tag)
            }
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

private fun caOnlineContextMenu(self: dynamic, api: dynamic): dynamic {
    val refreshItem = clObject()
    refreshItem.text = "刷新"
    refreshItem.onclick = { _v: dynamic, _tag: dynamic ->
        self.reload()
        js("undefined")
    }

    val sourceItem = clObject()
    sourceItem.text = "查看源信息"
    sourceItem.hidden = {
        if (clTruthy(self.libs)) clLength(self.libs) == 0 else true
    }
    sourceItem.onclick = { _v: dynamic, _tag: dynamic ->
        caOnlineShowSourceInfo(api)
        js("undefined")
    }
    return clArray(refreshItem, sourceItem)
}

private fun caOnlineShowSourceInfo(api: dynamic) {
    val s = clEmptyArray()
    val seen = clObject()
    api.Library.enabledSources().forEach({ src: dynamic ->
        val info = api.Library.requestSourceInfoCached(src.url)
        if (!clTruthy(info) || clTruthy(seen[src.url])) {
            js("undefined")
        } else {
            seen[src.url] = true
            s.push(clAdd(if (clTruthy(src.builtin)) "[官方] " else "", clOr(src.name, src.url)))
            if (clTruthy(src.note)) s.push(clAdd("  备注 : ", src.note))
            s.push(clAdd("  地址 : ", src.url))
            s.push(
                clAdd(
                    clAdd(clAdd(clAdd("  库大小 : ", info.libCount), "，由 "),
                        clOr(info.maintainer, "未知")),
                    " 维护"
                )
            )
            if (clTruthy(info.lastUpdate)) {
                s.push(clAdd("  上次更新 : ", js("Updater").toChineseDate(info.lastUpdate)))
            }
            if (clTruthy(info.details)) s.push(clAdd("  ", info.details))
            s.push("")
            js("undefined")
        }
    })
    js("Common").showTextDialog(s.join("\n"))
}

private fun caOnlineItemMenu(self: dynamic): dynamic {
    val downloadItem = clObject()
    downloadItem.text = "下载"
    downloadItem.onclick = { _v: dynamic, tag: dynamic ->
        if (clTruthy(tag.data.requirement)) {
            val o = clObject()
            o.title = clAdd(clAdd("确定下载拓展包“", tag.data.name), "”？")
            o.description = clAdd("使用要求: ", tag.data.requirement)
            o.callback = { id: dynamic ->
                if (clLooseEq(id, 0)) self.downloadLib(tag.data)
                js("undefined")
            }
            js("Common").showConfirmDialog(o)
        } else {
            self.downloadLib(tag.data)
        }
        js("undefined")
    }
    return clArray(downloadItem)
}

private fun caOnlineVmaker(holder: dynamic): dynamic {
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

private fun caOnlineVbinder(api: dynamic, holder: dynamic, e: dynamic) {
    val detail = clEmptyArray()
    holder.text1.setText(clAdd(if (clTruthy(e.installed)) "[已安装] " else "", e.name))
    js("Common").applyStyle(
        holder.text1,
        if (clTruthy(e.disabled)) "item_disabled" else "item_default",
        3
    )
    if (clTruthy(e.disabled)) detail.push("目前您使用的版本不支持此命令库\n")
    detail.push(
        clAdd("版本 : ", api.Library.versionToString(e.version)),
        clAdd("作者 : ", e.author)
    )
    if (clTruthy(e.description)) detail.push(clAdd("\n", e.description))
    holder.text2.setText(detail.join("\n"))
}

private fun caOnlineReload(self: dynamic, api: dynamic) {
    if (clTruthy(self.loading)) {
        js("Common").toast("正在加载中……")
        return
    }
    if (clLooseNe(js("MapScript").host, "Android")) {
        js("Common").toast("您目前的版本不允许访问在线命令库，请使用命令助手App版")
        return
    }
    self.loading = true
    self.libs.length = 0
    self.adpt.notifyChange()
    val progress = js("Common").showProgressDialog()
    progress.setText("正在加载……")
    progress.async({ _o: dynamic ->
        caOnlineReloadAsync(self, api)
        js("undefined")
    })
}

private fun caOnlineReloadAsync(self: dynamic, api: dynamic) {
    val srcs = api.Library.enabledSources()
    val best = clObject()
    val order = clEmptyArray()
    var err: dynamic = js("null")
    try {
        srcs.forEach({ src: dynamic ->
            val info = api.Library.requestSourceInfoCached(src.url)
            var pageNo: dynamic = 0
            if (clTruthy(info)) {
                var page = api.Library.requestSourceIndex(info, pageNo)
                while (clTruthy(page)) {
                    pageNo = clAdd(pageNo, 1)
                    page.forEach({ e: dynamic ->
                        val key = e.uuid
                        e.sourceName = clOr(src.name, src.url)
                        e.sourceInfo = info
                        e.sourceNote = src.note
                        if (!clTruthy(best[key])) {
                            best[key] = e
                            order.push(key)
                        } else {
                            val old = best[key]
                            if (clGe(api.Library.compareLibraryVersion(e.version, old.version), 0)) {
                                best[key] = e
                            }
                        }
                        js("undefined")
                    })
                    page = api.Library.requestSourceIndex(info, pageNo)
                }
            }
            js("undefined")
        })
    } catch (e: dynamic) {
        err = e
    }
    self.loading = false
    if (clTruthy(err)) js("erp")(err)
    if (clLength(order) == 0) {
        js("Common").toast("拓展包源加载失败")
        return
    }
    js("G").ui({
        try {
            order.forEach({ key: dynamic ->
                val e = best[key]
                // 保持原表达式的短路顺序：前面的条件成立时不再计算 Date.parse。
                var disabled: dynamic = e.desperated
                if (!clTruthy(disabled) && clTruthy(e.minSupport)) {
                    disabled = clGt(clDateParse(e.minSupport), clDateParse(api.publishDate))
                }
                if (!clTruthy(disabled) && clTruthy(e.maxSupport)) {
                    disabled = clLt(clDateParse(e.maxSupport), clDateParse(api.publishDate))
                }
                e.disabled = disabled
                e.installed = api.Library.findByUUID(e.uuid)
                self.libs.push(e)
                js("undefined")
            })
            self.adpt.notifyChange()
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun caOnlineDownload(self: dynamic, api: dynamic, data: dynamic) {
    js("Common").showProgressDialog({ dia: dynamic ->
        caOnlineDownloadTask(self, api, data, dia)
        js("undefined")
    })
}

private fun caOnlineDownloadTask(self: dynamic, api: dynamic, data: dynamic, dia: dynamic) {
    dia.setText(clAdd("正在下载拓展包: ", data.name))
    var uriStr: dynamic
    try {
        uriStr = clString(api.Library.downloadLib(data, data.sourceInfo))
        api.Library.clearCache(uriStr)
        // 走版本判断：已装的版本更高就忽略这次下载
        if (clLooseEq(api.Library.addLibrary(uriStr), "ignored")) {
            js("Common").toast("已安装更高版本的拓展包，忽略本次下载")
            return
        }
    } catch (e: dynamic) {
        js("Common").toast(clAdd(clAdd("下载拓展包“", data.name), clAdd("”失败\n", e)))
        return
    }
    val progress = js("Common").showProgressDialog()
    progress.setText("正在刷新命令库...")
    api.Library.initLibrary({
        progress.close()
        js("Common").toast(clAdd(clAdd("拓展包“", data.name), "”已下载并启用"))
        data.installed = true
        js("G").ui({
            try {
                self.adpt.notifyChange()
            } catch (e: dynamic) {
                js("erp")(e)
            }
            js("undefined")
        })
        js("undefined")
    })
}

// ---------------- showModeChooser / showManageBgImage ----------------

private fun caShowModeChooser(api: dynamic, callback: dynamic) {
    js("Common").showOperateDialog(clArray(
        clMenuItem("自动选择", {
            api.settings.iiMode = 3
            callback()
            js("undefined")
        }),
        clMenuItem("初学者模式", {
            api.settings.iiMode = 1
            callback()
            js("undefined")
        }),
        clMenuItem("专家模式", {
            api.settings.iiMode = 2
            callback()
            js("undefined")
        }),
        clMenuItem("关闭", {
            api.settings.iiMode = 0
            callback()
            js("undefined")
        })
    ))
}

private fun caShowManageBgImage(api: dynamic, callback: dynamic) {
    js("Common").showOperateDialog(clArray(
        clMenuItem("不使用", {
            if (clTruthy(api.settings.bgImage)) {
                val file = clNewFile1(api.settings.bgImage)
                js("ExternalStorage").tryReleaseImportFile(file)
            }
            api.settings.bgImage = js("null")
            callback()
            js("Common").toast("背景图片已设置为 无")
            js("undefined")
        }),
        clMenuItem("从文件中选择", { _v: dynamic, _tag: dynamic ->
            caManageBgChoose(api, callback)
            js("undefined")
        }),
        clMenuGap(clDp(10)),
        clMenuItem("调整背景透明度", {
            caManageBgAlpha(api, callback)
            js("undefined")
        })
    ))
}

private fun caManageBgChoose(api: dynamic, callback: dynamic) {
    val o = clObject()
    o.mimeType = "image/*"
    o.hint = "ca_background_image"
    o.file = { f: dynamic ->
        api.settings.bgImage = clString(f.getAbsolutePath())
        callback()
        js("Common").toast("背景图片已设置")
        js("undefined")
    }
    js("ExternalStorage").showImportActions(o)
}

private fun caManageBgAlpha(api: dynamic, callback: dynamic) {
    if (!clTruthy(api.settings.bgImage)) {
        js("Common").toast("您还没有设置背景图片")
        return
    }
    val o = clObject()
    o.max = 100
    o.progress = if (clIsNaN(api.settings.bgAlpha)) 75 else clMul(api.settings.bgAlpha, 100)
    o.prompt = { progress: dynamic ->
        clAdd(
            clAdd("透明度：", progress),
            "%\n\n本设置调整的实际上是在背景图上覆盖的背景色的不透明度，因此如果主题是半透明的话即使本设置调到100%也可以看见背景图片"
        )
    }
    o.callback = { progress: dynamic ->
        api.settings.bgAlpha = clDiv(progress, 100)
        callback()
        js("undefined")
    }
    js("Common").showSlider(o)
}

// ---------------- showIconChooser / customIcon / Icon ----------------

private fun caShowIconChooser(self: dynamic, api: dynamic, callback: dynamic, onDismiss: dynamic) {
    js("G").ui({
        try {
            caShowIconChooserUi(self, api, callback, onDismiss)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun caShowIconChooserUi(
    self: dynamic, api: dynamic, callback: dynamic, onDismiss: dynamic
) {
    if (!clTruthy(self.addCustom)) {
        self.addCustom = { caIconChooserAddCustom() }
        self.selectIcon = { cb: dynamic ->
            caIconChooserSelect(self, api, cb)
            js("undefined")
        }
        self.recent = clEmptyArray()
    }
    if (api.settings.icon.startsWith("/") &&
        clLt(self.recent.indexOf(api.settings.icon), 0)
    ) {
        self.recent.push(api.settings.icon)
    }
    val ci = clObjectKeys(api.Icon).concat(self.recent, "")
    val frame = clNewFrameLayout()
    js("Common").applyStyle(frame, "message_bg")
    val list = clNewGridView()
    list.setLayoutParams(clNewFrameParams2(-1, -1))
    list.setHorizontalSpacing(clDp(20))
    list.setVerticalSpacing(clDp(20))
    list.setPadding(clDp(20), clDp(20), clDp(20), clDp(20))
    list.setGravity(js("G.Gravity.CENTER"))
    list.setNumColumns(-1)
    list.setStretchMode(2)
    list.setAdapter(clNewRhinoListAdapter(ci, { e: dynamic ->
        caIconChooserView(self, api, e)
    }))
    var popup: dynamic = js("null")
    list.setOnItemClickListener(clNewItemClickListener({
        parent: dynamic, _view: dynamic, pos: dynamic, _id: dynamic ->
        try {
            caIconChooserItemClick(self, api, parent, pos, callback, popup)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    }))
    frame.addView(list)
    popup = js("PopupPage").showDialog("ca.IconChooser", frame, -1, -1)
    if (clTruthy(onDismiss)) popup.on("exit", onDismiss)
}

private fun caIconChooserAddCustom(): dynamic {
    val view = clNewTextView()
    view.setText("自定义图标")
    view.setPadding(clDp(5), clDp(5), clDp(5), clDp(5))
    js("Common").applyStyle(view, "button_reactive", 2)
    return view
}

private fun caIconChooserView(self: dynamic, api: dynamic, e: dynamic): dynamic {
    val view = if (clLooseEq(e, "")) {
        self.addCustom()
    } else if (clIn(e, api.Icon)) {
        api.Icon[e](1, true)
    } else {
        api.customIcon(e, 1, true)
    }
    view.setLayoutParams(clNewAbsParams(-2, -2))
    return view
}

private fun caIconChooserSelect(self: dynamic, api: dynamic, cb: dynamic) {
    val o = clObject()
    o.mimeType = "image/*"
    o.hint = "ca_icon_image"
    o.file = { f: dynamic ->
        val path = clString(f.getAbsolutePath())
        api.settings.icon = path
        if (clLt(self.recent.indexOf(path), 0)) self.recent.push(path)
        if (clTruthy(cb)) cb()
        js("undefined")
    }
    js("ExternalStorage").showImportActions(o)
}

private fun caIconChooserItemClick(
    self: dynamic, api: dynamic, parent: dynamic, pos: dynamic, callback: dynamic, popup: dynamic
) {
    val z = clString(parent.getItemAtPosition(pos))
    if (clTruthy(z)) {
        api.settings.icon = z
        if (clTruthy(callback)) callback()
    } else {
        self.selectIcon(callback)
    }
    popup.exit()
}

private fun caCustomIcon(api: dynamic, path: dynamic, size: dynamic, preview: dynamic): dynamic {
    val w = clMul(clDp(32), size)
    val frm = clNewFrameLayout()
    val view = clNewImageView()
    var drawable: dynamic = js("null")
    if (js("ScriptInterface").isImageDecoderSupported()) {
        try {
            drawable = js("G.ImageDecoder").decodeDrawable(
                js("G.ImageDecoder").createSource(clNewFile1(path)),
                clNewHeaderDecodedListener({ decoder: dynamic, _info: dynamic, _source: dynamic ->
                    decoder.setTargetSize(w, w)
                    js("undefined")
                })
            )
            if (clInstanceOf(drawable, js("G.AnimatedImageDrawable"))) {
                drawable.setRepeatCount(-1)
                drawable.start()
            }
        } catch (e: dynamic) {
            js("Log").e(e)
        }
    } else {
        drawable = js("G.Drawable").createFromPath(path)
    }
    if (clTruthy(drawable)) {
        view.setImageDrawable(drawable)
    } else if (clTruthy(preview)) {
        view.setImageResource(js("G.R.drawable.ic_delete"))
    } else {
        return api.Icon.default(size, false)
    }
    view.setScaleType(js("G.ImageView.ScaleType.FIT_XY"))
    view.setLayoutParams(clNewFrameParams2(w, w))
    frm.addView(view)
    return frm
}

// ---------------- drawQRCode / showDonateDialog ----------------

private fun caDrawQRCode(bmp: dynamic, code: dynamic, decorator: dynamic) {
    val bytes = js("android.util.Base64").decode(code.bytes, 2)
    val cv = clNewCanvas(bmp)
    val pt = clNewPaint()
    pt.setAntiAlias(false)
    js("IntColor").Paint.setColor(pt, js("G.Color.BLACK"))
    pt.setStyle(js("G.Paint.Style.FILL"))
    js("IntColor").Canvas.drawColor(cv, clNewInteger(js("G.Color.WHITE")))
    cv.scale(clDiv(bmp.width, code.width), clDiv(bmp.height, code.height))
    var y = 0
    while (clLt(y, code.height)) {
        var x = 0
        while (clLt(x, code.width)) {
            val p = clAdd(clMul(y, code.width), x)
            if (clQrPixel(bytes, p)) {
                cv.drawRect(x, y, x + 1, y + 1, pt)
            }
            x++
        }
        y++
    }
    if (clTruthy(decorator.drawable)) {
        val wr = code.whiteRect
        val dr = decorator.drawable
        dr.setBounds(wr.x, wr.y, clAdd(wr.width, wr.x), clAdd(wr.height, wr.y))
        dr.draw(cv)
    }
}

private fun caShowDonateDialog(self: dynamic, api: dynamic, donateMethods: dynamic) {
    js("G").ui({
        try {
            caShowDonateDialogUi(self, api, donateMethods)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun caShowDonateDialogUi(self: dynamic, api: dynamic, donateMethods: dynamic) {
    if (!clTruthy(self.getDonateImage)) {
        self.getTextHeight = { text: dynamic, maxWidth: dynamic, pt: dynamic,
                               spacingMult: dynamic, spacingAdd: dynamic ->
            caDonateGetTextHeight(text, maxWidth, pt, spacingMult, spacingAdd)
        }
        self.drawText = { canvas: dynamic, text: dynamic, x: dynamic, y: dynamic,
                          maxWidth: dynamic, pt: dynamic, spacingMult: dynamic,
                          spacingAdd: dynamic ->
            caDonateDrawText(canvas, text, x, y, maxWidth, pt, spacingMult, spacingAdd)
            js("undefined")
        }
        self.getDonateImage = { width: dynamic, o: dynamic ->
            caDonateGetImage(self, api, width, o)
        }
    }
    val state = clObject()
    state.imgSaved = false
    state.bmp = self.getDonateImage(clDp(240), donateMethods[0])

    val scr = clNewScrollView()
    js("Common").applyStyle(scr, "message_bg")
    val layout = clNewLinearLayout()
    layout.setOrientation(js("G.LinearLayout.VERTICAL"))
    layout.setPadding(clDp(10), clDp(10), clDp(10), 0)
    layout.setLayoutParams(clNewFrameParams2(-1, -2))

    val text = clNewTextView()
    text.setLayoutParams(clNewLinearParams2(-1, -2))
    text.setText("捐助通道")
    text.setGravity(js("G.Gravity.CENTER"))
    text.setPadding(clDp(10), clDp(10), clDp(10), clDp(10))
    js("Common").applyStyle(text, "textview_default", 4)
    layout.addView(text)

    val img = clNewImageView()
    img.setImageBitmap(state.bmp)
    img.setAdjustViewBounds(true)
    img.setScaleType(js("G.ImageView.ScaleType.CENTER_INSIDE"))
    img.setLayoutParams(clNewLinearParams2(-2, -2))
    img.setOnClickListener(clNewClickListener({ _v: dynamic ->
        caDonateSaveImage(state)
        js("undefined")
    }))
    img.setOnLongClickListener(clNewLongClickListener({ _v: dynamic ->
        caDonateLongClick(self, donateMethods, img, state)
    }))
    layout.addView(img)

    val save = clNewTextView()
    save.setLayoutParams(clNewLinearParams2(-1, -2))
    save.setText("点击二维码保存图片\n长按切换捐款方式")
    save.setGravity(js("G.Gravity.CENTER"))
    save.setPadding(clDp(10), clDp(10), clDp(10), 0)
    js("Common").applyStyle(save, "textview_prompt", 2)
    layout.addView(save)

    val exit = clNewTextView()
    exit.setLayoutParams(clNewLinearParams2(-1, -2))
    exit.setText("关闭")
    exit.setGravity(js("G.Gravity.CENTER"))
    exit.setPadding(clDp(10), clDp(20), clDp(10), clDp(20))
    js("Common").applyStyle(exit, "button_critical", 3)
    var popup: dynamic = js("null")
    exit.setOnClickListener(clNewClickListener({ _v: dynamic ->
        try {
            popup.exit()
            if (clTruthy(state.imgSaved)) js("Common").toast("感谢您的支持！")
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    }))
    layout.addView(exit)
    scr.addView(layout)
    popup = js("PopupPage").showDialog("ca.DonateDialog", scr, -2, -2)
    popup.on("exit", {
        img.postDelayed({
            try {
                img.setImageDrawable(js("null"))
                state.bmp.recycle()
            } catch (e: dynamic) {
                js("erp")(e)
            }
            js("undefined")
        }, 1000)
        js("undefined")
    })
}

private fun caDonateGetTextHeight(
    text: dynamic, maxWidth: dynamic, pt: dynamic,
    spacingMult: dynamic, spacingAdd: dynamic
): dynamic {
    val fontHeight = clSub(pt.descent(), pt.ascent())
    val spacing = clAdd(clMul(spacingMult, fontHeight), spacingAdd)
    var fromIndex: dynamic = 0
    var lines = 0
    while (clLt(fromIndex, clLength(text))) {
        var charCount = pt.breakText(text, fromIndex, clLength(text), true, maxWidth, js("null"))
        val lfPos = text.indexOf("\n", fromIndex)
        if (clGe(lfPos, 0) && clGe(charCount, lfPos)) charCount = clAdd(lfPos, 1)
        lines++
        fromIndex = clAdd(fromIndex, charCount)
    }
    return clAdd(clMul(fontHeight, lines), clMul(spacing, lines - 1))
}

private fun caDonateDrawText(
    canvas: dynamic, text: dynamic, x: dynamic, y: dynamic, maxWidth: dynamic,
    pt: dynamic, spacingMult: dynamic, spacingAdd: dynamic
) {
    val fontHeight = clSub(pt.descent(), pt.ascent())
    val spacing = clAdd(clMul(spacingMult, fontHeight), spacingAdd)
    var fromIndex: dynamic = 0
    var dy: dynamic = y
    while (clLt(fromIndex, clLength(text))) {
        var charCount = pt.breakText(text, fromIndex, clLength(text), true, maxWidth, js("null"))
        val lfPos = text.indexOf("\n", fromIndex)
        if (clGe(lfPos, 0) && clGe(charCount, lfPos)) charCount = clAdd(lfPos, 1)
        canvas.drawText(text, fromIndex, clAdd(fromIndex, charCount), x, dy, pt)
        dy = clAdd(dy, clAdd(fontHeight, spacing))
        fromIndex = clAdd(fromIndex, charCount)
    }
}

private fun caDonateGetImage(self: dynamic, api: dynamic, width: dynamic, o: dynamic): dynamic {
    var bmp: dynamic = js("null")
    var cv: dynamic = js("null")
    val pt1 = clNewPaint()
    var pt2: dynamic = js("null")
    var pt3: dynamic = js("null")
    var totalHeight: dynamic = 0
    var fontHeight1: dynamic = js("null")
    var fontHeight2: dynamic = js("null")
    var fontHeight3: dynamic = js("null")
    var textHeight1: dynamic = js("null")
    var footerHeight: dynamic = clMul(0.1, width)
    val text1 = o.title
    val text2 = o.description
    val text3 = o.comments
    val qr = js("G.Bitmap").createBitmap(
        clMul(width, 0.8), clMul(width, 0.8), js("G.Bitmap.Config.ARGB_8888")
    )
    val drawable: dynamic = if (clLooseEq(js("MapScript").host, "Android")) {
        clCtx().getResources().getDrawable(
            js("com.xero.ca.R.drawable.icon"), clCtx().getTheme()
        )
    } else {
        clNewColorDrawable(js("G.Color.BLACK"))
    }
    val decorator = clObject()
    decorator.drawable = drawable
    api.drawQRCode(qr, o.qrCode, decorator)
    pt1.setAntiAlias(true)
    pt1.setTextAlign(js("G.Paint.Align.CENTER"))
    js("IntColor").Paint.setColor(pt1, js("G.Color.BLACK"))
    pt1.setTextSize(clMul(0.1, width))
    fontHeight1 = clSub(pt1.descent(), pt1.ascent())
    textHeight1 = self.getTextHeight(text1, clMul(width, 0.6), pt1, 0, 0)
    totalHeight = clAdd(totalHeight, clAdd(textHeight1, fontHeight1))
    pt2 = clNewPaintWith(pt1)
    js("IntColor").Paint.setColor(pt2, js("G.Color.GRAY"))
    pt2.setTextSize(clMul(0.07, width))
    fontHeight2 = clSub(pt2.descent(), pt2.ascent())
    pt3 = clNewPaintWith(pt2)
    pt3.setTextSize(clMul(0.05, width))
    fontHeight3 = clSub(pt3.descent(), pt3.ascent())
    if (clTruthy(text2)) {
        totalHeight = clAdd(
            totalHeight,
            clAdd(self.getTextHeight(text2, clMul(width, 0.8), pt2, 0, 0),
                clMul(fontHeight2, 0.5))
        )
    }
    if (clTruthy(text3)) {
        footerHeight = clAdd(
            self.getTextHeight(text3, clMul(width, 0.8), pt3, 0, 0), fontHeight3
        )
    }
    bmp = js("G.Bitmap").createBitmap(
        width,
        clAdd(clAdd(totalHeight, clMul(width, 0.8)), footerHeight),
        js("G.Bitmap.Config.ARGB_8888")
    )
    cv = clNewCanvas(bmp)
    js("IntColor").Canvas.drawColor(cv, clNewInteger(js("G.Color.WHITE")))
    self.drawText(
        cv, text1, clMul(0.5, width),
        clSub(clMul(fontHeight1, 0.5), pt1.ascent()),
        clMul(width, 0.6), pt1, 0, 0
    )
    if (clTruthy(text2)) {
        self.drawText(
            cv, text2, clMul(0.5, width),
            clSub(
                clAdd(clAdd(clMul(fontHeight1, 0.5), clMul(fontHeight2, 0.5)), textHeight1),
                pt2.ascent()
            ),
            clMul(width, 0.8), pt2, 0, 0
        )
    }
    cv.drawBitmap(qr, clMul(0.1, width), totalHeight, pt1)
    if (clTruthy(text3)) {
        self.drawText(
            cv, text3, clMul(0.5, width),
            clSub(
                clAdd(clAdd(totalHeight, clMul(width, 0.8)), clMul(fontHeight3, 0.5)),
                pt3.ascent()
            ),
            clMul(width, 0.8), pt3, 0, 0
        )
    }
    qr.recycle()
    return bmp
}

private fun caDonateSaveImage(state: dynamic) {
    try {
        try {
            val saved = js("ScriptInterface").saveImageToPictures(state.bmp, "ca_donate.png")
            if (!clTruthy(saved)) throw js("java.lang.IllegalStateException")("save failed")
            js("Common").toast(clAdd("图片已保存至", saved))
            state.imgSaved = true
        } catch (e: dynamic) {
            js("Common").toast(clAdd("图片保存失败\n", e))
        }
    } catch (e: dynamic) {
        js("erp")(e)
    }
}

private fun caDonateLongClick(
    self: dynamic, donateMethods: dynamic, img: dynamic, state: dynamic
): dynamic {
    try {
        js("Common").showListChooser(
            donateMethods.map({ e: dynamic -> e.name }),
            { pos: dynamic ->
                val oldBmp = state.bmp
                state.bmp = self.getDonateImage(clDp(240), donateMethods[pos])
                img.setImageBitmap(state.bmp)
                if (clTruthy(oldBmp)) oldBmp.recycle()
                js("undefined")
            }
        )
        return true
    } catch (e: dynamic) {
        js("erp")(e)
        return true
    }
}

// ---------------- 安装（views 块） ----------------

fun installCaLibraryViews(api: dynamic) {
    api.showOnlineLib = clSelf1Js { self: dynamic, callback: dynamic ->
        caShowOnlineLib(self, api, callback)
    }
    api.showModeChooser = { callback: dynamic ->
        caShowModeChooser(api, callback)
        js("undefined")
    }
    api.showManageBgImage = { callback: dynamic ->
        caShowManageBgImage(api, callback)
        js("undefined")
    }
    api.showIconChooser = clSelf2Js { self: dynamic, callback: dynamic, onDismiss: dynamic ->
        caShowIconChooser(self, api, callback, onDismiss)
    }
    api.customIcon = { path: dynamic, size: dynamic, preview: dynamic ->
        caCustomIcon(api, path, size, preview)
    }
    api.drawQRCode = { bmp: dynamic, code: dynamic, decorator: dynamic ->
        caDrawQRCode(bmp, code, decorator)
        js("undefined")
    }

    val lib = api.Library
    if (clTruthy(lib)) {
        var lazy = lib.__lazy
        if (!clTruthy(lazy)) {
            lazy = clObject()
            lib.__lazy = lazy
        }
        lazy.donate = clSelf1Js { self: dynamic, donateMethods: dynamic ->
            caShowDonateDialog(self, api, donateMethods)
            js("undefined")
        }
    }
}
