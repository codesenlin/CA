@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

// ---------------- 参数表 helper ----------------

internal fun cbCreateParamTable(table: dynamic): dynamic {
    val layout = cbNewTableLayout()
    layout.setPadding(cbDp(10), cbDp(10), cbDp(10), cbDp(10))
    // 原实现这里写的是 `for (i = 0; ...)`，会泄漏一个全局 i；这里收成局部变量。
    var i = 0
    while (i < cbLength(table)) {
        layout.addView(table[i], cbNewTableParams(-1, -2))
        i++
    }
    return layout
}

internal fun cbCreateParamRow(text: dynamic, view: dynamic): dynamic {
    val row = cbNewTableRow()
    row.setGravity(js("G.Gravity.CENTER"))
    val label = cbNewTextView()
    label.setText(text)
    label.setPadding(cbDp(10), cbDp(10), cbDp(10), cbDp(10))
    label.setLayoutParams(cbNewTableRowParams2(-1, -2))
    js("Common").applyStyle(label, "textview_default", 2)
    row.addView(label)
    row.addView(view, cbNewTableRowParams3(0, -2, 1))
    return row
}

internal fun cbCreateParamTextbox(o: dynamic): dynamic {
    val ret = cbNewEditText()
    ret.setText(if (cbTruthy(o.text)) cbString(o.text) else "")
    ret.setHint(if (cbTruthy(o.hint)) cbString(o.hint) else "")
    ret.setSingleLine(!cbTruthy(o.multiline))
    ret.setImeOptions(js("G.EditorInfo.IME_FLAG_NO_FULLSCREEN"))
    if (cbTruthy(o.inputType)) ret.setInputType(o.inputType)
    if (cbTruthy(o.keyListener)) ret.setKeyListener(o.keyListener)
    if (cbTruthy(o.transformationMethod)) ret.setTransformationMethod(o.transformationMethod)
    ret.setSelection(ret.length())
    js("Common").applyStyle(ret, "edittext_default", 2)
    return ret
}

internal fun cbCreateVariableSelector(
    api: dynamic,
    onChange: dynamic,
    wrapped: dynamic,
    text: dynamic,
    hint: dynamic
): dynamic {
    // 原实现是 `wrapped || new G.EditText(ctx)`，需要短路，不能提前创建。
    val edit = if (cbTruthy(wrapped)) wrapped else cbNewEditText()
    if (!cbTruthy(wrapped)) {
        edit.setText(cbOr(text, ""))
        edit.setHint(cbOr(hint, "点击选择标签"))
    }
    edit.setImeOptions(js("G.EditorInfo.IME_FLAG_NO_FULLSCREEN"))
    edit.setInputType(js("G.InputType.TYPE_NULL"))
    edit.setOnClickListener(cbNewClickListener({ _v: dynamic ->
        cbVariableSelectorClick(api, edit, onChange)
    }))
    return edit
}

internal fun cbVariableSelectorClick(api: dynamic, edit: dynamic, onChange: dynamic): dynamic {
    try {
        val o = api.showBatchBuilder
        if (!cbTruthy(o.chooseVariable)) return js("undefined")
        o.chooseVariable({ data: dynamic ->
            edit.setText(data.label)
            onChange(data.label)
            js("undefined")
        })
    } catch (e: dynamic) {
        js("erp")(e)
    }
    return js("undefined")
}

// ---------------- showActions ----------------

internal fun cbShowActions(api: dynamic, self: dynamic, actions: dynamic, onDismiss: dynamic) {
    js("G").ui({
        cbShowActionsUi(api, self, actions, onDismiss)
        js("undefined")
    })
}

