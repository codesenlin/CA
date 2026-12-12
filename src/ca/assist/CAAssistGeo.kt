@file:Suppress("LocalVariableName")

package ca.kotlin.ca.assist

/**
 * CA.Assist · assist-geo 块：坐标参数编辑器 + 目标选择器编辑器。
 *
 * 通过 installCaAssistGeo 覆盖 CA.Assist.editParamPosition / editParamSelector。
 * 两套编辑器之间没有互相调用，只共享 CAAssistCommon.kt 的 helper 和 caaDialogReset。
 */

// ---------------- 坐标参数编辑 ----------------

private fun caaPositionReset(onReset: dynamic, popup: dynamic) {
    try {
        onReset()
        popup.exit()
    } catch (e: dynamic) {
        js("erp")(e)
    }
}

private fun caaPositionOk(
    e: dynamic,
    ret: dynamic,
    rela: dynamic,
    screla: dynamic,
    posp: dynamic,
    callback: dynamic,
    popup: dynamic
) {
    try {
        val r = js("[]")
        e.screla = caaTruthy(js("CA").hasFeature("enableLocalCoord")) && caaTruthy(screla.isChecked())
        var i = 0
        while (i < 3) {
            e.pos[i] = caaParseFloat(ret[i].getText())
            e.rela[i] = rela[i].isChecked()
            if (!caaTruthy(e.screla) && !caaTruthy(e.rela[i]) && !caaIsFinite(e.pos[i])) {
                js("Common").toast(caaAdd(posp[i], "坐标不是数字！"))
                return
            }
            val prefix = if (caaTruthy(e.screla)) "^" else if (caaTruthy(e.rela[i])) "~" else ""
            val value = if (caaIsFinite(e.pos[i])) e.pos[i] else ""
            r.push(caaAdd(prefix, value))
            i++
        }
        callback(caaJoin(r, " "))
        popup.exit()
    } catch (e2: dynamic) {
        js("erp")(e2)
    }
}

