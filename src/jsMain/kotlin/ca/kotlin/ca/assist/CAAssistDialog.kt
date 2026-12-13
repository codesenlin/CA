@file:Suppress("LocalVariableName")

package ca.kotlin.ca.assist


/**
 * CA.Assist · assist-dialog 块：通用参数对话框（int/uint/float/custom/plain/relative）与 JSON 编辑。
 *
 * 通过 installCaAssistDialog 覆盖 CA.Assist.editParamDialog / editParamJSON。
 * caaEditParamJSON 里调 asApi.editComponent（组件块）也是运行时查表，不在编译期产生跨块边。
 */

// ---------------- 参数编辑器公共逻辑 ----------------

private fun caaInitTextBox(e: dynamic, defVal: dynamic): dynamic {
    val ret = caaNewEditText()
    ret.setText(
        if (caaTruthy(defVal)) caaString(defVal)
        else if (caaTruthy(e.text)) e.text
        else ""
    )
    ret.setSingleLine(true)
    ret.setPadding(0, caaDp(10), 0, caaDp(10))
    ret.setLayoutParams(caaNewLinearLayoutParams2(-1, -2))
    ret.setSelection(ret.length())
    js("Common").applyStyle(ret, "edittext_default", 2)
    return ret
}

private fun caaInitListener(ret: dynamic, l: dynamic, gText: dynamic) {
    l.getText = { pure: dynamic ->
        if (caaTruthy(pure)) ret.getText() else gText()
    }
    l.setText = { value: dynamic ->
        ret.setText(caaString(value))
        js("undefined")
    }
    ret.addTextChangedListener(caaNewTextWatcher({ s: dynamic ->
        try {
            l.onTextChanged(s)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    }))
}

private fun caaDialogIntText(ret: dynamic): dynamic {
    val t = ret.getText()
    if (!caaTruthy(t.length())) return js("undefined")
    if (caaIsFinite(t)) return caaParseInt(t)
    js("Common").toast("内容不是数字！")
    return js("null")
}

private fun caaDialogUintText(ret: dynamic): dynamic {
    val t = ret.getText()
    if (!caaTruthy(t.length())) return js("undefined")
    if (caaIsFinite(t)) return caaAbs(caaParseInt(t))
    js("Common").toast("内容不是数字！")
    return js("null")
}

private fun caaDialogFloatText(ret: dynamic): dynamic {
    val t = ret.getText()
    if (!caaTruthy(t.length())) return js("undefined")
    if (caaIsFinite(t)) return caaParseFloat(t)
    js("Common").toast("内容不是数字！")
    return js("null")
}

private fun caaDialogCustomText(ret: dynamic, finish: dynamic): dynamic {
    if (ret.length() == 0) return js("undefined")
    if (caaRegExpTest(finish, "", ret.getText())) return ret.getText()
    js("Common").toast("内容不合规范！")
    return js("null")
}

private fun caaDialogPlainText(ret: dynamic): dynamic {
    return if (ret.length() > 0) ret.getText() else js("undefined")
}

private fun caaRelativeGetText(e: dynamic, ret: dynamic, rela: dynamic, pure: dynamic): dynamic {
    e.isRela = rela.isChecked()
    e.offset = ret.getText()
    if (caaTruthy(pure)) {
        return caaAdd(if (caaTruthy(e.isRela)) "~" else "", caaParseFloat(e.offset))
    }
    if (!caaTruthy(e.offset.length())) return js("undefined")
    if (caaIsFinite(e.offset)) {
        return caaAdd(if (caaTruthy(e.isRela)) "~" else "", caaParseFloat(e.offset))
    }
    js("Common").toast("内容不是数字！")
    return js("null")
}

private fun caaRelativeSetText(value: dynamic, ret: dynamic, rela: dynamic) {
    val s = caaString(value)
    val f = caaStartsWith(s, "~")
    rela.setChecked(f)
    ret.setText(if (f) caaSlice(s, 1, js("undefined")) else s)
}

private fun caaParamDialogOk(listener: dynamic, onReset: dynamic, callback: dynamic, popup: dynamic) {
    try {
        val t = listener.getText()
        if (caaLooseEq(caaTypeof(t), "undefined") && caaTruthy(onReset)) {
            onReset()
        } else if (caaNullish(t)) {
            // 原实现：t == null（含 undefined 且没有 onReset）时直接 return，不关闭对话框。
            return
        } else {
            callback(caaString(t))
        }
        popup.exit()
    } catch (e: dynamic) {
        js("erp")(e)
    }
}

private fun caaParamFilterText(adpt: dynamic, s: dynamic) {
    val text = caaString(s)
    if (caaTruthy(text)) {
        val keep = js("Accel").filterTexts(text)
        adpt.setFilter({ _e: dynamic, i: dynamic -> keep[i] })
    } else {
        adpt.clearFilter()
    }
}

// ---------------- 通用参数编辑对话框 ----------------

private fun caaEditParamDialogUi(
    asApi: dynamic,
    self: dynamic,
    e: dynamic,
    callback: dynamic,
    onReset: dynamic
) {
    var layout: dynamic = js("null")
    var title: dynamic = js("null")
    var ret: dynamic = js("null")
    var exit: dynamic = js("null")
    var popup: dynamic = js("null")
    var t: dynamic = js("null")
    val listener = caaObj()
    val suggestion = caaObj()

    if (!caaTruthy(self.initTextBox)) {
        self.initTextBox = { e2: dynamic, defVal: dynamic -> caaInitTextBox(e2, defVal) }
        self.initListener = { ret2: dynamic, l: dynamic, gText: dynamic ->
            caaInitListener(ret2, l, gText)
            js("undefined")
        }
    }

    layout = caaNewLinearLayout()
    layout.setOrientation(js("G.LinearLayout.VERTICAL"))
    layout.setPadding(caaDp(15), caaDp(15), caaDp(15), 0)
    js("Common").applyStyle(layout, "message_bg")

    title = caaNewTextView()
    title.setText(caaAdd(caaAdd("编辑“", e.param.name), "”"))
    title.setLayoutParams(caaNewLinearLayoutParams2(-1, -2))
    title.setPadding(0, 0, 0, caaDp(10))
    js("Common").applyStyle(title, "textview_default", 4)
    layout.addView(title)

    val p = e.param.type
    if (caaLooseEq(p, "int")) {
        ret = self.initTextBox(e)
        layout.addView(ret)
        ret.setInputType(caaBitOr(
            js("G.InputType.TYPE_CLASS_NUMBER"),
            js("G.InputType.TYPE_NUMBER_FLAG_SIGNED")
        ))
        self.initListener(ret, listener, { caaDialogIntText(ret) })
        js("Common").postIME(ret)
    } else if (caaLooseEq(p, "uint")) {
        ret = self.initTextBox(e)
        layout.addView(ret)
        ret.setInputType(js("G.InputType.TYPE_CLASS_NUMBER"))
        self.initListener(ret, listener, { caaDialogUintText(ret) })
        js("Common").postIME(ret)
    } else if (caaLooseEq(p, "float")) {
        ret = self.initTextBox(e)
        layout.addView(ret)
        ret.setInputType(caaBitOr(
            caaBitOr(
                js("G.InputType.TYPE_CLASS_NUMBER"),
                js("G.InputType.TYPE_NUMBER_FLAG_SIGNED")
            ),
            js("G.InputType.TYPE_NUMBER_FLAG_DECIMAL")
        ))
        self.initListener(ret, listener, { caaDialogFloatText(ret) })
        js("Common").postIME(ret)
    } else if (caaLooseEq(p, "relative")) {
        ret = self.initTextBox(e, if (caaIsNaN(e.offset)) "" else e.offset)
        layout.addView(ret)
        ret.setInputType(caaBitOr(
            caaBitOr(
                js("G.InputType.TYPE_CLASS_NUMBER"),
                js("G.InputType.TYPE_NUMBER_FLAG_SIGNED")
            ),
            js("G.InputType.TYPE_NUMBER_FLAG_DECIMAL")
        ))
        val rela = caaNewCheckBox()
        rela.setChecked(caaBoolean(e.isRela))
        rela.setLayoutParams(caaNewLinearLayoutParams3(-2, -2, 0))
        rela.getLayoutParams().setMargins(0, 0, 0, caaDp(10))
        rela.setText("启用相对参数")
        layout.addView(rela)
        listener.getText = { pure: dynamic -> caaRelativeGetText(e, ret, rela, pure) }
        listener.setText = { value: dynamic ->
            caaRelativeSetText(value, ret, rela)
            js("undefined")
        }
        // 原实现无条件调用 listener.onTextChanged；没有 suggestion 时该字段不存在，
        // 异常被下面的 catch 吞掉。这里保留同样行为。
        ret.addTextChangedListener(caaNewTextWatcher({ s: dynamic ->
            try {
                listener.onTextChanged()
            } catch (e2: dynamic) {
                js("erp")(e2)
            }
            js("undefined")
        }))
        js("Common").postIME(ret)
    } else if (caaLooseEq(p, "custom")) {
        ret = self.initTextBox(e)
        layout.addView(ret)
        ret.setInputType(js("G.InputType.TYPE_CLASS_TEXT"))
        self.initListener(ret, listener, { caaDialogCustomText(ret, e.param.finish) })
        js("Common").postIME(ret)
    } else {
        if (caaLooseEq(p, "command")) {
            js("CA").his.forEach({ h: dynamic ->
                suggestion[h] = h
                js("undefined")
            })
        }
        ret = self.initTextBox(e)
        layout.addView(ret)
        ret.setInputType(js("G.InputType.TYPE_CLASS_TEXT"))
        self.initListener(ret, listener, { caaDialogPlainText(ret) })
        js("Common").postIME(ret)
    }

    if (caaTruthy(e.param.suggestion)) {
        t = if (caaInstanceOf(e.param.suggestion, js("Object"))) {
            e.param.suggestion
        } else {
            js("CA").IntelliSense.library.enums[e.param.suggestion]
        }
        if (caaIsArray(t)) {
            caaForIn(t, { i: dynamic ->
                suggestion[t[i]] = t[i]
                js("undefined")
            })
        } else {
            caaForIn(t, { i: dynamic ->
                if (caaTruthy(t[i])) {
                    suggestion[caaAdd(caaAdd(i, " - "), t[i])] = i
                } else {
                    suggestion[i] = i
                }
                js("undefined")
            })
        }
    }

    if (caaTruthy(listener.setText)) {
        val suggKeys = caaObjectKeys(suggestion)
        js("Accel").setFilterTexts(suggKeys)
        val sugg = caaNewListView()
        val adpt = caaNewFilterListAdapter(
            caaNewSimpleListAdapter(suggKeys, asApi.smallVMaker, asApi.smallVBinder, js("undefined"))
        )
        sugg.setBackgroundColor(js("G.Color.TRANSPARENT"))
        sugg.setLayoutParams(caaNewLinearLayoutParams3(-1, 0, 1))
        sugg.setAdapter(adpt.build())
        sugg.setOnItemClickListener(caaNewItemClickListener({
            parent: dynamic,
            view: dynamic,
            pos: dynamic,
            id: dynamic ->
            try {
                listener.setText(suggestion[parent.getItemAtPosition(pos)])
            } catch (e2: dynamic) {
                js("erp")(e2)
            }
            js("undefined")
        }))
        layout.addView(sugg)
        if (caaLooseEq(js("G").style, "Material")) {
            sugg.setFastScrollEnabled(true)
            sugg.setFastScrollAlwaysVisible(false)
        }
        listener.onTextChanged = { s: dynamic ->
            caaParamFilterText(adpt, s)
            js("undefined")
        }
        if (caaTruthy(listener.getText)) listener.onTextChanged(listener.getText(true))
    }

    exit = caaNewTextView()
    exit.setLayoutParams(caaNewLinearLayoutParams2(-1, -2))
    exit.setText("确定")
    exit.setGravity(js("G.Gravity.CENTER"))
    exit.setPadding(caaDp(10), caaDp(10), caaDp(10), caaDp(15))
    js("Common").applyStyle(exit, "button_critical", 3)
    exit.setOnClickListener(caaNewClickListener({ _v: dynamic ->
        caaParamDialogOk(listener, onReset, callback, popup)
        js("undefined")
    }))
    layout.addView(exit)
    popup = js("PopupPage").showDialog("ca.assist.ParamEditor.Common", layout, -1, -2)
}

private fun caaEditParamDialog(
    asApi: dynamic,
    self: dynamic,
    e: dynamic,
    callback: dynamic,
    onReset: dynamic
) {
    js("G").ui({
        try {
            caaEditParamDialogUi(asApi, self, e, callback, onReset)
        } catch (e2: dynamic) {
            js("erp")(e2)
        }
        js("undefined")
    })
}

// ---------------- JSON 参数编辑 ----------------

private fun caaEditParamJSON(
    asApi: dynamic,
    self: dynamic,
    e: dynamic,
    callback: dynamic,
    onReset: dynamic
): dynamic {
    if (!caaTruthy(self.refresh)) {
        self.refresh = { e2: dynamic, data: dynamic, callback2: dynamic ->
            e2.jsonData = data
            callback2(js("MapScript").toSource(data)) // 原为 core 的 external val MapScript；改成 js() 访问同一全局，拆块后不再链接 core
            js("undefined")
        }
        self.modify = { e2: dynamic, callback2: dynamic ->
            val opts = caaObj()
            opts.source = e2.jsonData
            opts.rootname = e2.param.name
            opts.update = caaThis0Js { thisObj: dynamic ->
                self.refresh(e2, thisObj.source, callback2)
                js("undefined")
            }
            js("JSONEdit").show(opts)
            js("undefined")
        }
        self.buildnew = { e2: dynamic, callback2: dynamic ->
            js("JSONEdit").create({ data: dynamic ->
                self.refresh(e2, data, callback2)
                js("undefined")
            }, e2.param.name)
            js("undefined")
        }

        val edit = caaObj()
        edit.text = "编辑"
        edit.onclick = { _v: dynamic, tag: dynamic ->
            self.modify(tag.e, tag.callback)
            js("undefined")
        }
        val build = caaObj()
        build.text = "新建"
        build.onclick = { _v: dynamic, tag: dynamic ->
            self.buildnew(tag.e, tag.callback)
            js("undefined")
        }
        val reset = caaObj()
        reset.text = "重置参数"
        reset.onclick = { _v: dynamic, tag: dynamic ->
            tag.onReset()
            js("undefined")
        }
        reset.hidden = { tag: dynamic -> !caaTruthy(tag.onReset) }
        val cancel = caaObj()
        cancel.text = "取消"
        cancel.onclick = { _v: dynamic ->
            js("undefined")
        }
        self.editmenu = caaArr(edit, build, reset, cancel)
    }

    if (caaTruthy(e.param.component)) {
        return asApi.editComponent(e, callback, onReset)
    }
    if (caaIn("jsonData", e)) {
        val tag = caaObj()
        tag.e = e
        tag.callback = callback
        tag.onReset = onReset
        js("Common").showOperateDialog(self.editmenu, tag)
    } else {
        self.buildnew(e, callback)
    }
    return js("undefined")
}

// ---------------- chunk 安装入口 ----------------

/**
 * 把通用参数对话框 / JSON 编辑挂到给定的 Assist 对象上（主包装配与 chunk install 共用）。
 *
 * 幂等（重复执行只是重新赋值同一对象上的方法）。
 * self 语义保持原样：wrapper 仍是 caaSelf3Js 生成的具名 `function self(a, b, c)`，
 * 缓存（self.initTextBox / self.refresh / self.editmenu ...）仍然挂在函数对象自身上。
 */
internal fun installCaAssistDialogOn(a: dynamic) {
    a.editParamDialog = caaSelf3Js { self: dynamic, e: dynamic, callback: dynamic, onReset: dynamic ->
        caaEditParamDialog(a, self, e, callback, onReset)
        js("undefined")
    }
    // 原实现（CAAssistModule.kt L1866-1868）这个 wrapper 没有尾随 js("undefined")，照旧。
    a.editParamJSON = caaSelf3Js { self: dynamic, e: dynamic, callback: dynamic, onReset: dynamic ->
        caaEditParamJSON(a, self, e, callback, onReset)
    }
}

/** assist-dialog chunk 的安装入口：把本块方法挂到 ca.Assist 上（要求 assist-core 已建立）。 */
fun installCaAssistDialog(ca: dynamic) {
    val assist = ca.Assist
    // 防御：assist-core 缺失（或宿主没装 CA.kt 的启动占位）时静默跳过。
    // 启动链正常时 Assist 一定存在；这里只保证缺块不会把 manifest 里的后续块带崩。
    if (!caaTruthy(assist)) return
    installCaAssistDialogOn(assist)
}
