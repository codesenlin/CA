@file:Suppress("LocalVariableName")

package ca.kotlin.ca.settings

/**
 * settings-fcs-custom：FCS 样式代码栏 + 自定义短语编辑（方案 F 块，原 L2093–2481）。
 * 该块覆盖 showFCS / hideFCS / showCustomExpression / showCustomExpEdit。
 */

// ---------------- FCS（样式代码栏） ----------------

private fun casShowFCS(api: dynamic, self: dynamic, v: dynamic) {
    js("G").ui({
        try {
            var i: Int
            var j: Int
            if (!casTruthy(self.prompt)) {
                val data = casArray(
                    casArray("§", "§l§§l", "§m§§m", "§n§§n", "§o§§o", "§§k", "§§r"),
                    casArray("§0§§0", "§1§§1", "§2§§2", "§3§§3", "§4§§4", "§5§§5", "§6§§6", "§7§§7"),
                    casArray("§8§§8", "§9§§9", "§a§§a", "§b§§b", "§c§§c", "§d§§d", "§e§§e", "§f§§f")
                )
                val frcolor = js("G.Color").WHITE
                val bgcolor = js("G.Color").BLACK

                self.setVisible = { visible: dynamic ->
                    if (casTruthy(visible)) {
                        self.scr.setVisibility(js("G.View").VISIBLE)
                        self.hide.setVisibility(js("G.View").GONE)
                    } else {
                        self.scr.setVisibility(js("G.View").GONE)
                        self.hide.setVisibility(js("G.View").VISIBLE)
                    }
                    js("undefined")
                }

                self.frame = casNewFrameLayout()
                self.frame.setLayoutParams(casNewFrameParams3(-1, -2, js("G.Gravity").BOTTOM))

                self.hide = casNewTextView()
                self.hide.setText("..")
                self.hide.setTextColor(frcolor)
                self.hide.setTextSize(js("Common").theme.textsize[2])
                self.hide.setGravity(js("G.Gravity").CENTER)
                self.hide.setTypeface(casOr(js("G.Typeface").MONOSPACE, js("G.Typeface").DEFAULT))
                self.hide.setPadding(casDp(10), casDp(10), casDp(10), casDp(10))
                self.hide.setBackgroundColor(js("Common").setAlpha(bgcolor, 0xC0))
                self.hide.setLayoutParams(casNewFrameParams3(-2, -2, js("G.Gravity").RIGHT))
                self.hide.setOnClickListener(casNewClickListener({ _view: dynamic ->
                    try {
                        self.setVisible(true)
                    } catch (e: dynamic) {
                        js("erp")(e)
                    }
                    js("undefined")
                }))
                self.hide.setOnLongClickListener(casNewLongClickListener({ _view: dynamic ->
                    var result: dynamic = js("undefined")
                    try {
                        api.showCustomExpression()
                        result = true
                    } catch (e: dynamic) {
                        js("erp")(e)
                    }
                    result
                }))
                self.frame.addView(self.hide)

                self.scr = casNewScrollView()
                self.scr.setBackgroundColor(js("Common").setAlpha(bgcolor, 0xC0))
                self.scr.setLayoutParams(casNewFrameParams2(-1, -2))

                self.line = casNewLinearLayout()
                self.line.setLayoutParams(casNewFrameParams2(-1, -2))
                self.line.setOrientation(js("G.LinearLayout").VERTICAL)

                self.prompt = casNewTextView()
                val lp1 = casNewLinearParams2(-1, -2)
                self.prompt.setLayoutParams(lp1)
                self.prompt.setTextColor(frcolor)
                self.prompt.setSingleLine(true)
                self.prompt.setEllipsize(js("G.TextUtils.TruncateAt").START)
                self.prompt.setTextSize(js("Common").theme.textsize[2])
                self.prompt.setPadding(casDp(20), casDp(10), casDp(10), casDp(10))
                self.prompt.setTypeface(casOr(js("G.Typeface").MONOSPACE, js("G.Typeface").DEFAULT))
                self.prompt.setOnClickListener(casNewClickListener({ _view: dynamic ->
                    try {
                        self.setVisible(false)
                    } catch (e: dynamic) {
                        js("erp")(e)
                    }
                    js("undefined")
                }))
                self.line.addView(self.prompt)

                val lp2 = casNewLinearParams3(0, -2, 1)
                val onclick = casNewClickListener({ view: dynamic ->
                    try {
                        // 拆块说明：这里原来是 view.getText().toString()，会引入 Kotlin
                        // stdlib 的 Any?.toString（chunk 局部导出名 toString，与共享 stdlib
                        // 里同名的 Char.toString 冲突，索引重映射无法对齐）。getText() 是
                        // CharSequence，String(v) 与其 toString() 等价。
                        js("Common").replaceSelection(api.cmd.getText(), casString(view.getText()))
                    } catch (e: dynamic) {
                        js("erp")(e)
                    }
                    js("undefined")
                })

                self.tableline = js("[]")
                self.tableview = js("[]")
                i = 0
                while (i < casLength(data)) {
                    val l = casNewLinearLayout()
                    self.tableline.push(l)
                    l.setOrientation(js("G.LinearLayout").HORIZONTAL)
                    self.tableview.push(js("[]"))
                    j = 0
                    while (j < casLength(data[i])) {
                        val b = casNewTextView()
                        self.tableview[i].push(b)
                        b.setTextColor(frcolor)
                        b.setTextSize(js("Common").theme.textsize[2])
                        b.setGravity(js("G.Gravity").CENTER)
                        b.setTypeface(casOr(js("G.Typeface").MONOSPACE, js("G.Typeface").DEFAULT))
                        b.setPadding(casDp(5), casDp(10), casDp(5), casDp(10))
                        b.setText(js("FCString").parseFC(data[i][j]))
                        b.setOnClickListener(onclick)
                        l.addView(b, lp2)
                        j++
                    }
                    self.line.addView(l, lp1)
                    i++
                }
                val more = casNewTextView()
                self.tableview[0].push(more)
                more.setTextColor(frcolor)
                more.setTextSize(js("Common").theme.textsize[2])
                more.setGravity(js("G.Gravity").CENTER)
                more.setTypeface(casOr(js("G.Typeface").MONOSPACE, js("G.Typeface").DEFAULT))
                more.setPadding(0, casDp(10), 0, casDp(10))
                more.setText("..")
                more.setOnClickListener(casNewClickListener({ _view: dynamic ->
                    try {
                        api.showCustomExpression()
                    } catch (e: dynamic) {
                        js("erp")(e)
                    }
                    js("undefined")
                }))
                self.tableline[0].addView(more, lp2)

                self.exit = casNewTextView()
                self.exit.setLayoutParams(casNewLinearParams2(-1, -2))
                self.exit.setText("关闭")
                self.exit.setTextSize(js("Common").theme.textsize[2])
                self.exit.setGravity(js("G.Gravity").CENTER)
                self.exit.setTextColor(frcolor)
                self.exit.setPadding(casDp(10), casDp(10), casDp(10), casDp(20))
                self.exit.setOnClickListener(casNewClickListener({ _view: dynamic ->
                    try {
                        api.hideFCS()
                    } catch (e: dynamic) {
                        js("erp")(e)
                    }
                    js("undefined")
                }))
                self.line.addView(self.exit)

                self.scr.addView(self.line)
                self.frame.addView(self.scr)

                js("PWM").registerResetFlag(api, "fcs")
                js("PWM").registerResetFlag(self, "prompt")
            }
            if (casTruthy(v)) self.prompt.setText(js("FCString").parseFC(v))
            // hideFCS 是 G.ui 异步的（post 出去后这里还在同步执行），
            // 直接 addView 会撞 "child already has a parent"，所以旧窗口要同步摘掉
            if (casTruthy(api.fcs)) {
                try {
                    api.con.removeView(api.fcs)
                } catch (e: dynamic) {
                }
                api.fcs = js("null")
            }
            api.fcs = self.frame
            self.setVisible(true)
            api.con.addView(api.fcs)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun casHideFCS(api: dynamic) {
    js("G").ui({
        try {
            if (!casTruthy(api.fcs)) {
                js("undefined")
            } else {
                api.con.removeView(api.fcs)
                api.fcs = js("null")
            }
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

// ---------------- 自定义短语 ----------------

private fun casShowCustomExpression(api: dynamic) {
    val edit = casObj()
    edit.text = "(编辑自定义短语)"
    edit.custom = true
    val a = api.PluginExpression.concat(api.settings.customExpression, edit)
    js("Common").showListChooser(a, { i: dynamic ->
        if (casTruthy(a[i])) {
            if (casTruthy(a[i].get)) {
                val r = a[i].get()
                if (casTruthy(r)) {
                    js("Common").replaceSelection(api.cmd.getText(), js("Common").toString(r))
                }
            } else if (casTruthy(a[i].custom)) {
                api.showCustomExpEdit()
            } else {
                js("Common").replaceSelection(
                    api.cmd.getText(),
                    js("Common").toString(casOr(a[i].text, a[i]))
                )
            }
        }
        js("undefined")
    })
}

private fun casShowCustomExpEdit(api: dynamic, self: dynamic, callback: dynamic) {
    js("G").ui({
        try {
            if (!casTruthy(self.linear)) casBuildCustomExpEdit(api, self)
            self.refresh()
            self.callback = callback
            self.popup.enter()
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun casBuildCustomExpEdit(api: dynamic, self: dynamic) {
    self.adapter = js("null")
    self.refresh = {
        if (casLength(api.settings.customExpression) == 0) {
            self.adapter = js("null")
            self.list.setAdapter(js("EmptyAdapter"))
        } else {
            if (casTruthy(self.adapter)) {
                self.adapter.notifyChange()
            } else {
                val a = casNewSimpleListAdapter(api.settings.customExpression, self.vmaker, self.vbinder)
                self.list.setAdapter(a)
                self.adapter = casSimpleGetController(a)
            }
        }
        js("undefined")
    }
    self.vmaker = { holder: dynamic ->
        val layout = casNewLinearLayout()
        val text = casNewTextView()
        holder.text = text
        val del = casNewTextView()
        layout.setGravity(js("G.Gravity").CENTER)
        layout.setLayoutParams(casNewAbsParams(-1, -2))
        layout.setOrientation(js("G.LinearLayout").HORIZONTAL)
        text.setPadding(casDp(15), casDp(15), casDp(15), casDp(15))
        text.setLayoutParams(casNewLinearParams3(0, -2, 1.0))
        text.setMaxLines(2)
        text.setEllipsize(js("G.TextUtils.TruncateAt").END)
        js("Common").applyStyle(text, "textview_default", 3)
        layout.addView(text)
        del.setText("×")
        del.setPadding(casDp(15), casDp(15), casDp(15), casDp(15))
        del.setLayoutParams(casNewLinearParams2(-2, -2))
        js("Common").applyStyle(del, "textview_default", 2)
        del.setOnClickListener(casNewClickListener({ _v: dynamic ->
            try {
                api.settings.customExpression.splice(holder.pos, 1)
                self.refresh()
            } catch (e: dynamic) {
                js("erp")(e)
            }
            js("undefined")
        }))
        layout.addView(del)
        layout
    }
    self.vbinder = { holder: dynamic, e: dynamic, _i: dynamic ->
        holder.text.setText(e)
        js("undefined")
    }

    self.linear = casNewLinearLayout()
    self.linear.setOrientation(js("G.LinearLayout").VERTICAL)
    js("Common").applyStyle(self.linear, "container_default")
    self.header = casNewLinearLayout()
    self.header.setOrientation(js("G.LinearLayout").HORIZONTAL)
    self.header.setLayoutParams(casNewLinearParams2(-1, -2))
    js("Common").applyStyle(self.header, "bar_float")
    self.back = casNewTextView()
    self.back.setText("< 返回")
    self.back.setGravity(js("G.Gravity").CENTER)
    self.back.setPadding(casDp(15), 0, casDp(15), 0)
    self.back.setLayoutParams(casNewLinearParams2(-2, -1))
    js("Common").applyStyle(self.back, "button_highlight", 2)
    self.back.setOnClickListener(casNewClickListener({ _v: dynamic ->
        var result: dynamic = js("undefined")
        try {
            self.popup.exit()
            result = true
        } catch (e: dynamic) {
            js("erp")(e)
        }
        result
    }))
    self.header.addView(self.back)
    self.title = casNewTextView()
    self.title.setText("自定义短语")
    self.title.setPadding(0, casDp(10), casDp(15), casDp(10))
    self.title.setLayoutParams(casNewLinearParams3(-2, -2, 1))
    js("Common").applyStyle(self.title, "textview_default", 4)
    self.header.addView(self.title)
    self.add = casNewTextView()
    self.add.setLayoutParams(casNewLinearParams2(-2, -1))
    self.add.setText("添加")
    self.add.setGravity(js("G.Gravity").CENTER)
    self.add.setPadding(casDp(10), casDp(10), casDp(10), casDp(10))
    js("Common").applyStyle(self.add, "button_highlight", 2)
    self.add.setOnClickListener(casNewClickListener({ _v: dynamic ->
        try {
            val input = casObj()
            input.title = "添加自定义短语"
            input.callback = { s: dynamic ->
                if (!casTruthy(s)) {
                    js("Common").toast("短语不能为空")
                } else if (casGe(api.settings.customExpression.indexOf(s), 0)) {
                    js("Common").toast(casAdd(casAdd("自定义短语“", s), "”已存在"))
                } else {
                    api.settings.customExpression.push(s)
                    self.refresh()
                }
                js("undefined")
            }
            input.singleLine = true
            js("Common").showInputDialog(input)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    }))
    self.header.addView(self.add)
    self.linear.addView(self.header)

    self.list = casNewListView()
    self.list.setOnItemClickListener(casNewItemClickListener({ _parent: dynamic, _view: dynamic, pos: dynamic, _id: dynamic ->
        try {
            val input = casObj()
            input.title = "编辑自定义短语"
            input.callback = { s: dynamic ->
                val i = api.settings.customExpression.indexOf(s)
                if (!casTruthy(s)) {
                    api.settings.customExpression.splice(pos, 1)
                    self.refresh()
                } else if (casGe(i, 0) && casLooseNe(i, pos)) {
                    js("Common").toast(casAdd(casAdd("自定义短语“", s), "”已存在"))
                } else if (casLt(i, 0)) {
                    api.settings.customExpression[pos] = s
                    self.refresh()
                }
                js("undefined")
            }
            input.singleLine = true
            input.defaultValue = api.settings.customExpression[pos]
            js("Common").showInputDialog(input)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    }))
    self.linear.addView(self.list)

    self.popup = casNewPopupPage(self.linear, "ca.CustomExpEdit")
    self.popup.on("exit", {
        if (casTruthy(self.callback)) self.callback()
        js("undefined")
    })

    js("PWM").registerResetFlag(self, "linear")
}

// ---------------- 安装（API 覆盖） ----------------

fun installCaSettingsFcsCustom(api: dynamic) {
    api.showFCS = casSelf1Js { self: dynamic, v: dynamic ->
        casShowFCS(api, self, v)
    }
    api.hideFCS = casVoid0Js {
        casHideFCS(api)
    }
    api.showCustomExpression = casVoid0Js {
        casShowCustomExpression(api)
    }
    api.showCustomExpEdit = casSelf1Js { self: dynamic, callback: dynamic ->
        casShowCustomExpEdit(api, self, callback)
    }
}
