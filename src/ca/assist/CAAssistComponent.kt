@file:Suppress("LocalVariableName")

package ca.kotlin.ca.assist

/**
 * CA.Assist · assist-component 块：NBT/JSON 组件参数编辑器（继承链展开、参数增删改、重置）。
 *
 * 通过 installCaAssistComponent 覆盖 CA.Assist.editComponent。
 * 原实现里 caaSelectorReset 已上提到 CAAssistCommon.kt（caaDialogReset），行为一致。
 */

// ---------------- 组件参数编辑 ----------------

private fun caaComponentExtendComponent(self: dynamic, c: dynamic): dynamic {
    if (!caaTruthy(c)) return js("null")
    if (caaInstanceOf(c, js("Object"))) {
        val o = if (caaTruthy(c["extends"])) {
            caaComponentExtendComponent(self, c["extends"])
        } else {
            caaObj()
        }
        caaForIn(c, { i: dynamic ->
            o[i] = c[i]
            js("undefined")
        })
        return o
    }
    return caaComponentExtendComponent(self, js("CA").IntelliSense.library.json[c])
}

private fun caaComponentGetJSON(e: dynamic): dynamic {
    val p = e.param.type
    if (caaLooseEq(p, "nbt") || caaLooseEq(p, "json")) return e.jsonData
    if (caaLooseEq(p, "int") || caaLooseEq(p, "uint") || caaLooseEq(p, "float")) {
        return caaNumber(e.text)
    }
    return e.text
}

private fun caaComponentRefresh(self: dynamic, e: dynamic, adpt: dynamic) {
    adpt.notifyChange()
}

private fun caaComponentAddParam(asApi: dynamic, self: dynamic, e: dynamic, adpt: dynamic) {
    val a = js("[]")
    val cs = e.current_component
    if (caaLooseEq(cs.type, "object")) {
        caaForIn(cs.children, { i: dynamic ->
            val c = self.extendComponent(cs.children[i])
            val o = caaObj()
            o.text = c.name
            o.description = caaOr(c.description, i)
            o.data = c
            o.id = i
            a.push(o)
            js("undefined")
        })
    } else if (caaLooseEq(cs.type, "array")) {
        val c = self.extendComponent(cs.children)
        val o = caaObj()
        o.text = caaOr(c.name, "元素")
        o.description = c.description
        o.data = c
        a.push(o)
    }

    js("Common").showListChooser(a, { pos: dynamic ->
        val p = caaObj()
        p["_id"] = a[pos].id
        p.param = a[pos].data
        if (caaLooseEq(p.param.type, "object") || caaLooseEq(p.param.type, "array")) {
            val comp = caaObj()
            comp.type = "json"
            comp.name = a[pos].text
            comp.component = p.param
            p.param = comp
        }
        asApi.editParam(p, { text: dynamic ->
            p.text = text
            p.jsonData = self.getJSON(p)
            e.components.push(p)
            self.refresh(e, adpt)
            js("undefined")
        })
        js("undefined")
    }, true)
    js("undefined")
}

private fun caaComponentEditParam(
    asApi: dynamic,
    self: dynamic,
    e: dynamic,
    i: dynamic,
    adpt: dynamic
) {
    asApi.editParam(e.components[i], { text: dynamic ->
        val p = e.components[i]
        p.text = text
        p.jsonData = self.getJSON(p)
        self.refresh(e, adpt)
        js("undefined")
    })
}

private fun caaComponentVmaker(self: dynamic, holder: dynamic, params: dynamic): dynamic {
    val view = caaNewLinearLayout()
    val text = caaNewTextView()
    val del = caaNewTextView()
    holder.text = text

    view.setLayoutParams(caaNewAbsListViewParams(-1, -2))
    view.setOrientation(js("G.LinearLayout.HORIZONTAL"))
    view.setLayoutParams(caaNewAbsListViewParams(-1, -2))

    text.setLayoutParams(caaNewLinearLayoutParams3(0, -2, 1))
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
            params.delete(holder.pos)
        } catch (e2: dynamic) {
            js("erp")(e2)
        }
        js("undefined")
    }))
    view.addView(del)
    return view
}

private fun caaComponentVbinder(holder: dynamic, e: dynamic, i: dynamic, a: dynamic) {
    val prefix = if (caaTruthy(e._id)) caaAdd(e.param.name, "：") else ""
    holder.text.setText(caaAdd(prefix, e.text))
}