private fun caaEditParamPositionUi(
    asApi: dynamic,
    self: dynamic,
    e: dynamic,
    callback: dynamic,
    onReset: dynamic
) {
    val scr = caaNewScrollView()
    js("Common").applyStyle(scr, "message_bg")

    val layout = caaNewTableLayout()
    layout.setPadding(caaDp(15), caaDp(15), caaDp(15), 0)

    val title = caaNewTextView()
    title.setText(caaAdd(caaAdd("编辑“", e.param.name), "”"))
    title.setLayoutParams(caaNewTableLayoutParams(-1, -2))
    title.setPadding(0, 0, 0, caaDp(10))
    js("Common").applyStyle(title, "textview_default", 4)
    layout.addView(title)

    if (!caaTruthy(e.pos)) {
        e.pos = js("[]")
        e.rela = js("[]")
    }

    val ret = js("[]")
    val rela = js("[]")
    val posp = caaArr("X", "Y", "Z")

    var i = 0
    while (i < 3) {
        val row = caaNewTableRow()
        row.setLayoutParams(caaNewTableLayoutParams(-1, -2))
        row.setGravity(js("G.Gravity.CENTER"))

        val label = caaNewTextView()
        label.setText(posp[i])
        label.setPadding(caaDp(10), caaDp(10), caaDp(10), caaDp(10))
        label.setLayoutParams(caaNewTableRowParams2(-1, -2))
        js("Common").applyStyle(label, "textview_default", 2)
        row.addView(label)

        ret[i] = caaNewEditText()
        ret[i].setText(if (caaIsNaN(e.pos[i])) "" else caaString(e.pos[i]))
        ret[i].setSingleLine(true)
        ret[i].setInputType(caaBitOr(
            caaBitOr(
                js("G.InputType.TYPE_CLASS_NUMBER"),
                js("G.InputType.TYPE_NUMBER_FLAG_SIGNED")
            ),
            js("G.InputType.TYPE_NUMBER_FLAG_DECIMAL")
        ))
        ret[i].setLayoutParams(caaNewTableRowParams3(0, -2, 1))
        ret[i].setSelection(ret[i].length())
        js("Common").applyStyle(ret[i], "edittext_default", 2)
        row.addView(ret[i])

        rela[i] = caaNewCheckBox()
        rela[i].setChecked(caaBoolean(e.rela[i]))
        rela[i].setLayoutParams(caaNewTableRowParams2(-2, -2))
        rela[i].getLayoutParams().setMargins(0, 0, caaDp(10), 0)
        // 原实现注释：CheckBox 需重新着色（保留原样）。
        rela[i].setText("~")
        row.addView(rela[i])
        layout.addView(row)
        i++
    }

    val screla = caaNewCheckBox()
    screla.setChecked(false)
    screla.setLayoutParams(caaNewTableLayoutParams(-1, -2))
    screla.getLayoutParams().setMargins(0, 0, 0, caaDp(10))
    screla.setText("使用局部坐标（^左 ^上 ^前）")
    screla.setOnCheckedChangeListener(caaNewCheckedChangeListener({
        _v: dynamic,
        s: dynamic ->
        try {
            var j = 0
            while (j < 3) {
                rela[j].setVisibility(if (caaTruthy(s)) js("G.View.GONE") else js("G.View.VISIBLE"))
                j++
            }
        } catch (e2: dynamic) {
            js("erp")(e2)
        }
        js("undefined")
    }))
    screla.setChecked(caaBoolean(e.screla))
    screla.setVisibility(
        if (caaTruthy(js("CA").hasFeature("enableLocalCoord"))) js("G.View.VISIBLE") else js("G.View.GONE")
    )
    layout.addView(screla)

    var popup: dynamic = js("null")

    if (caaTruthy(onReset)) {
        val reset = caaNewTextView()
        reset.setLayoutParams(caaNewTableLayoutParams(-1, -2))
        reset.setText("重置参数")
        reset.setGravity(js("G.Gravity.CENTER"))
        reset.setPadding(caaDp(10), caaDp(10), caaDp(10), caaDp(15))
        js("Common").applyStyle(reset, "button_critical", 3)
        reset.setOnClickListener(caaNewClickListener({ _v: dynamic ->
            caaPositionReset(onReset, popup)
            js("undefined")
        }))
        layout.addView(reset)
    }

    val exit = caaNewTextView()
    exit.setLayoutParams(caaNewTableLayoutParams(-1, -2))
    exit.setText("确定")
    exit.setGravity(js("G.Gravity.CENTER"))
    exit.setPadding(caaDp(10), caaDp(10), caaDp(10), caaDp(15))
    js("Common").applyStyle(exit, "button_critical", 3)
    exit.setOnClickListener(caaNewClickListener({ _v: dynamic ->
        caaPositionOk(e, ret, rela, screla, posp, callback, popup)
        js("undefined")
    }))
    layout.addView(exit)

    scr.addView(layout)
    popup = js("PopupPage").showDialog("ca.assist.ParamEditor.Position", scr, -1, -2)
}

private fun caaEditParamPosition(
    asApi: dynamic,
    self: dynamic,
    e: dynamic,
    callback: dynamic,
    onReset: dynamic
) {
    js("G").ui({
        try {
            caaEditParamPositionUi(asApi, self, e, callback, onReset)
        } catch (e2: dynamic) {
            js("erp")(e2)
        }
        js("undefined")
    })
}

// ---------------- 选择器参数编辑 ----------------

private fun caaSelectorEditLabel(self: dynamic, e: dynamic, callback: dynamic) {
    var a: dynamic = js("[]")
    val t = e.param.target
    if (caaLooseEq(t, "entity") || caaLooseEq(t, "player")) {
        a.push("@a")
        a.push("@p")
        a.push("@r")
    }
    if (caaLooseEq(t, "entity") || caaLooseEq(t, "nonplayer")) a.push("@e")
    if (caaLooseNe(t, "nonselector")) a.push("@s")
    a = caaMap(a, { item: dynamic ->
        val o = caaObj()
        o.text = item
        o.description = self.selectors[item]
        o
    })
    val custom = caaObj()
    custom.text = "玩家名"
    custom.description = "选择具有指定名称的玩家"
    custom.custom = true
    a.push(custom)

    js("Common").showListChooser(a, { pos: dynamic ->
        if (caaTruthy(a[pos].custom)) {
            val opts = caaObj()
            opts.title = "选择玩家名"
            opts.callback = { s: dynamic ->
                if (caaStartsWith(s, "@")) {
                    // 原实现先提示再 callback("")，保留这个行为。
                    js("Common").toast("玩家名不合法")
                    callback("")
                } else {
                    callback(s)
                }
                js("undefined")
            }
            opts.singleLine = true
            js("Common").showInputDialog(opts)
        } else {
            callback(a[pos].text)
        }
        js("undefined")
    })
    js("undefined")
}

