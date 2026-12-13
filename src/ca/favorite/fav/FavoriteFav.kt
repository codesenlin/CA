@file:Suppress("LocalVariableName")

package ca.kotlin.ca.favorite.fav

import ca.kotlin.core.*
import ca.kotlin.ca.favorite.common.*

// ---------------- showFavEditDialog ----------------









/**
 * 原实现靠 `o.callback()` 以 o 为 this 调用，再把 this.folder 当目标文件夹；
 * 这里用 cafThisJs 保留真实 this。
 */


private fun cafFavoriteTrace(self: dynamic, data: dynamic, root: dynamic): dynamic {
    val a = root.children
    var i = 0
    while (i < cafLength(a)) {
        if (cafLooseEq(data, a[i])) return cafArray1(root)
        if (cafTruthy(a[i].children)) {
            val r = self.trace(data, a[i])
            if (cafTruthy(r)) {
                r.unshift(root)
                return r
            }
        }
        i++
    }
    return js("undefined")
}

private fun cafFavoriteInit(api: dynamic, self: dynamic, data: dynamic) {
    val t = js("({})")
    t.key = "根"
    t.children = api.fav
    // 对应 `self.trace(data, t) || [t]`：左侧为真时不再构造 [t]。
    val traced = self.trace(data, t)
    self.path = if (cafTruthy(traced)) traced else cafArray1(t)
    self.refresh(data)
}

private fun cafFavoriteRefresh(api: dynamic, self: dynamic, data: dynamic) {
    val t = self.path[cafLength(self.path) - 1]
    self.array = t.children.slice()
    self.selection = cafNewArray(cafLength(self.array))
    if (cafNotNull(data)) self.selection[self.array.indexOf(data)] = true
    if (cafLength(self.array) == 0) {
        self.adapter = null
        self.list.setAdapter(js("EmptyAdapter"))
    } else {
        if (cafTruthy(self.adapter)) {
            self.adapter.setSync(self.array)
        } else {
            val a = cafNewSimpleListAdapter(self.array, self.vmaker, self.vbinder)
            self.list.setAdapter(a)
            self.adapter = js("SimpleListAdapter").getController(a)
        }
    }
    self.pathbar.setVisibility(if (cafLength(self.path) > 1) js("G.View.VISIBLE") else js("G.View.GONE"))
    self.pathbar.setText("返回上层 " + self.path.map({ e: dynamic -> e.key }).join(" > "))
    self.refreshBar()
}

private fun cafFavoriteRefreshBar(self: dynamic) {
    var c = 0
    var i = 0
    while (i < cafLength(self.selection)) {
        if (cafTruthy(self.selection[i])) c++
        i++
    }
    i = 0
    while (i < cafLength(self.actions)) {
        val e = self.actions[i]
        if (cafLooseEq(e.type, 0)) {
            // 总是显示
            e.view.setVisibility(js("G.View.VISIBLE"))
        } else if (cafLooseEq(e.type, 1)) {
            // 仅选中 1 个时显示
            e.view.setVisibility(if (c == 1) js("G.View.VISIBLE") else js("G.View.GONE"))
        } else if (cafLooseEq(e.type, 2)) {
            // 选中 1 个或多个时显示
            e.view.setVisibility(if (c > 0) js("G.View.VISIBLE") else js("G.View.GONE"))
        }
        i++
    }
    self.title.setText("编辑 收藏 （" + c + "/" + cafLength(self.selection) + "）")
}

private fun cafFavoriteEditFav(api: dynamic, self: dynamic, pos: dynamic) {
    val opts = js("({})")
    opts.mode = 1
    opts.data = self.array[pos]
    opts.folder = self.path[cafLength(self.path) - 1]
    opts.callback = { self.refresh() }
    api.showFavEditDialog(opts)
}

private fun cafFavoriteMoveCallback(api: dynamic, self: dynamic, thisObj: dynamic, fd: dynamic, a: dynamic) {
    var i = 0
    while (i < cafLength(a)) {
        api.removeFavorite(a[i], fd.children)
        api.addFavorite(a[i], thisObj.folder.children)
        i++
    }
    self.refresh()
}

