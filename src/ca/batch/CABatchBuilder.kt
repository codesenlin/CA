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

// ---------------- BatchPattern ----------------