private fun caaSelectorCheckPar(self: dynamic, label: dynamic, list: dynamic) {
    list.setVisibility(
        if (caaIn(label.getText(), self.selectors)) js("G.View.VISIBLE") else js("G.View.GONE")
    )
}

private fun caaSelectorRefresh(self: dynamic, e: dynamic, list: dynamic) {
    val params = caaObj()
    params.delete = { i: dynamic ->
        e.selpar.splice(i, 1)
        caaSelectorRefresh(self, e, list)
        js("undefined")
    }
    list.setAdapter(caaNewRhinoListAdapter(e.selpar, self.adapter, params))
}

private fun caaSelectorAddParam(asApi: dynamic, self: dynamic, e: dynamic, list: dynamic) {
    val a = js("[]")
    val ss = js("CA").IntelliSense.library.selectors
    caaForEach(caaObjectKeys(ss), { key: dynamic ->
        val item = caaObj()
        item.text = ss[key].name
        item.description = key
        item.name = key
        item.par = ss[key]
        item.inverted = false
        a.push(item)
        if (caaTruthy(ss[key].hasInverted)) {
            val inv = caaObj()
            inv.text = caaAdd("(不满足)", ss[key].name)
            inv.description = caaAdd("非", key)
            inv.name = key
            inv.par = ss[key]
            inv.inverted = true
            a.push(inv)
        }
        js("undefined")
    })
    js("Common").showListChooser(a, { pos: dynamic ->
        val p = caaObj()
        p.name = a[pos].name
        p.param = a[pos].par
        p.isInverted = a[pos].inverted
        asApi.editParam(p, { text: dynamic ->
            p.text = text
            e.selpar.push(p)
            caaSelectorRefresh(self, e, list)
            js("undefined")
        })
        js("undefined")
    })
    js("undefined")
}

private fun caaSelectorEditParam(asApi: dynamic, self: dynamic, e: dynamic, i: dynamic, list: dynamic) {
    asApi.editParam(e.selpar[i], { text: dynamic ->
        e.selpar[i].text = text
        caaSelectorRefresh(self, e, list)
        js("undefined")
    })
}

private fun caaSelectorAdapter(
    self: dynamic,
    e: dynamic,
    i: dynamic,
    a: dynamic,
    tag: dynamic
): dynamic {
    val view = caaNewLinearLayout()
    val text = caaNewTextView()
    val del = caaNewTextView()

    view.setLayoutParams(caaNewAbsListViewParams(-1, -2))
    view.setOrientation(js("G.LinearLayout.HORIZONTAL"))
    view.setLayoutParams(caaNewAbsListViewParams(-1, -2))

    text.setLayoutParams(caaNewLinearLayoutParams3(0, -2, 1))
    text.setText(caaAdd(
        caaAdd(
            caaAdd(if (caaTruthy(e.isInverted)) "(不满足)" else "", e.param.name),
            "："
        ),
        e.text
    ))
    text.setSingleLine(true)
    text.setEllipsize(js("G.TextUtils.TruncateAt.END"))
    text.setPadding(caaDp(10), caaDp(10), 0, caaDp(10))
    js("Common").applyStyle(text, "textview_default", 2)
    view.addView(text)

    del.setLayoutParams(caaNewLinearLayoutParams2(-2, -2))
    del.setText("×")
    del.setPadding(caaDp(10), caaDp(10), caaDp(10), caaDp(10))
    js("Common").applyStyle(del, "textview_default", 2)
    del.setOnClickListener(caaNewClickListener({ _v: dynamic ->
        try {
            tag.delete(i)
        } catch (e2: dynamic) {
            js("erp")(e2)
        }
        js("undefined")
    }))
    view.addView(del)
    return view
}