private fun cafFavoriteMove(api: dynamic, self: dynamic) {
    val fd = self.path[cafLength(self.path) - 1]
    val a = js("[]")
    var i = 0
    while (i < cafLength(self.selection)) {
        if (cafTruthy(self.selection[i])) a.push(self.array[i])
        i++
    }
    val opts = js("({})")
    opts.mode = 2
    opts.folder = fd
    opts.hiddenFolder = a
    opts.callback = cafThisJs { thisObj: dynamic ->
        cafFavoriteMoveCallback(api, self, thisObj, fd, a)
    }
    api.showFavEditDialog(opts)
}

private fun cafFavoriteImportUri(api: dynamic, self: dynamic, fd: dynamic, uri: dynamic) {
    try {
        val content = js("ExternalStorage").readFileContent(uri, "UTF-8", "[]")
        val r = cafJsonParse(content)
        if (!cafTruthy(cafIsArray(r))) cafThrow("不正确的收藏夹格式")
        r.forEach({ e: dynamic -> api.addFavorite(e, fd.children) })
        self.refresh()
        js("Common").toast("收藏已成功导入")
    } catch (e: dynamic) {
        js("erp")(e, true)
        js("Common").toast("收藏夹导入失败\n$e")
    }
}

private fun cafFavoriteImport(api: dynamic, self: dynamic) {
    val fd = self.path[cafLength(self.path) - 1]
    val opts = js("({})")
    opts.mimeType = "application/json"
    opts.uri = { uri: dynamic -> cafFavoriteImportUri(api, self, fd, uri) }
    js("ExternalStorage").showImportActions(opts)
}

private fun cafFavoriteExport(api: dynamic, self: dynamic) {
    // 原实现同样声明了 fd 但未使用，保留以对照行为。
    @Suppress("UNUSED_VARIABLE")
    val fd = self.path[cafLength(self.path) - 1]
    val a = js("[]")
    var i = 0
    while (i < cafLength(self.selection)) {
        if (cafTruthy(self.selection[i])) a.push(self.array[i])
        i++
    }
    val opts = js("({})")
    opts.mimeType = "application/json"
    opts.hint = "收藏.json"
    opts.export = { uri: dynamic ->
        js("ExternalStorage").writeFileContent(uri, cafJsonStringify(a))
    }
    js("ExternalStorage").showExportActions(opts)
}

private fun cafFavoriteDelete(api: dynamic, self: dynamic) {
    var c = 0
    // 原实现的 bug 原样保留：从 selection.length 开始（多一轮且永远跳过），
    // 且 removeFavorite 不传 folder，所以只会从根收藏夹里删除。
    var i = cafLength(self.selection)
    while (i >= 0) {
        if (cafTruthy(self.selection[i])) {
            api.removeFavorite(self.array[i])
            c++
        }
        i--
    }
    js("Common").toast(c.toString() + "条命令已删除")
    self.refresh()
}

private fun cafFavoriteEditActions(api: dynamic, self: dynamic): dynamic {
    val actions = js("[]")
    val selectAll: dynamic = { cafSelectionSelectAll(self) }
    val invert: dynamic = { cafSelectionInvert(self) }
    val clear: dynamic = { cafSelectionClear(self) }
    val move: dynamic = { cafFavoriteMove(api, self) }
    val importAction: dynamic = { cafFavoriteImport(api, self) }
    val export: dynamic = { cafFavoriteExport(api, self) }
    val delete: dynamic = { cafFavoriteDelete(api, self) }
    cafPushAction(actions, 0, "全选", selectAll)
    cafPushAction(actions, 2, "反选", invert)
    cafPushAction(actions, 2, "清除选择", clear)
    cafPushAction(actions, 2, "移动", move)
    cafPushAction(actions, 0, "导入", importAction)
    cafPushAction(actions, 2, "导出", export)
    cafPushAction(actions, 2, "删除", delete)
    return actions
}

