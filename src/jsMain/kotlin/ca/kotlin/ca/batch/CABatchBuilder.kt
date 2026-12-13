@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

internal fun cbBatchCreateImageSpan(
    self: dynamic,
    bgcolor: dynamic,
    frcolor: dynamic,
    fontsize: dynamic,
    text: dynamic
): dynamic {
    val margin = cbMul(2, js("G").dp)
    val padding = cbMul(4, js("G").dp)
    val offset = cbAdd(margin, padding)
    val pt = cbNewPaint()
    var size: dynamic = cbMul(fontsize, js("G").sp)
    pt.setAntiAlias(true)
    pt.setTextSize(size)
    pt.setTypeface(cbOr(js("G.Typeface.MONOSPACE"), js("G.Typeface.DEFAULT")))
    val fb = cbNewRect()
    val fm = pt.getFontMetrics()
    size = cbSub(size, cbDiv(cbMul(2, offset), cbSub(fm.descent, fm.ascent)))
    pt.setTextSize(size)
    pt.getFontMetrics(fm)
    pt.getTextBounds(text, 0, cbLength(text), fb)
    fb.top = fm.ascent
    fb.bottom = fm.descent
    val bmp = js("G.Bitmap").createBitmap(
        cbAdd(fb.width(), cbMul(2, offset)),
        cbAdd(fb.height(), cbMul(2, offset)),
        js("G.Bitmap.Config.ARGB_8888")
    )
    val cv = cbNewCanvas(bmp)
    val ox = cbNeg(fb.left)
    val oy = cbNeg(fb.top)
    js("IntColor").Paint.setColor(pt, bgcolor)
    fb.inset(cbNeg(padding), cbNeg(padding))
    fb.offsetTo(margin, margin)
    cv.drawRect(fb, pt)
    js("IntColor").Paint.setColor(pt, frcolor)
    cv.drawText(text, cbAdd(offset, ox), cbAdd(offset, oy), pt)
    self.bmpcache.push(bmp)
    return cbNewImageSpan(js("ctx"), bmp, 0) // 0 = ALIGN_BOTTOM
}

internal fun cbBatchReplaceVariable(self: dynamic, old: dynamic, replacement: dynamic, notify: dynamic) {
    var p = self.variables.indexOf(old)
    val buffer = self.edit.getText()
    val oldSpan = old.span
    if (cbGe(p, 0)) {
        self.variables[p] = replacement
    } else {
        self.variables.push(replacement)
    }
    p = buffer.getSpanStart(oldSpan)
    if (cbGe(p, 0)) {
        buffer.replace(p, buffer.getSpanEnd(oldSpan), self.buildSpan(replacement))
        // 与被替换区域重合的 span 会被保留，在被替换区域内的 span 会被移除
        buffer.removeSpan(oldSpan)
    } else {
        js("Common").replaceSelection(buffer, self.buildSpan(replacement))
    }
    if (cbTruthy(notify)) self.clickSpan(replacement.span)
}

internal fun cbBatchDeleteVariable(self: dynamic, o: dynamic, notify: dynamic) {
    var p = self.variables.indexOf(o)
    val buffer = self.edit.getText()
    if (cbGe(p, 0)) self.variables.splice(p, 1)
    p = buffer.getSpanStart(o.span)
    if (cbGe(p, 0)) {
        buffer.delete(p, buffer.getSpanEnd(o.span))
        // 与被删除区域重合的 span 会被保留，在被删除区域内的 span 会被移除
        buffer.removeSpan(o.span)
    }
    if (cbTruthy(notify)) self.endSpanEdit()
}

internal fun cbBatchPasteVariable(api: dynamic, self: dynamic): dynamic {
    val e = self.clipboard
    if (!cbTruthy(e)) return js("undefined")
    val type = api.BatchPattern[e.type]
    val o = cbObj()
    o.label = e.label
    o.type = e.type
    o.data = type.parse(e.dataStr).data
    return o
}

internal fun cbBatchBuildSpan(api: dynamic, self: dynamic, o: dynamic): dynamic {
    val ss = cbNewSpannableString(
        cbAdd(cbAdd(cbAdd(cbAdd(cbDollarBrace, o.label), ":"), o.type), "}")
    )
    val span = self.createImageSpan(
        js("Common").theme.highlightcolor,
        js("Common").theme.bgcolor,
        js("Common").theme.textsize[3],
        o.label
    )
    ss.setSpan(span, 0, ss.length(), js("G.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE"))
    o.span = span
    return ss
}