private fun caaSelectorOk(
    e: dynamic,
    self: dynamic,
    label: dynamic,
    list: dynamic,
    callback: dynamic,
    popup: dynamic
) {
    try {
        e.label = caaString(label.getText())
        if (!caaTruthy(e.label)) {
            js("Common").toast("选择器不可为空！")
            return
        }
        val suffix = if (caaIn(e.label, self.selectors) && caaLength(e.selpar) > 0) {
            val parts = caaMap(e.selpar, { item: dynamic ->
                caaAdd(
                    caaAdd(
                        caaAdd(item.name, "="),
                        if (caaTruthy(item.isInverted)) "!" else ""
                    ),
                    item.text
                )
            })
            caaAdd(caaAdd("[", caaJoin(parts, ",")), "]")
        } else {
            ""
        }
        callback(caaAdd(e.label, suffix))
        popup.exit()
    } catch (e2: dynamic) {
        js("erp")(e2)
    }
}

private fun caaEditParamSelectorUi(
    asApi: dynamic,
    self: dynamic,
    e: dynamic,
    callback: dynamic,
    onReset: dynamic
) {
    if (!caaTruthy(self.selectors)) {
        val selectors = caaObj()
        selectors["@a"] = "选择所有玩家"
        selectors["@p"] = "选择距离最近的玩家"
        selectors["@r"] = "选择随机玩家"
        selectors["@e"] = "选择所有实体"
        selectors["@s"] = "选择命令执行者"
        self.selectors = selectors

        self.editLabel = { e2: dynamic, callback2: dynamic ->
            caaSelectorEditLabel(self, e2, callback2)
            js("undefined")
        }
        self.checkPar = { label: dynamic, list: dynamic ->
            caaSelectorCheckPar(self, label, list)
            js("undefined")
        }
        self.refresh = { e2: dynamic, list: dynamic ->
            caaSelectorRefresh(self, e2, list)
            js("undefined")
        }
        self.addParam = { e2: dynamic, list: dynamic ->
            caaSelectorAddParam(asApi, self, e2, list)
            js("undefined")
        }
        self.editParam = { e2: dynamic, i: dynamic, list: dynamic ->
            caaSelectorEditParam(asApi, self, e2, i, list)
            js("undefined")
        }
        self.adapter = { e2: dynamic, i: dynamic, a: dynamic, tag: dynamic ->
            caaSelectorAdapter(self, e2, i, a, tag)
        }
    }

    val layout = caaNewLinearLayout()
    layout.setOrientation(js("G.LinearLayout.VERTICAL"))
    layout.setPadding(caaDp(15), caaDp(15), caaDp(15), 0)
    js("Common").applyStyle(layout, "message_bg")

    val title = caaNewTextView()
    title.setText(caaAdd(caaAdd("编辑“", e.param.name), "”"))
    title.setLayoutParams(caaNewLinearLayoutParams2(-1, -2))
    title.setPadding(0, 0, 0, caaDp(10))
    js("Common").applyStyle(title, "textview_default", 4)
    layout.addView(title)

    if (!caaTruthy(e.selpar)) e.selpar = js("[]")

    val label = caaNewEditText()
    label.setHint("点击以选择")
    label.setSingleLine(true)
    label.setPadding(0, 0, 0, caaDp(10))
    label.setInputType(js("G.InputType.TYPE_NULL"))
    label.setLayoutParams(caaNewLinearLayoutParams2(-1, -2))
    js("Common").applyStyle(label, "edittext_default", 2)

    val list = caaNewListView()
    label.setOnClickListener(caaNewClickListener({ v: dynamic ->
        try {
            self.editLabel(e, { text: dynamic ->
                js("G").ui({
                    try {
                        v.setText(text)
                        self.checkPar(v, list)
                    } catch (e2: dynamic) {
                        js("erp")(e2)
                    }
                    js("undefined")
                })
                js("undefined")
            })
        } catch (e2: dynamic) {
            js("erp")(e2)
        }
        js("undefined")
    }))
    if (caaTruthy(e.label)) {
        label.setText(e.label)
    } else {
        label.post({
            try {
                label.performClick()
            } catch (e2: dynamic) {
                js("erp")(e2)
            }
            js("undefined")
        })
    }
    layout.addView(label)

    val add = caaNewTextView()
    add.setText("+ 添加选择器参数")
    add.setSingleLine(true)
    add.setPadding(caaDp(10), caaDp(10), caaDp(10), caaDp(10))
    add.setLayoutParams(caaNewAbsListViewParams(-1, -2))
    js("Common").applyStyle(add, "textview_default", 2)

    list.setLayoutParams(caaNewLinearLayoutParams3(-1, 0, 1))
    list.addFooterView(add)
    list.setOnItemClickListener(caaNewItemClickListener({
        parent: dynamic,
        view: dynamic,
        pos: dynamic,
        id: dynamic ->
        try {
            if (caaLooseEq(view, add)) {
                self.addParam(e, parent)
            } else {
                self.editParam(e, pos, parent)
            }
        } catch (e2: dynamic) {
            js("erp")(e2)
        }
        js("undefined")
    }))
    layout.addView(list)

    var popup: dynamic = js("null")

    if (caaTruthy(onReset)) {
        val reset = caaNewTextView()
        reset.setLayoutParams(caaNewTableLayoutParams(-1, -2))
        reset.setText("重置参数")
        reset.setGravity(js("G.Gravity.CENTER"))
        reset.setPadding(caaDp(10), caaDp(10), caaDp(10), caaDp(15))
        js("Common").applyStyle(reset, "button_critical", 3)
        reset.setOnClickListener(caaNewClickListener({ _v: dynamic ->
            caaDialogReset(onReset, popup)
            js("undefined")
        }))
        layout.addView(reset)
    }

    val exit = caaNewTextView()
    exit.setLayoutParams(caaNewLinearLayoutParams2(-1, -2))
    exit.setText("确定")
    exit.setGravity(js("G.Gravity.CENTER"))
    exit.setPadding(caaDp(10), caaDp(10), caaDp(10), caaDp(15))
    js("Common").applyStyle(exit, "button_critical", 3)
    exit.setOnClickListener(caaNewClickListener({ _v: dynamic ->
        caaSelectorOk(e, self, label, list, callback, popup)
        js("undefined")
    }))
    layout.addView(exit)

    self.checkPar(label, list)
    self.refresh(e, list)
    popup = js("PopupPage").showDialog("ca.assist.ParamEditor.Selector", layout, -1, -2)
}