internal fun cbShowActionsUi(api: dynamic, self: dynamic, actions: dynamic, onDismiss: dynamic) {
    try {
        if (!cbTruthy(self.vmaker)) {
            self.vmaker = js("UIHelp").settingItem
            self.vbinder = { holder: dynamic, e: dynamic ->
                cbShowActionsBinder(holder, e)
                js("undefined")
            }
        }
        val l = cbFilter(
            cbMap(actions, { e: dynamic -> cbShowActionsMap(api, e) }),
            { e: dynamic -> cbLooseNe(e.action, js("null")) }
        )
        if (cbLength(l) == 0) {
            js("Common").toast("没有可选的动作")
            return
        }
        val frame = cbNewFrameLayout()
        js("Common").applyStyle(frame, "message_bg")
        val list = cbNewListView()
        list.setLayoutParams(cbNewFrameParams2(-1, -2))
        list.setAdapter(cbNewSimpleListAdapter(l, self.vmaker, self.vbinder))
        var popup: dynamic = js("undefined")
        list.setOnItemClickListener(cbNewItemClickListener(
            { _parent: dynamic, _view: dynamic, pos: dynamic, _id: dynamic ->
                cbShowActionsClick(l, popup, pos)
            }
        ))
        frame.addView(list)
        popup = js("PopupWindow").showDialog("ca.selectAction", frame, -1, -2)
        js("PWM").addPopup(popup)
        if (cbTruthy(onDismiss)) popup.on("hide", onDismiss)
    } catch (e: dynamic) {
        js("erp")(e)
    }
}

internal fun cbShowActionsMap(api: dynamic, e: dynamic): dynamic {
    val action = api.Actions[e.action]
    if (!cbTruthy(action)) return cbObj()
    val o = cbObj()
    o.text = if (cbTruthy(action.getName)) action.getName(e) else action.name
    o.description = if (cbTruthy(action.getDescription)) {
        action.getDescription(e)
    } else {
        action.description
    }
    o.action = if (cbTruthy(action.available) && !cbTruthy(action.available(e))) {
        js("null")
    } else {
        action
    }
    o.param = e
    return o
}

internal fun cbShowActionsBinder(holder: dynamic, e: dynamic) {
    if (cbIsObject(e)) {
        holder.title.setText(js("Common").toString(e.text))
        if (cbTruthy(e.description)) {
            holder.desp.setText(js("Common").toString(e.description))
            holder.desp.setVisibility(js("G.View.VISIBLE"))
        } else {
            holder.desp.setVisibility(js("G.View.GONE"))
        }
    } else {
        holder.title.setText(js("Common").toString(e))
        holder.desp.setVisibility(js("G.View.GONE"))
    }
}

internal fun cbShowActionsClick(l: dynamic, popup: dynamic, pos: dynamic): dynamic {
    try {
        val e = l[pos]
        if (!cbTruthy(e.action.execute(e.param))) popup.hide()
        return true
    } catch (e: dynamic) {
        js("erp")(e)
    }
    return js("undefined")
}