internal fun cbBatchGetVariables(self: dynamic): dynamic {
    val template = self.edit.getText()
    val spans = template.getSpans(0, template.length(), js("G.ImageSpan"))
    val variables = cbArray()
    var i = 0
    while (i < cbLength(spans)) {
        val e = self.findVariableBySpan(spans[i])
        if (cbTruthy(e)) {
            e.start = template.getSpanStart(spans[i])
            e.end = template.getSpanEnd(spans[i])
            variables.push(e)
        }
        i++
    }
    cbSort(variables, { a: dynamic, b: dynamic -> cbSub(a.start, b.start) })
    return variables
}

internal fun cbBatchFlatten(api: dynamic, self: dynamic): dynamic {
    val template = cbString(self.edit.getText())
    val vars = self.getVariables()
    val r = cbArray()
    var pos: dynamic = 0
    var i = 0
    while (i < cbLength(vars)) {
        r.push(cbReplaceDollar(cbSlice(template, pos, vars[i].start)))
        r.push(cbDollarBrace)
        r.push(js("ISegment").writeLenientString(vars[i].label, self.labelOption))
        r.push(":")
        r.push(js("ISegment").writeLenientString(vars[i].type, self.typeOption))
        r.push(api.BatchPattern[vars[i].type].stringify(vars[i].data))
        r.push("}")
        pos = vars[i].end
        i++
    }
    r.push(cbReplaceDollar(cbSlice(template, pos, template.length)))
    return cbJoin(r, "")
}

internal fun cbBatchConcatStrBundle(target: dynamic, string: dynamic): dynamic {
    if (!cbTruthy(cbLength(target))) target.push("")
    var str: dynamic = string
    if (!cbIsArray(str)) str = cbArray(str)
    val dstLen = cbLength(target)
    val strLen = cbLength(str)
    if (cbGt(strLen, 1)) {
        cbSetLength(target, cbMul(cbLength(target), strLen))
        var i: dynamic = cbSub(dstLen, 1)
        while (cbGe(i, 0)) {
            var j: dynamic = 0
            while (cbLt(j, strLen)) {
                target[cbAdd(cbMul(i, strLen), j)] = target[i]
                j = cbAdd(j, 1)
            }
            i = cbSub(i, 1)
        }
    }
    var i: dynamic = 0
    while (cbLt(i, dstLen)) {
        var j: dynamic = 0
        while (cbLt(j, strLen)) {
            val idx = cbAdd(cbMul(i, strLen), j)
            target[idx] = cbAdd(target[idx], str[j])
            j = cbAdd(j, 1)
        }
        i = cbAdd(i, 1)
    }
    return target
}

