@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

internal fun cbBuildBatchPattern(api: dynamic): dynamic {
    val bp = cbObj()
    bp.list = cbBuildPatternList(api)
    bp.synclist = cbBuildPatternSyncList(api)
    bp.param = cbBuildPatternParam(api)
    bp.range = cbBuildPatternRange(api)
    bp.geometric = cbBuildPatternGeometric(api)
    bp.link = cbBuildPatternLink(api)
    bp.expr = cbBuildPatternExpr(api)
    return bp
}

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

// ---------------- 安装 ----------------

fun installCaBatch(api: dynamic) {
    api.SpecialTips = cbBuildSpecialTips()
    api.getTip = { cbGetTip(api) }
    api.showBatchBuilder = cbMakeSelf2Js { self: dynamic, text: dynamic, reset: dynamic ->
        cbShowBatchBuilder(api, self, text, reset)
        js("undefined")
    }
    api.BatchPattern = cbBuildBatchPattern(api)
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
    api.PluginMenu = js("[]")
    api.PluginExpression = js("[]")
    api.showActions = cbMakeSelf2Js { self: dynamic, actions: dynamic, onDismiss: dynamic ->
        cbShowActions(api, self, actions, onDismiss)
        js("undefined")
    }
}