private fun caaComponentOk(e: dynamic, callback: dynamic, popup: dynamic) {
    try {
        var o: dynamic = js("undefined")
        if (caaLooseEq(e.current_component.type, "object")) {
            o = caaObj()
            caaForIn(e.components, { i: dynamic ->
                o[e.components[i]._id] = e.components[i].jsonData
                js("undefined")
            })
        } else if (caaLooseEq(e.current_component.type, "array")) {
            o = js("[]")
            caaForIn(e.components, { i: dynamic ->
                o.push(e.components[i].jsonData)
                js("undefined")
            })
        }
        e.jsonData = o
        callback(caaJsonStringify(o))
        popup.exit()
    } catch (e2: dynamic) {
        js("erp")(e2)
    }
}

private fun caaEditComponentUi(
    asApi: dynamic,
    self: dynamic,
    e: dynamic,
    callback: dynamic,
    onReset: dynamic
) {
    // 原实现的守卫是 self.selectors，但本函数从不设置它，所以每次进来都会重建内部函数。
    if (!caaTruthy(self.selectors)) {
        self.refresh = { e2: dynamic, adpt2: dynamic ->
            caaComponentRefresh(self, e2, adpt2)
            js("undefined")
        }
        self.addParam = { e2: dynamic, adpt2: dynamic ->
            caaComponentAddParam(asApi, self, e2, adpt2)
            js("undefined")
        }
        self.editParam = { e2: dynamic, i: dynamic, adpt2: dynamic ->
            caaComponentEditParam(asApi, self, e2, i, adpt2)
            js("undefined")
        }
        self.extendComponent = { c: dynamic ->
            caaComponentExtendComponent(self, c)
        }
        self.getJSON = { e2: dynamic -> caaComponentGetJSON(e2) }
        self.vmaker = { holder: dynamic, params: dynamic ->
            caaComponentVmaker(self, holder, params)
        }
        self.vbinder = { holder: dynamic, e2: dynamic, i: dynamic, a: dynamic ->
            caaComponentVbinder(holder, e2, i, a)
            js("undefined")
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

    val add = caaNewTextView()
    add.setText("+ 添加组件")
    add.setSingleLine(true)
    add.setPadding(caaDp(10), caaDp(10), caaDp(10), caaDp(10))
    add.setLayoutParams(caaNewAbsListViewParams(-1, -2))
    js("Common").applyStyle(add, "button_default", 2)

    val list = caaNewListView()
    list.setLayoutParams(caaNewLinearLayoutParams3(-1, 0, 1))
    list.addFooterView(add)

    var adpt: dynamic = js("null")
    var popup: dynamic = js("null")

    list.setOnItemClickListener(caaNewItemClickListener({
        parent: dynamic,
        view: dynamic,
        pos: dynamic,
        id: dynamic ->
        try {
            if (caaLooseEq(view, add)) {
                self.addParam(e, adpt)
            } else {
                self.editParam(e, pos, adpt)
            }
        } catch (e2: dynamic) {
            js("erp")(e2)
        }
        js("undefined")
    }))
    layout.addView(list)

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
        caaComponentOk(e, callback, popup)
        js("undefined")
    }))
    layout.addView(exit)

    if (!caaTruthy(e.components)) e.components = js("[]")
    val params = caaObj()
    params.delete = { i: dynamic ->
        e.components.splice(i, 1)
        self.refresh(e, adpt)
        js("undefined")
    }
    adpt = caaNewSimpleListAdapter(e.components, self.vmaker, self.vbinder, params)
    list.setAdapter(adpt)
    e.current_component = self.extendComponent(e.param.component)
    adpt = js("SimpleListAdapter").getController(adpt)
    self.refresh(e, adpt)
    popup = js("PopupPage").showDialog("ca.assist.ParamEditor.Component", layout, -1, -2)
}

private fun caaEditComponent(
    asApi: dynamic,
    self: dynamic,
    e: dynamic,
    callback: dynamic,
    onReset: dynamic
) {
    js("G").ui({
        try {
            caaEditComponentUi(asApi, self, e, callback, onReset)
        } catch (e2: dynamic) {
            js("erp")(e2)
        }
        js("undefined")
    })
}

// ---------------- chunk 安装入口 ----------------

/**
 * 把组件编辑器挂到给定的 Assist 对象上（主包装配与 chunk install 共用）。幂等。
 */
internal fun installCaAssistComponentOn(a: dynamic) {
    a.editComponent = caaSelf3Js { self: dynamic, e: dynamic, callback: dynamic, onReset: dynamic ->
        caaEditComponent(a, self, e, callback, onReset)
        js("undefined")
    }
}

/** assist-component chunk 的安装入口：把本块方法挂到 ca.Assist 上（要求 assist-core 已建立）。 */
fun installCaAssistComponent(ca: dynamic) {
    val assist = ca.Assist
    // 防御：assist-core 缺失（或宿主没装 CA.kt 的启动占位）时静默跳过。
    // 启动链正常时 Assist 一定存在；这里只保证缺块不会把 manifest 里的后续块带崩。
    if (!caaTruthy(assist)) return
    installCaAssistComponentOn(assist)
}