internal fun cbBatchDefaultContent(api: dynamic, self: dynamic): dynamic {
    if (cbTruthy(self.content_default)) return self.content_default
    val menu = cbArray()

    val addItem = cbObj()
    addItem.text = "添加/粘贴变量……"
    addItem.onclick = {
        self.makeVariable({ variable: dynamic ->
            self.insertVariable(variable, true)
            js("undefined")
        })
        js("undefined")
    }
    menu.push(addItem)

    val chooseItem = cbObj()
    chooseItem.text = "选择变量……"
    chooseItem.onclick = {
        self.chooseVariable({ o: dynamic ->
            self.selectLink(o.span)
            self.showVariableMenu(o)
            js("undefined")
        })
        js("undefined")
    }
    menu.push(chooseItem)

    val previewItem = cbObj()
    previewItem.text = "预览"
    previewItem.onclick = {
        if (!cbTruthy(self.edit.length())) {
            js("Common").toast("模板为空")
        } else {
            js("Common").showTextDialog(cbJoin(self.export(), "\n"))
        }
        js("undefined")
    }
    menu.push(previewItem)

    val historyItem = cbObj()
    historyItem.text = "保存至历史"
    historyItem.onclick = {
        if (!cbTruthy(self.edit.length())) {
            js("Common").toast("模板为空")
            js("undefined")
        } else {
            cbForEach(self.export(), { e: dynamic ->
                if (cbTruthy(cbLength(e))) api.addHistory(e)
                js("undefined")
            })
            if (cbTruthy(api.history)) api.showHistory()
            self.popup.exit()
            js("Common").toast("已保存至历史")
            js("undefined")
        }
    }
    menu.push(historyItem)

    val fileItem = cbObj()
    fileItem.text = "保存至函数文件"
    fileItem.onclick = {
        if (!cbTruthy(self.edit.length())) {
            js("Common").toast("模板为空")
            js("undefined")
        } else {
            self.addExp()
            val opts = cbObj()
            opts.mimeType = "text/plain"
            opts.hint = "generated.mcfunction"
            opts.export = { uri: dynamic ->
                try {
                    js("ExternalStorage").writeFileContent(
                        uri,
                        cbAdd(
                            cbAdd("# This file is spawned by CA\n# Template: ", self.flatten()),
                            cbAdd("\n\n", cbJoin(self.export(), "\n"))
                        )
                    )
                    js("Common").toast("函数文件已保存")
                } catch (e: dynamic) {
                    js("Common").toast(cbAdd("保存函数文件失败\n", e))
                }
                js("undefined")
            }
            js("ExternalStorage").showExportActions(opts)
            js("undefined")
        }
    }
    menu.push(fileItem)

    val favItem = cbObj()
    favItem.text = "收藏模板"
    favItem.onclick = {
        if (!cbTruthy(self.edit.length())) {
            js("Common").toast("模板为空")
            js("undefined")
        } else {
            val cmd = self.flatten()
            val data = cbObj()
            data.value = cmd
            data.source = "batch"
            val opts = cbObj()
            opts.mode = 0
            opts.data = data
            opts.callback = cbThis0Js { dlg: dynamic ->
                dlg.folder.children.push(dlg.data)
                js("Common").toast("模板已收藏")
                self.addExp()
                js("undefined")
            }
            opts.onDismiss = {
                if (cbTruthy(api.history)) api.showHistory()
                js("undefined")
            }
            api.showFavEditDialog(opts)
            js("undefined")
        }
    }
    menu.push(favItem)

    val clearItem = cbObj()
    clearItem.text = "清空并关闭"
    clearItem.onclick = {
        self.edit.setText("")
        self.popup.exit()
        js("undefined")
    }
    menu.push(clearItem)

    val view = self.buildMenuView(menu)
    self.content_default = view
    js("PWM").registerResetFlag(self, "content_default")
    return view
}

// ---------------- 安装 ----------------

/**
 * batch-core lazy chunk 的安装入口：提示、参数表、插件菜单/表达式、showActions。
 * showBatchBuilder / BatchPattern 分别由 batch-builder / batch-pattern 块安装，
 * 避免同一 API 被多个块覆盖；三块都缺失时 CA.kt 的 stub 生效。
 */
fun installCaBatchCore(api: dynamic) {
    api.SpecialTips = cbBuildSpecialTips()
    api.getTip = { cbGetTip(api) }
    api.createParamTable = { table: dynamic -> cbCreateParamTable(table) }
    api.createParamRow = { text: dynamic, view: dynamic -> cbCreateParamRow(text, view) }
    api.createParamTextbox = { o: dynamic -> cbCreateParamTextbox(o) }
    api.createVariableSelector = {
            onChange: dynamic,
            wrapped: dynamic,
            text: dynamic,
            hint: dynamic ->
        cbCreateVariableSelector(api, onChange, wrapped, text, hint)
    }
    // 内部接缝：batch-builder 的 getDefaultContent 需要默认内容菜单，
    // 但 builder 块 64 KiB 放不下，因此菜单实现在这里，由 core 块安装。
    // 下划线前缀表示非公开 API，不参与 installCaBatch 的原有键集合。
    api.__batchDefaultContent = { api2: dynamic, self2: dynamic ->
        cbBatchDefaultContent(api2, self2)
    }
    api.PluginMenu = js("[]")
    api.PluginExpression = js("[]")
    api.showActions = cbMakeSelf2Js { self: dynamic, actions: dynamic, onDismiss: dynamic ->
        cbShowActions(api, self, actions, onDismiss)
        js("undefined")
    }
}