private fun cafFavoriteMaker(self: dynamic, holder: dynamic): dynamic {
    val layout = cafNewLinearLayout()
    val check = cafNewCheckBox()
    val linear = cafNewLinearLayout()
    val text1 = cafNewTextView()
    val text2 = cafNewTextView()
    val edit = cafNewImageView()
    holder.check = check
    holder.text1 = text1
    holder.text2 = text2
    holder.edit = edit
    layout.setGravity(js("G.Gravity.CENTER"))
    layout.setLayoutParams(cafNewAbsListViewParams(-1, -2))
    layout.setOrientation(js("G.LinearLayout.HORIZONTAL"))
    check.setOnCheckedChangeListener(cafNewCheckedChangeListener({ v: dynamic, s: dynamic ->
        try {
            self.selection[holder.pos] = s
            if (!cafTruthy(holder.busy)) self.refreshBar()
        } catch (e: dynamic) {
            js("erp")(e)
        }
    }))
    check.setFocusable(false)
    layout.addView(check)
    edit.setImageResource(js("G.R.drawable.ic_menu_edit"))
    edit.setScaleType(js("G.ImageView.ScaleType.FIT_CENTER"))
    edit.setLayoutParams(cafNewLinearLayoutParams(cafDp(24), -1))
    edit.getLayoutParams().setMargins(cafDp(5), 0, cafDp(5), 0)
    edit.setOnClickListener(cafNewClickListener({ v: dynamic ->
        try {
            self.editFav(holder.pos)
        } catch (e: dynamic) {
            js("erp")(e)
        }
    }))
    layout.addView(edit)
    linear.setLayoutParams(cafNewWeightedLayoutParams(0, -2, 1))
    linear.setOrientation(js("G.LinearLayout.VERTICAL"))
    text1.setPadding(cafDp(10), cafDp(15), cafDp(15), cafDp(5))
    text1.setLayoutParams(cafNewLinearLayoutParams(-1, -2))
    js("Common").applyStyle(text1, "textview_default", 3)
    linear.addView(text1)
    text2.setPadding(cafDp(10), 0, cafDp(15), cafDp(15))
    text2.setLayoutParams(cafNewLinearLayoutParams(-1, -2))
    text2.setEllipsize(js("G.TextUtils.TruncateAt.END"))
    text2.setSingleLine(true)
    js("Common").applyStyle(text2, "textview_prompt", 1)
    linear.addView(text2)
    layout.addView(linear)
    return layout
}

private fun cafFavoriteBinder(self: dynamic, holder: dynamic, e: dynamic, i: dynamic) {
    holder.busy = true
    holder.check.setChecked(cafLooseEq(self.selection[i], true))
    holder.text1.setText(cafString(e.key))
    holder.text2.setText(
        if (cafTruthy(e.children)) {
            "文件夹，包含" + cafLength(e.children) + "个成员"
        } else {
            e.value
        }
    )
    holder.edit.setVisibility(if (cafTruthy(e.children)) js("G.View.GONE") else js("G.View.VISIBLE"))
    holder.busy = false
}

private fun cafFavoritePathbarClick(self: dynamic) {
    try {
        if (cafLength(self.path) < 2) return
        cafSetLength(self.path, cafLength(self.path) - 1)
        self.refresh()
    } catch (e: dynamic) {
        js("erp")(e)
    }
}

private fun cafFavoriteItemClick(self: dynamic, view: dynamic, pos: dynamic) {
    try {
        if (cafTruthy(self.array[pos].children)) {
            self.path.push(self.array[pos])
            self.refresh()
        } else {
            if (cafTruthy(self.adapter)) self.adapter.getHolder(view).check.performClick()
        }
    } catch (e: dynamic) {
        js("erp")(e)
    }
}