internal fun cbBatchBundleStrings(arrayIn: dynamic): dynamic {
    var array = arrayIn
    val msp = cbArray()
    val r = cbArray()
    var i = 0

    // 大批量导出：所有片段都是字符串/字符串数组时交给 QuickJS worker；
    // 含 map/syncmap/expr 函数时保留原 JS 路径。
    if (cbTruthy(cbHasQuickAccel()) && cbTruthy(js("QuickAccel").available)) {
        var estimate: dynamic = 1
        var serializable = true
        i = 0
        while (i < cbLength(array)) {
            val q = array[i]
            if (cbLooseEq(cbTypeof(q), "function")) {
                serializable = false
                break
            }
            if (cbTruthy(q) && cbLooseEq(cbTypeof(q), "object") && !cbIsArray(q)) {
                if (cbLooseEq(q.type, "map") && cbLooseEq(cbTypeof(q.index), "number")) {
                    i++
                    continue
                }
                if (cbLooseEq(q.type, "syncmap") && cbIsArray(q.arr) &&
                    cbLooseEq(cbTypeof(q.target), "number")
                ) {
                    i++
                    continue
                }
                serializable = false
                break
            }
            if (cbIsArray(q)) {
                estimate = cbMul(estimate, cbLength(q))
                if (cbGt(estimate, 2000)) break
            }
            i++
        }
        if (serializable && cbGt(estimate, 2000)) {
            val quick = js("QuickAccel").bundleStrings(array)
            if (cbTruthy(quick)) return quick
        }
    }

    i = 0
    while (i < cbLength(array)) {
        if (cbIsFunction(array[i])) array[i] = array[i]() // 懒计算
        if (cbIsArray(array[i])) msp.push(i) // 记录所有的片段位置
        i++
    }
    if (cbLength(msp) == 0) { // 处理片段数量为零的情况
        if (cbLength(array) == 0) array = cbArray("")
        array[0] = cbArray(array[0]) // 将 array[0] 转换为片段，便于处理
        msp.push(0)
    }
    val msi = cbNewArray(cbLength(msp)) // 每个片段的当前子片段索引
    val msn = cbNewArray(cbLength(msp)) // 每个片段的总子片段数
    i = 0
    while (i < cbLength(msp)) {
        msi[i] = 0
        msn[i] = cbLength(array[msp[i]])
        i++
    }
    while (cbLt(msi[0], msn[0])) {
        val cur = cbArraySlice(array) // 当前静态片段列表
        i = 0
        while (i < cbLength(msp)) {
            cur[msp[i]] = cur[msp[i]][msi[i]]
            i++
        } // 将每个片段替换为当前子片段
        i = 0
        while (i < cbLength(cur)) {
            if (cbLooseEq(cbTypeof(cur[i]), "object")) { // 处理特殊子片段
                when {
                    cbLooseEq(cur[i].type, "map") -> {
                        // 当前子片段的内容取决于当前静态子片段内容
                        cur[i] = cur[i].map(cur)
                    }
                    cbLooseEq(cur[i].type, "syncmap") -> {
                        // 当前子片段的内容取决于当前 target 指定的子片段内容、索引及子片段总数
                        val t = cur[i].target
                        val t2 = cbIndexOf(msp, t, 0)
                        cur[i] = cur[i].map(cur[t], msi[t2], msn[t2])
                    }
                    cbLooseEq(cur[i].type, "expr") -> {
                        // 当前子片段的内容为表达式计算的结果
                        cur[i] = cur[i].expr(i, cur, array, cbLength(r), msp, msi, msn)
                    }
                }
            }
            i++
        }
        r.push(cbJoin(cur, "")) // 生成当前静态片段文本并保存
        msi[cbLength(msi) - 1] = cbAdd(msi[cbLength(msi) - 1], 1) // 递增索引
        var j = cbLength(msi) - 1
        while (j > 0) {
            if (cbGe(msi[j], msn[j])) {
                msi[j] = 0
                msi[j - 1] = cbAdd(msi[j - 1], 1)
            } else {
                break
            }
            j--
        } // 处理索引进位
    }
    return r
}

internal fun cbBatchExport(api: dynamic, self: dynamic): dynamic {
    val template = cbString(self.edit.getText())
    val vars = self.getVariables()
    val lineData = cbArray()
    val globalData = cbObj()
    val varsController = self.varsController.create(vars, lineData, globalData)
    val r = cbArray()
    var pos: dynamic = 0
    var i = 0
    while (i < cbLength(vars)) {
        r.push(cbSlice(template, pos, vars[i].start))
        r.push(api.BatchPattern[vars[i].type].export(vars[i].data, varsController))
        pos = vars[i].end
        i++
    }
    r.push(cbSlice(template, pos, template.length))
    return self.bundleStrings(r)
}

internal fun cbBatchGetLink(self: dynamic, xIn: dynamic, yIn: dynamic): dynamic {
    val widget = self.edit
    val buffer = self.edit.getText()
    var x: dynamic = xIn
    var y: dynamic = yIn
    x = cbSub(x, widget.getTotalPaddingLeft())
    y = cbSub(y, widget.getTotalPaddingTop())
    x = cbAdd(x, widget.getScrollX())
    y = cbAdd(y, widget.getScrollY())
    val layout = widget.getLayout()
    val line = layout.getLineForVertical(y)
    val off = layout.getOffsetForHorizontal(line, x)
    val links = buffer.getSpans(off, off, js("G.ImageSpan"))
    return if (cbLt(x, layout.getLineMax(line)) && cbLength(links) != 0) {
        links[0]
    } else {
        js("null")
    }
}

