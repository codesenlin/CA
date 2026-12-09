@file:Suppress("LocalVariableName")

package ca.kotlin.ca.assist

/**
 * CA.Assist · assist-core 块：命令面板的 show / hide / 刷新 / 列表适配 / 参数类型分派 / 枚举编辑。
 *
 * 被 buildCaAssistModule（CAAssistApi.kt）引用。参数分派器 caaEditParam 用
 * `asApi.editParamXxx` 在**运行时**查表，所以 dialog / geo / component 三块可以后装，
 * 不需要改这里的调用点（方案 §6.2）。
 */

// ---------------- show / hide ----------------

private fun caaShowItemClick(
    asApi: dynamic,
    self: dynamic,
    parent: dynamic,
    view: dynamic,
    pos: dynamic,
    id: dynamic
) {
    try {
        if (caaLooseEq(pos, 0)) {
            self.choosePattern()
            return
        }
        val e = parent.getItemAtPosition(pos)
        asApi.editParam(
            e,
            { t: dynamic ->
                js("G").ui({
                    try {
                        e.text = caaString(t)
                        e._text.setText(e.text)
                        asApi.refreshCommand()
                    } catch (e2: dynamic) {
                        js("erp")(e2)
                    }
                    js("undefined")
                })
                js("undefined")
            },
            {
                asApi.params[pos - 1] = caaParamObj(e.param)
                self.adpt.replace(asApi.params[pos - 1], pos - 1)
                asApi.refreshCommand()
                js("undefined")
            }
        )
    } catch (e: dynamic) {
        js("erp")(e)
    }
}

private fun caaShowRefresh(asApi: dynamic, self: dynamic) {
    var pp: dynamic = js("null")
    var arr: dynamic = js("null")
    var adpt: dynamic = js("null")
    var help: dynamic = js("null")

    if (caaTruthy(asApi.command)) {
        pp = caaNewSpannableStringBuilder(asApi.formatPattern(asApi.command, asApi.pattern))
        pp.append("\n")
        js("appendSSB")(
            pp,
            asApi.getPatternDescription(asApi.command, asApi.pattern),
            caaNewForegroundColorSpan(js("Common").theme.promptcolor)
        )
        val base = if (caaTruthy(asApi.pattern)) {
            js("CA").IntelliSense.library.commands[asApi.command].patterns[asApi.pattern].params
        } else {
            js("[]")
        }
        arr = caaOr(base, js("[]"))
        arr = caaMap(arr, { item: dynamic, _i: dynamic -> caaParamObj(item) })
    } else {
        pp = "选择命令……"
        arr = js("[]")
    }

    self.head.setText(pp)
    // 原实现先把完整数组赋给 CA.Assist.params，再 filter 出列表；filter 结果不回写。
    asApi.params = arr
    val filtered = caaFilter(asApi.params, { item: dynamic ->
        if (caaLooseEq(item.param.type, "plain")) {
            item.text = item.param.name
            false
        } else {
            true
        }
    })
    adpt = caaNewRhinoListAdapter(filtered, asApi.paramAdapter, self)
    self.list.setAdapter(adpt)
    self.adpt = js("RhinoListAdapter").getController(adpt)

    try {
        help = if (caaTruthy(asApi.command)) {
            js("CA").IntelliSense.library.commands[asApi.command].help
        } else {
            js("CA").IntelliSense.library.help.command
        }
        caaNewURL(help)
        js("CA").showAssist.postHelp(0, help)
    } catch (e: dynamic) {
        js("CA").showAssist.postHelp(1, caaOr(help, "暂时没有帮助，以后会加上的啦"))
    }

    asApi.refreshCommand()
    js("undefined")
}