private fun cafFavoriteEditBuild(api: dynamic, self: dynamic) {
    self.adapter = null
    self.trace = { data: dynamic, root: dynamic -> cafFavoriteTrace(self, data, root) }
    self.init = { data: dynamic -> cafFavoriteInit(api, self, data) }
    self.refresh = { data: dynamic -> cafFavoriteRefresh(api, self, data) }
    self.refreshBar = { cafFavoriteRefreshBar(self) }
    self.editFav = { pos: dynamic -> cafFavoriteEditFav(api, self, pos) }
    self.actions = cafFavoriteEditActions(api, self)
    self.vmaker = { holder: dynamic -> cafFavoriteMaker(self, holder) }
    self.vbinder = { holder: dynamic, e: dynamic, i: dynamic ->
        cafFavoriteBinder(self, holder, e, i)
    }

    self.linear = cafNewLinearLayout()
    self.linear.setOrientation(js("G.LinearLayout.VERTICAL"))
    js("Common").applyStyle(self.linear, "container_default")

    self.header = cafNewLinearLayout()
    self.header.setOrientation(js("G.LinearLayout.HORIZONTAL"))
    self.header.setLayoutParams(cafNewLinearLayoutParams(-1, -2))
    js("Common").applyStyle(self.header, "bar_float")

    self.back = cafNewTextView()
    self.back.setText("< 返回")
    self.back.setGravity(js("G.Gravity.CENTER"))
    self.back.setPadding(cafDp(15), 0, cafDp(15), 0)
    self.back.setLayoutParams(cafNewLinearLayoutParams(-2, -1))
    js("Common").applyStyle(self.back, "button_highlight", 2)
    self.back.setOnClickListener(cafNewClickListener({ v: dynamic ->
        try {
            self.popup.exit()
        } catch (e: dynamic) {
            js("erp")(e)
        }
    }))
    self.header.addView(self.back)

    self.title = cafNewTextView()
    self.title.setPadding(0, cafDp(10), cafDp(15), cafDp(10))
    self.title.setLayoutParams(cafNewLinearLayoutParams(-2, -2))
    js("Common").applyStyle(self.title, "textview_default", 4)
    self.header.addView(self.title)

    self.hscr = cafNewHorizontalScrollView()
    self.hscr.setLayoutParams(cafNewLinearLayoutParams(-1, -1))
    self.hscr.setHorizontalScrollBarEnabled(false)
    self.hscr.setFillViewport(true)

    self.bar = cafNewLinearLayout()
    self.bar.setOrientation(js("G.LinearLayout.HORIZONTAL"))
    self.bar.setPadding(0, 0, cafDp(5), 0)
    self.bar.setLayoutParams(cafNewFrameLayoutParams(-1, -1))
    self.bar.setGravity(js("G.Gravity.RIGHT"))
    self.actions.forEach({ o: dynamic -> cafAddActionView(self, o) })
    self.hscr.addView(self.bar)
    self.header.addView(self.hscr)
    self.linear.addView(self.header)

    self.pathbar = cafNewTextView()
    self.pathbar.setLayoutParams(cafNewLinearLayoutParams(-1, -2))
    self.pathbar.setPadding(cafDp(10), cafDp(10), cafDp(10), cafDp(10))
    js("Common").applyStyle(self.pathbar, "bar_float_second")
    js("Common").applyStyle(self.pathbar, "text_prompt", 2)
    self.pathbar.setOnClickListener(cafNewClickListener({ v: dynamic ->
        cafFavoritePathbarClick(self)
    }))
    self.linear.addView(self.pathbar)

    self.list = cafNewListView()
    self.list.setOnItemClickListener(cafNewItemClickListener({
            parent: dynamic,
            view: dynamic,
            pos: dynamic,
            id: dynamic ->
        cafFavoriteItemClick(self, view, pos)
    }))
    self.linear.addView(self.list)
    if (cafLooseEq(js("G").style, "Material")) {
        self.list.setFastScrollEnabled(true)
        self.list.setFastScrollAlwaysVisible(false)
    }

    self.popup = cafNewPopupPage(self.linear, "ca.FavoriteEdit")
    self.popup.on("exit", {
        if (cafTruthy(self.callback)) self.callback()
    })

    js("PWM").registerResetFlag(self, "linear")
}

private fun cafShowFavoriteEdit(api: dynamic, self: dynamic, data: dynamic, callback: dynamic) {
    js("G").ui({
        try {
            if (!cafTruthy(self.linear)) cafFavoriteEditBuild(api, self)
            self.init(data)
            self.callback = callback
            self.popup.enter()
        } catch (e: dynamic) {
            js("erp")(e)
        }
    })
}

// ---------------- performExit ----------------

private fun cafPerformExit() {
    js("G").ui({
        try {
            js("unload")()
            if (cafLooseEq(js("MapScript").host, "AutoJs")) {
                js("ctx").finish()
            } else if (cafLooseEq(js("MapScript").host, "Android")) {
                js("ScriptInterface").quit()
            }
        } catch (e: dynamic) {
            js("erp")(e)
        }
    })
}

// ---------------- 安装 ----------------


// ---------------- 安装（收藏夹 API） ----------------

fun installCaFavoriteFav(api: dynamic) {
    api.showFavoriteEdit = cafSelf2Js { self: dynamic, data: dynamic, callback: dynamic ->
        cafShowFavoriteEdit(api, self, data, callback)
    }
    api.performExit = cafVoid0Js {
        cafPerformExit()
    }
}