internal fun cbBatchEditTouch(
    self: dynamic,
    v: dynamic,
    e: dynamic,
    touchSlop: dynamic,
    longPressTimeout: dynamic
): dynamic {
    try {
        val x = e.getX()
        val y = e.getY()
        when {
            cbLooseEq(e.getAction(), e.ACTION_MOVE) -> {
                if (cbTruthy(self.lcStead)) {
                    if (cbLt(cbAdd(cbAbs(cbSub(x, self.lcLX)), cbAbs(cbSub(y, self.lcLY))), touchSlop)) {
                        return false
                    }
                    self.lcStead = false
                    self.lcReady = false
                }
            }
            cbLooseEq(e.getAction(), e.ACTION_DOWN) -> {
                self.lcLX = x
                self.lcLY = y
                self.lcStead = true
                self.lcFinish = false
                val link = self.getLink(x, y)
                self.lcTarget = link
                if (cbTruthy(link)) {
                    self.selectLink(link)
                    self.lcReady = true
                    v.postDelayed(self.longClick, longPressTimeout)
                    return true
                }
            }
            cbLooseEq(e.getAction(), e.ACTION_UP) -> {
                if (cbTruthy(self.lcStead) && !cbTruthy(self.lcFinish)) {
                    if (cbTruthy(self.lcTarget)) {
                        self.clickSpan(self.lcTarget)
                    } else {
                        self.endSpanEdit()
                    }
                }
                // 原实现 ACTION_UP 没有 break，会继续落入 ACTION_CANCEL 的收尾逻辑。
                self.lcReady = false
                v.removeCallbacks(self.longClick)
            }
            cbLooseEq(e.getAction(), e.ACTION_CANCEL) -> {
                self.lcReady = false
                v.removeCallbacks(self.longClick)
            }
        }
        return false
    } catch (e: dynamic) {
        js("erp")(e)
        return true
    }
}

// ---------------- BatchPattern ----------------

// ---------------- showBatchBuilder ----------------