private fun caaEditParamSelector(
    asApi: dynamic,
    self: dynamic,
    e: dynamic,
    callback: dynamic,
    onReset: dynamic
) {
    js("G").ui({
        try {
            caaEditParamSelectorUi(asApi, self, e, callback, onReset)
        } catch (e2: dynamic) {
            js("erp")(e2)
        }
        js("undefined")
    })
}

// ---------------- chunk 安装入口 ----------------

/**
 * 把坐标编辑器 / 选择器编辑器挂到给定的 Assist 对象上（主包装配与 chunk install 共用）。幂等。
 */
internal fun installCaAssistGeoOn(a: dynamic) {
    a.editParamPosition = caaSelf3Js { self: dynamic, e: dynamic, callback: dynamic, onReset: dynamic ->
        caaEditParamPosition(a, self, e, callback, onReset)
        js("undefined")
    }
    a.editParamSelector = caaSelf3Js { self: dynamic, e: dynamic, callback: dynamic, onReset: dynamic ->
        caaEditParamSelector(a, self, e, callback, onReset)
        js("undefined")
    }
}

/** assist-geo chunk 的安装入口：把本块方法挂到 ca.Assist 上（要求 assist-core 已建立）。 */
fun installCaAssistGeo(ca: dynamic) {
    val assist = ca.Assist
    // 防御：assist-core 缺失（或宿主没装 CA.kt 的启动占位）时静默跳过。
    // 启动链正常时 Assist 一定存在；这里只保证缺块不会把 manifest 里的后续块带崩。
    if (!caaTruthy(assist)) return
    installCaAssistGeoOn(assist)
}