internal fun caaShow(asApi: dynamic, self: dynamic) {
    js("G").ui({
        try {
            if (!caaTruthy(self.head)) {
                self.init = {
                    asApi.command = js("null")
                    asApi.pattern = js("null")
                    self.refresh()
                    self.choosePattern(true)
                    js("undefined")
                }
                self.refresh = { caaShowRefresh(asApi, self) }
                self.choosePattern = { optional: dynamic ->
                    asApi.chooseCommand({ cmd: dynamic ->
                        asApi.choosePatterns(
                            cmd,
                            { pattern: dynamic ->
                                asApi.command = cmd
                                asApi.pattern = pattern
                                self.refresh()
                                js("undefined")
                            },
                            optional
                        )
                        js("undefined")
                    }, optional)
                    js("undefined")
                }

                self.head = caaNewTextView()
                self.head.setLayoutParams(caaNewAbsListViewParams(-1, -2))
                self.head.setPadding(caaDp(20), caaDp(10), caaDp(20), caaDp(10))
                self.head.setTypeface(caaOr(js("G").Typeface.MONOSPACE, js("G").Typeface.DEFAULT))
                self.head.setLineSpacing(10, 1)
                js("Common").applyStyle(self.head, "textview_default", 2)

                self.list = caaNewListView()
                self.list.setOnItemClickListener(caaNewItemClickListener({
                    parent: dynamic,
                    view: dynamic,
                    pos: dynamic,
                    id: dynamic ->
                    caaShowItemClick(asApi, self, parent, view, pos, id)
                    js("undefined")
                }))
                self.list.addHeaderView(self.head)
                self.list.setLayoutParams(caaNewFrameLayoutParams(-1, -1))
                js("CA").showAssist.initContent(self.list)
                js("PWM").registerResetFlag(asApi, "ui")
                js("PWM").registerResetFlag(self, "head")
            }

            self.init()
            if (!caaTruthy(asApi.ui)) {
                asApi.ui = self.list
                js("CA").showAssist.con.addView(asApi.ui)
            }
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

internal fun caaHide(asApi: dynamic) {
    js("G").ui({
        try {
            if (caaTruthy(asApi.ui)) {
                js("CA").showAssist.con.removeView(asApi.ui)
                asApi.ui = js("null")
            }
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

// ---------------- 列表项 / 命令刷新 ----------------

internal fun caaParamAdapter(asApi: dynamic, e: dynamic, i: dynamic, a: dynamic): dynamic {
    val p = e.param
    val hl = caaNewLinearLayout()
    hl.setOrientation(js("G.LinearLayout.HORIZONTAL"))
    hl.setLayoutParams(caaNewAbsListViewParams(-1, -2))
    hl.setPadding(caaDp(20), caaDp(10), caaDp(20), caaDp(10))

    val vl = caaNewLinearLayout()
    vl.setOrientation(js("G.LinearLayout.VERTICAL"))
    vl.setLayoutParams(caaNewLinearLayoutParams3(-2, -2, 1.0))
    vl.getLayoutParams().gravity = js("G.Gravity.CENTER")

    val name = caaNewTextView()
    name.setText(caaAdd(
        caaString(p.name),
        if (caaTruthy(p.optional) || caaTruthy(p.canIgnore) || caaTruthy(p.chainOptional)) " (可选)" else ""
    ))
    name.setLayoutParams(caaNewLinearLayoutParams2(-1, -2))
    js("Common").applyStyle(name, "textview_default", 3)
    vl.addView(name)

    val desp = caaNewTextView()
    desp.setText(
        if (caaTruthy(p.description)) caaString(p.description) else asApi.getParamType(p)
    )
    desp.setSingleLine(true)
    desp.setEllipsize(js("G.TextUtils.TruncateAt.END"))
    desp.setLayoutParams(caaNewLinearLayoutParams2(-1, -2))
    js("Common").applyStyle(desp, "textview_prompt", 1)
    vl.addView(desp)
    hl.addView(vl)

    e._text = caaNewTextView()
    e._text.setText("点击以编辑")
    e._text.setPadding(caaDp(10), caaDp(10), caaDp(10), caaDp(10))
    e._text.setMaxEms(10)
    e._text.setSingleLine(true)
    e._text.setEllipsize(js("G.TextUtils.TruncateAt.END"))
    e._text.setLayoutParams(caaNewLinearLayoutParams3(-2, -2, 0))
    e._text.getLayoutParams().gravity = js("G.Gravity.CENTER")
    js("Common").applyStyle(e._text, "textview_prompt", 2)
    hl.addView(e._text)
    return hl
}

internal fun caaRefreshCommand(asApi: dynamic) {
    if (caaTruthy(asApi.command)) {
        val r = caaArr(caaAdd("/", asApi.command))
        val p = asApi.params
        var i = 0
        while (i < caaLength(p)) {
            if (!caaTruthy(p[i].text)) break
            r.push(p[i].text)
            i++
        }
        js("CA").cmd.setText(caaJoin(r, " "))
    } else {
        js("CA").cmd.setText("/")
    }
}

// ---------------- 参数类型分派 ----------------

internal fun caaEditParam(asApi: dynamic, e: dynamic, callback: dynamic, onReset: dynamic) {
    val type = e.param.type
    if (caaLooseEq(type, "plain")) {
        val edit = caaObj()
        edit.text = e.param.name
        edit.onclick = {
            callback(e.param.name)
            js("undefined")
        }
        val reset = caaObj()
        reset.text = "重置参数"
        reset.onclick = {
            onReset()
            js("undefined")
        }
        reset.hidden = { !caaTruthy(onReset) }
        js("Common").showOperateDialog(caaArr(edit, reset))
    } else if (caaLooseEq(type, "enum")) {
        asApi.editParamEnum(e, callback, onReset)
    } else if (caaLooseEq(type, "nbt") || caaLooseEq(type, "json")) {
        asApi.editParamJSON(e, callback, onReset)
    } else if (caaLooseEq(type, "position")) {
        asApi.editParamPosition(e, callback, onReset)
    } else if (caaLooseEq(type, "selector")) {
        asApi.editParamSelector(e, callback, onReset)
    } else {
        asApi.editParamDialog(e, callback, onReset)
    }
}

internal fun caaEditParamEnum(asApi: dynamic, e: dynamic, callback: dynamic, onReset: dynamic) {
    val t = if (caaInstanceOf(e.param.list, js("Object"))) {
        e.param.list
    } else {
        js("CA").IntelliSense.library.enums[e.param.list]
    }
    val arr = js("[]")
    if (caaTruthy(onReset)) {
        val reset = caaObj()
        reset.text = "重置参数"
        reset.reset = true
        arr.push(reset)
    }
    if (caaIsArray(t)) {
        caaForIn(t, { i: dynamic ->
            arr.push(t[i])
            js("undefined")
        })
    } else {
        caaForIn(t, { i: dynamic ->
            if (caaTruthy(t[i])) {
                val o = caaObj()
                o.text = i
                o.description = t[i]
                arr.push(o)
            } else {
                arr.push(i)
            }
            js("undefined")
        })
    }
    js("Common").showListChooser(arr, { pos: dynamic ->
        val item = arr[pos]
        if (caaTruthy(item.reset)) {
            onReset()
        } else if (caaInstanceOf(item, js("Object"))) {
            callback(item.text)
        } else {
            callback(item)
        }
        js("undefined")
    })
    js("undefined")
}