internal fun cbShowBatchBuilder(api: dynamic, self: dynamic, text: dynamic, reset: dynamic) {
    js("G").ui({
        try {
            if (!cbTruthy(self.linear)) cbInitBatchBuilder(api, self)
            self.popup.enter()
            if (cbTruthy(reset) || !cbTruthy(self.edit.length())) self.init(cbOr(text, ""))
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

internal fun cbInitBatchBuilder(api: dynamic, self: dynamic) {
    val vcfg = js("G.ViewConfiguration").get(js("ctx"))
    val longPressTimeout = vcfg.getLongPressTimeout()
    val touchSlop = vcfg.getScaledTouchSlop()

    self.variables = cbArray()
    self.clipboard = js("null")
    self.bmpcache = cbArray()
    self.labelOption = cbObj()
    self.labelOption.endChars = ":"
    self.labelOption.skipChars = ":"
    self.typeOption = cbObj()
    self.typeOption.endChars = "(}"
    self.typeOption.skipChars = "(}"

    val spanEdit = cbArray()
    val editItem = cbObj()
    editItem.text = "编辑"
    editItem.onclick = { _v: dynamic, tag: dynamic ->
        self.clickVariable(tag.variable)
        js("undefined")
    }
    spanEdit.push(editItem)

    val copyItem = cbObj()
    copyItem.text = "复制"
    copyItem.onclick = { _v: dynamic, tag: dynamic ->
        self.copyVariable(tag.variable)
        js("undefined")
    }
    spanEdit.push(copyItem)

    val cutItem = cbObj()
    cutItem.text = "剪切"
    cutItem.onclick = { _v: dynamic, tag: dynamic ->
        self.copyVariable(tag.variable)
        self.deleteVariable(tag.variable, true)
        js("undefined")
    }
    spanEdit.push(cutItem)

    val renameItem = cbObj()
    renameItem.text = "重命名"
    renameItem.onclick = { _v: dynamic, tag: dynamic ->
        val input = cbObj()
        input.title = "重命名"
        input.callback = { s: dynamic ->
            cbBatchRename(api, self, tag, s)
            js("undefined")
        }
        input.singleLine = true
        input.defaultValue = tag.variable.label
        js("Common").showInputDialog(input)
        js("undefined")
    }
    spanEdit.push(renameItem)

    val replaceItem = cbObj()
    replaceItem.text = "替换"
    replaceItem.onclick = { _v: dynamic, tag: dynamic ->
        self.makeVariable({ variable: dynamic ->
            self.replaceVariable(tag.variable, variable, true)
            js("undefined")
        })
        js("undefined")
    }
    spanEdit.push(replaceItem)

    val resetItem = cbObj()
    resetItem.text = "重置"
    resetItem.onclick = { _v: dynamic, tag: dynamic ->
        self.replaceVariable(
            tag.variable,
            self.createVariable(tag.variable.label, tag.variable.type),
            true
        )
        js("undefined")
    }
    spanEdit.push(resetItem)

    val deleteItem = cbObj()
    deleteItem.text = "删除"
    deleteItem.onclick = { _v: dynamic, tag: dynamic ->
        self.deleteVariable(tag.variable, true)
        js("undefined")
    }
    spanEdit.push(deleteItem)
    self.spanEdit = spanEdit

    self.init = { s: dynamic ->
        self.variables.length = 0
        self.edit.setText("")
        self.clearBmpCache()
        self.edit.setText(self.unflatten(s))
        self.edit.setSelection(self.edit.length())
        self.setContent(self.getDefaultContent())
        js("undefined")
    }
    self.setContent = { v: dynamic ->
        if (cbLooseNe(self.container.getChildAt(0), v)) {
            self.container.removeAllViews()
            self.container.addView(v, cbNewFrameParams2(-1, -1))
        }
        js("undefined")
    }
    self.clearBmpCache = {
        var i = cbLength(self.bmpcache) - 1
        while (i >= 0) {
            val e = self.bmpcache[i]
            if (cbTruthy(e)) e.recycle()
            i--
        }
        self.bmpcache.length = 0
        js("undefined")
    }
    self.unflatten = { str: dynamic -> cbBatchUnflatten(api, self, str) }
    self.makeVariable = { callback: dynamic -> cbBatchMakeVariable(api, self, callback) }
    self.chooseVariable = { callback: dynamic ->
        val a = cbMap(self.getVariables(), { e: dynamic ->
            val type = api.BatchPattern[e.type]
            val o = cbObj()
            o.text = cbAdd(cbAdd(e.label, " : "), type.name)
            o.data = e
            o
        })
        js("Common").showListChooser(a, { pos: dynamic ->
            callback(a[pos].data)
            js("undefined")
        }, true)
        js("undefined")
    }
    self.clickVariable = { variable: dynamic ->
        if (cbTruthy(variable.data.onClick)) variable.data.onClick()
        if (cbTruthy(variable.data.layout)) {
            self.setContent(variable.data.layout)
        } else {
            self.setContent(self.getDefaultContent())
        }
        js("undefined")
    }
    self.showVariableMenu = { variable: dynamic ->
        val tag = cbObj()
        tag.variable = variable
        js("Common").showOperateDialog(self.spanEdit, tag)
        js("undefined")
    }
    self.createImageSpan = { bgcolor: dynamic, frcolor: dynamic, fontsize: dynamic, text: dynamic ->
        cbBatchCreateImageSpan(self, bgcolor, frcolor, fontsize, text)
    }
    self.createVariable = { label: dynamic, type: dynamic ->
        val o = cbObj()
        o.label = label
        o.type = type
        o.data = api.BatchPattern[type].create()
        o
    }
    self.insertVariable = { o: dynamic, notify: dynamic ->
        self.variables.push(o)
        js("Common").replaceSelection(self.edit.getText(), self.buildSpan(o))
        if (cbTruthy(notify)) self.clickSpan(o.span)
        js("undefined")
    }
    self.replaceVariable = { old: dynamic, replacement: dynamic, notify: dynamic ->
        cbBatchReplaceVariable(self, old, replacement, notify)
    }
    self.deleteVariable = { o: dynamic, notify: dynamic ->
        cbBatchDeleteVariable(self, o, notify)
    }
    self.copyVariable = { variable: dynamic ->
        val type = api.BatchPattern[variable.type]
        self.clipboard = cbObj()
        self.clipboard.label = variable.label
        self.clipboard.type = variable.type
        self.clipboard.dataStr = type.stringify(variable.data)
        js("undefined")
    }
    self.pasteVariable = { cbBatchPasteVariable(api, self) }
    self.buildSpan = { o: dynamic -> cbBatchBuildSpan(api, self, o) }
    self.findVariableBySpan = { span: dynamic ->
        var i = 0
        var found: dynamic = js("null")
        while (i < cbLength(self.variables)) {
            val e = self.variables[i]
            if (cbLooseEq(e.span, span)) {
                found = e
                break
            }
            i++
        }
        found
    }
    self.findVariableByLabel = { label: dynamic, inline: dynamic ->
        val text = self.edit.getText()
        var i = 0
        var found: dynamic = js("null")
        while (i < cbLength(self.variables)) {
            val e = self.variables[i]
            if (cbLooseEq(e.label, label) && (!cbTruthy(inline) || cbGe(text.getSpanStart(e.span), 0))) {
                found = e
                break
            }
            i++
        }
        found
    }
    self.generateName = { prefix: dynamic, suffix: dynamic, notInline: dynamic ->
        var i: dynamic = 1
        while (cbTruthy(self.findVariableByLabel(cbAdd(cbAdd(prefix, i), suffix), !cbTruthy(notInline)))) {
            i = cbAdd(i, 1)
        }
        cbAdd(cbAdd(prefix, i), suffix)
    }
    self.endSpanEdit = {
        self.setContent(self.getDefaultContent())
        js("undefined")
    }
    self.getVariables = { cbBatchGetVariables(self) }
    self.flatten = { cbBatchFlatten(api, self) }
    self.concatStrBundle = { target: dynamic, string: dynamic ->
        cbBatchConcatStrBundle(target, string)
    }
    self.bundleStrings = { array: dynamic -> cbBatchBundleStrings(array) }
    self.export = { cbBatchExport(api, self) }

    val varsController = cbObj()
    varsController.create = cbThis3Js { ctl: dynamic, a: dynamic, b: dynamic, c: dynamic ->
        val o = cbObjectCreate(ctl)
        o.vars = a
        o.lineData = b
        o.globalData = c
        o
    }
    varsController.getBundleIndexByLabel = cbThis1Js { ctl: dynamic, label: dynamic ->
        var i = 0
        var r: dynamic = -1
        while (i < cbLength(ctl.vars)) {
            if (cbLooseEq(ctl.vars[i].label, label)) {
                r = cbAdd(cbMul(i, 2), 1)
                break
            }
            i++
        }
        r
    }
    varsController.getLabelByData = cbThis1Js { ctl: dynamic, data: dynamic ->
        var i = 0
        var r: dynamic = js("null")
        while (i < cbLength(ctl.vars)) {
            if (cbStrictEq(ctl.vars[i].data, data)) {
                r = ctl.vars[i].label
                break
            }
            i++
        }
        r
    }
    varsController.getLineData = cbThis2Js { ctl: dynamic, spec: dynamic, index: dynamic ->
        val t = ctl.lineData[index]
        if (cbTruthy(t)) {
            if (!cbTruthy(t[spec])) t[spec] = cbObj()
            t[spec]
        } else {
            val n = cbObj()
            ctl.lineData[index] = n
            n[spec] = cbObj()
            n[spec]
        }
    }
    varsController.getGlobalData = cbThis1Js { ctl: dynamic, spec: dynamic ->
        if (!cbTruthy(ctl.globalData[spec])) ctl.globalData[spec] = cbObj()
        ctl.globalData[spec]
    }
    self.varsController = varsController

    self.clickSpan = { span: dynamic ->
        val e = self.findVariableBySpan(span)
        if (cbTruthy(e)) self.clickVariable(e)
        js("undefined")
    }
    self.longClick = cbNewRunnable({
        try {
            if (cbTruthy(self.lcReady) && !cbTruthy(self.lcFinish)) {
                if (cbTruthy(self.lcTarget)) {
                    val variable = self.findVariableBySpan(self.lcTarget)
                    if (cbTruthy(variable)) self.showVariableMenu(variable)
                }
                self.lcFinish = true
            }
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
    self.getLink = { x: dynamic, y: dynamic -> cbBatchGetLink(self, x, y) }
    self.selectLink = { link: dynamic ->
        val buffer = self.edit.getText()
        js("G.Selection").setSelection(
            buffer,
            buffer.getSpanStart(link),
            buffer.getSpanEnd(link)
        )
        js("undefined")
    }
    self.menuVMaker = { holder: dynamic ->
        val view = cbNewTextView()
        view.setPadding(cbDp(15), cbDp(15), cbDp(15), cbDp(15))
        view.setLayoutParams(cbNewAbsParams(-1, -2))
        js("Common").applyStyle(view, "textview_default", 3)
        holder.text = view
        view
    }
    self.menuVBinder = { holder: dynamic, e: dynamic ->
        holder.text.setText(e.text)
        js("undefined")
    }
    self.buildMenuView = { arr: dynamic ->
        val list = cbNewListView()
        list.setAdapter(cbNewSimpleListAdapter(arr, self.menuVMaker, self.menuVBinder))
        list.setOnItemClickListener(cbNewItemClickListener({ parent: dynamic, _view: dynamic, pos: dynamic, _id: dynamic ->
            try {
                parent.getItemAtPosition(pos).onclick()
            } catch (e: dynamic) {
                js("erp")(e)
            }
            js("undefined")
        }))
        list
    }
    // 默认内容菜单由 batch-core 块提供（builder 块 64 KiB 硬线放不下），
    // 缺块时退回空菜单；正常加载顺序下 batch-core 先于本块。
    self.getDefaultContent = {
        val f: dynamic = api.__batchDefaultContent
        if (cbTruthy(f)) f(api, self) else self.buildMenuView(cbArray())
    }
    self.addExp = {
        if (cbGt(cbLength(self.getVariables()), 0)) js("UserManager").enqueueExp("createTemplate")
        js("undefined")
    }

    self.linear = cbNewLinearLayout()
    self.linear.setOrientation(js("G.LinearLayout.VERTICAL"))
    js("Common").applyStyle(self.linear, "container_default")
    self.header = cbNewLinearLayout()
    self.header.setOrientation(js("G.LinearLayout.HORIZONTAL"))
    self.header.setPadding(cbDp(5), 0, 0, 0)
    self.header.setLayoutParams(cbNewLinearParams2(-1, -2))
    js("Common").applyStyle(self.header, "bar_float")
    self.edit = cbNewEditText()
    self.edit.setSingleLine(true)
    self.edit.setLayoutParams(cbNewLinearParams3(0, -2, 1.0))
    self.edit.setImeOptions(js("G.EditorInfo.IME_FLAG_NO_FULLSCREEN"))
    self.edit.setTypeface(cbOr(js("G.Typeface.MONOSPACE"), js("G.Typeface.DEFAULT")))
    js("Common").applyStyle(self.edit, "edittext_default", 3)
    self.edit.setOnTouchListener(cbNewTouchListener({ v: dynamic, e: dynamic ->
        cbBatchEditTouch(self, v, e, touchSlop, longPressTimeout)
    }))
    self.header.addView(self.edit)

    self.exit = cbNewTextView()
    self.exit.setText("×")
    self.exit.setGravity(js("G.Gravity.CENTER"))
    self.exit.setPadding(cbDp(10), 0, cbDp(10), 0)
    self.exit.setLayoutParams(cbNewLinearParams2(-2, -1))
    js("Common").applyStyle(self.exit, "button_critical", 3)
    self.exit.setOnClickListener(cbNewClickListener({ _v: dynamic ->
        try {
            self.popup.exit()
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    }))
    self.header.addView(self.exit)
    self.linear.addView(self.header)

    self.cscr = cbNewScrollView()
    self.cscr.setFillViewport(true)
    self.cscr.setLayoutParams(cbNewLinearParams2(-1, -1))
    self.container = cbNewFrameLayout()
    self.container.setLayoutParams(cbNewLinearParams2(-1, -1))
    self.cscr.addView(self.container)
    self.linear.addView(self.cscr)

    self.popup = cbNewPopupPage(self.linear, "ca.BatchBuilder")
    js("PWM").registerResetFlag(self, "linear")
}

internal fun cbBatchRename(api: dynamic, self: dynamic, tag: dynamic, s: dynamic) {
    if (!cbTruthy(s)) {
        js("Common").toast("名称不能为空")
        return
    }
    if (cbTruthy(self.findVariableByLabel(s, true))) {
        js("Common").toast("名称已存在")
        return
    }
    tag.variable.label = s
    self.replaceVariable(tag.variable, tag.variable, true)
}

internal fun cbBatchUnflatten(api: dynamic, self: dynamic, str: dynamic): dynamic {
    val r = cbNewSpannableStringBuilder()
    val error = cbArray()
    val stream = cbObj()
    stream.cur = 0
    stream.str = str
    var posStart: dynamic = cbIndexOf(str, cbDollarBrace, stream.cur)
    while (cbGe(posStart, 0)) {
        r.append(cbReplaceDollarSpace(cbSlice(str, stream.cur, posStart)))
        try {
            var cur: dynamic = cbObj()
            stream.cur = cbAdd(posStart, 2)
            cur.label = js("ISegment").readLenientString(stream, self.labelOption)
            if (cbTruthy(js("ISegment").isStringEOS(stream))) cbThrow("找不到变量类型")
            cur.type = js("ISegment").readLenientString(stream, self.typeOption)
            if (cbTruthy(js("ISegment").isStringEOS(stream))) cbThrow("找不到变量结束符")
            if (cbLength(cur.label) == 0) cbThrow("变量名称不能为空")
            if (cbTruthy(self.findVariableByLabel(cur.label, false))) {
                cur.label = self.generateName(cbAdd(cur.label, " ("), ")", true)
            }
            if (!cbIn(cur.type, api.BatchPattern)) cbThrow(cbAdd("不存在的变量类型：", cur.type))
            stream.cur = cbSub(stream.cur, 1)
            val endChar = js("ISegment").peekStreamStr(stream)
            if (cbLooseEq(endChar, "(")) {
                val match = api.BatchPattern[cur.type].parse(js("ISegment").peekStreamAll(stream))
                if (!cbTruthy(match)) cbThrow("变量参数格式错误")
                stream.cur = cbAdd(stream.cur, match.length)
                cur.data = match.data
            } else if (cbLooseEq(endChar, "}")) {
                cur = self.createVariable(cur.label, cur.type)
            }
            if (cbLooseNe(js("ISegment").readStreamStr(stream), "}")) cbThrow("找不到变量结束符")
            r.append(self.buildSpan(cur))
            self.variables.push(cur)
        } catch (e: dynamic) {
            error.push(cbAdd(cbAdd(e, "(位置："), cbAdd(posStart, ")")))
            r.append(cbDollarBrace)
            stream.cur = cbAdd(posStart, 2)
        }
        posStart = cbIndexOf(str, cbDollarBrace, stream.cur)
    }
    r.append(cbReplaceDollarSpace(js("ISegment").readStreamAll(stream)))
    if (cbGt(cbLength(error), 0)) js("Common").showTextDialog(cbJoin(error, "\n"))
    return r
}

internal fun cbBatchMakeVariable(api: dynamic, self: dynamic, callback: dynamic) {
    val r = cbArray()
    val first = cbObj()
    first.text = "副本"
    first.description = "创建已有标签的副本"
    first.copy = true
    r.push(first)
    val a = api.BatchPattern
    if (cbTruthy(self.clipboard)) {
        val pasteItem = cbObj()
        pasteItem.text = "剪切板"
        pasteItem.description = cbAdd(
            cbAdd(self.clipboard.label, " : "),
            a[self.clipboard.type].name
        )
        pasteItem.paste = true
        r.push(pasteItem)
    }
    cbForIn(a, { i: dynamic ->
        val item = cbObj()
        item.text = a[i].name
        item.description = a[i].description
        item.obj = a[i]
        item.id = i
        r.push(item)
    })
    js("Common").showListChooser(r, { pos: dynamic ->
        cbBatchMakeVariableChoose(api, self, r, callback, pos)
        js("undefined")
    }, true)
}

internal fun cbBatchMakeVariableChoose(
    api: dynamic,
    self: dynamic,
    r: dynamic,
    callback: dynamic,
    pos: dynamic
) {
    var e = r[pos]
    if (cbTruthy(e.copy)) {
        self.chooseVariable({ o: dynamic ->
            val type = api.BatchPattern[o.type]
            val v = cbObj()
            v.label = self.generateName(type.name, "")
            v.type = o.type
            v.data = if (cbTruthy(type.clone)) {
                type.clone(o.data)
            } else {
                type.parse(type.stringify(o.data)).data
            }
            callback(v)
            js("undefined")
        })
        return
    }
    if (cbTruthy(e.paste)) {
        e = self.pasteVariable()
        if (cbTruthy(self.findVariableByLabel(e.label, true))) {
            e.label = self.generateName(cbAdd(e.label, "("), ")")
        }
        callback(e)
        return
    }
    callback(self.createVariable(self.generateName(e.text, ""), e.id))
}

// ---------------- 安装 ----------------

/**
 * batch-builder lazy chunk 的安装入口：只接管 showBatchBuilder。
 * 依赖 api.BatchPattern（batch-pattern 块负责），缺块时 init 阶段会退化为空类型表。
 */
fun installCaBatchBuilder(api: dynamic) {
    api.showBatchBuilder = cbMakeSelf2Js { self: dynamic, text: dynamic, reset: dynamic ->
        cbShowBatchBuilder(api, self, text, reset)
        js("undefined")
    }
}
