@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

internal fun cbPatternOptions(
    endChars: dynamic,
    skipChars: dynamic,
    splitChar: dynamic,
    splitChars: dynamic
): dynamic {
    val o = cbObj()
    o.endChars = endChars
    o.skipChars = skipChars
    o.splitChar = splitChar
    o.splitChars = splitChars
    return o
}

internal fun cbPatternOptions2(skipChars: dynamic, endChars: dynamic): dynamic {
    val o = cbObj()
    o.skipChars = skipChars
    o.endChars = endChars
    return o
}

internal fun cbPatternMapFunc(thisObj: dynamic, e: dynamic, i: dynamic, n: dynamic): dynamic {
    return if (cbLt(i, cbLength(thisObj.arr))) thisObj.arr[i] else "{下标超出}"
}

internal fun cbPatternCreateParse(
    p: dynamic,
    s: dynamic,
    makeData: dynamic
): dynamic {
    val o = cbObj()
    o.str = cbSliceFrom(s, 1)
    o.cur = 0
    val r = js("ISegment").readLenientStringArray(o, p.options)
    val res = cbObj()
    res.length = cbAdd(o.cur, 1)
    res.data = p.buildLayout(makeData(r))
    return res
}

internal fun cbBuildPatternList(api: dynamic): dynamic {
    val p = cbObj()
    p.name = "列表"
    p.description = "包含了一系列参数的列表"
    p.options = cbPatternOptions(")", "|)", "|", "|")
    p.create = {
        val o = cbObj()
        o.list = cbArray()
        p.buildLayout(o)
    }
    p.parse = { s: dynamic ->
        cbPatternCreateParse(p, s, { r: dynamic ->
            val d = cbObj()
            d.list = r
            d
        })
    }
    p.stringify = { o: dynamic ->
        p.update(o)
        cbAdd(cbAdd("(", js("ISegment").writeLenientStringArray(o.list, p.options)), ")")
    }
    p.export = { o: dynamic ->
        p.update(o)
        o.list
    }
    p.buildLayout = { o: dynamic ->
        val opts = cbObj()
        opts.text = cbJoin(o.list, "\n")
        opts.hint = "每一行为列表的一个条目"
        opts.padding = cbArray(cbDp(10), cbDp(10), cbDp(10), cbDp(10))
        opts.gravity = js("L").Gravity("left|top")
        opts.imeOptions = js("L").EditorInfo("IME_FLAG_NO_FULLSCREEN")
        opts.style = "edittext_default"
        opts.fontSize = 3
        val edittext = js("L").EditText(opts)
        o.edittext = edittext
        o.layout = edittext
        o
    }
    p.update = { o: dynamic ->
        o.list = cbSplit(o.edittext.getText(), "\n")
        js("undefined")
    }
    return p
}

internal fun cbBuildPatternSyncList(api: dynamic): dynamic {
    val p = cbObj()
    p.name = "同步列表"
    p.description = "与某个变量同步的列表"
    p.options = cbPatternOptions(")", "|)", "|", "|")
    p.create = {
        val o = cbObj()
        o.syncLabel = ""
        o.list = cbArray()
        p.buildLayout(o)
    }
    p.parse = { s: dynamic ->
        cbPatternCreateParse(p, s, { r: dynamic ->
            val d = cbObj()
            d.syncLabel = r[0]
            d.list = cbSliceFrom(r, 1)
            d
        })
    }
    p.stringify = { o: dynamic ->
        p.update(o)
        cbAdd(
            cbAdd("(", js("ISegment").writeLenientStringArray(
                cbConcat(cbArray(o.syncLabel), o.list),
                p.options
            )),
            ")"
        )
    }
    p.export = { o: dynamic, controller: dynamic ->
        p.update(o)
        val r = cbObj()
        r.type = "syncmap"
        r.arr = o.list
        r.target = controller.getBundleIndexByLabel(o.syncLabel)
        r.map = p.mapFunc
        // 原实现这里还有一条 return o.list，位于 return 之后，不可达。
        r
    }
    p.mapFunc = cbThis3Js { thisObj: dynamic, e: dynamic, i: dynamic, n: dynamic ->
        cbPatternMapFunc(thisObj, e, i, n)
    }
    p.buildLayout = { o: dynamic ->
        val selector = api.createVariableSelector({ label: dynamic ->
            o.syncLabel = label
            js("undefined")
        }, js("null"), o.syncLabel, "标签名")
        val labelOpts = cbObj()
        labelOpts.padding = cbArray(cbDp(10), cbDp(10), cbDp(10), cbDp(10))
        labelOpts.gravity = js("L").Gravity("left|top")
        labelOpts.imeOptions = js("L").EditorInfo("IME_FLAG_NO_FULLSCREEN")
        labelOpts.layoutWidth = -1
        labelOpts.layoutHeight = -2
        labelOpts.style = "edittext_default"
        labelOpts.fontSize = 3
        o.editlabel = js("L").attach(selector, labelOpts)

        val editOpts = cbObj()
        editOpts.text = cbJoin(o.list, "\n")
        editOpts.hint = "每一行为列表的一个条目"
        editOpts.padding = cbArray(cbDp(10), cbDp(10), cbDp(10), cbDp(10))
        editOpts.gravity = js("L").Gravity("left|top")
        editOpts.layoutWidth = -1
        editOpts.layoutHeight = -1
        editOpts.style = "edittext_default"
        editOpts.fontSize = 3
        o.edittext = js("L").EditText(editOpts)

        val cfg = cbObj()
        cfg.orientation = js("L").LinearLayout("vertical")
        cfg.children = cbArray(o.editlabel, o.edittext)
        o.layout = js("L").LinearLayout(cfg)
        o
    }
    p.update = { o: dynamic ->
        o.list = cbSplit(o.edittext.getText(), "\n")
        o.syncLabel = cbString(o.editlabel.getText())
        js("undefined")
    }
    return p
}

internal fun cbBuildPatternParam(api: dynamic): dynamic {
    val p = cbObj()
    p.name = "固定参数"
    p.description = "仅含1个参数的列表"
    p.options = cbPatternOptions2(")", ")")
    p.create = {
        val o = cbObj()
        o.text = ""
        p.buildLayout(o)
    }
    p.parse = { s: dynamic ->
        val o = cbObj()
        o.str = cbSliceFrom(s, 1)
        o.cur = 0
        val r = js("ISegment").readLenientString(o, p.options)
        val res = cbObj()
        res.length = cbAdd(o.cur, 1)
        val d = cbObj()
        d.text = r
        res.data = p.buildLayout(d)
        res
    }
    p.stringify = { o: dynamic ->
        p.update(o)
        cbAdd(cbAdd("(", js("ISegment").writeLenientString(o.text, p.options)), ")")
    }
    p.export = { o: dynamic, controller: dynamic ->
        val param = controller.getGlobalData("param:global")
        p.update(o)
        var value: dynamic = o.text
        try {
            value = js("JSON").parse(value)
        } catch (e: dynamic) {
            // non-JSON value
        }
        param[controller.getLabelByData(o)] = value
        cbArray(o.text)
    }
    p.buildLayout = { o: dynamic ->
        val opts = cbObj()
        opts.text = o.text
        opts.hint = "在这里填入需要的参数"
        opts.singleLine = true
        opts.padding = cbArray(cbDp(10), cbDp(10), cbDp(10), cbDp(10))
        opts.gravity = js("L").Gravity("left|top")
        opts.style = "edittext_default"
        opts.fontSize = 3
        val edittext = js("L").EditText(opts)
        o.edittext = edittext
        o.layout = edittext
        o
    }
    p.update = { o: dynamic ->
        o.text = cbNewlineToSpace(cbString(o.edittext.getText()))
        js("undefined")
    }
    return p
}

internal fun cbPatternRangeExport(p: dynamic, o: dynamic, controller: dynamic): dynamic {
    p.update(o)
    val from: dynamic = o.from
    val to: dynamic = o.to
    var step: dynamic = o.step
    var syncLabel: dynamic = o.syncLabel
    val r = cbArray()
    if (cbLooseEq(step, 0) || cbIsNaN(step)) step = 1
    if (cbLt(to, from) && cbGt(step, 0)) step = cbNeg(step)
    val t = cbDiv(cbSub(to, from), step)
    if (!cbIsFinite(step) || cbLt(t, 0)) {
        return cbArray("{参数不合法}")
    }
    var i: dynamic = 0
    while (cbLe(i, t)) {
        r.push(cbString(cbAdd(from, cbMul(step, i))))
        i = cbAdd(i, 1)
    }
    syncLabel = controller.getBundleIndexByLabel(syncLabel)
    if (cbGe(syncLabel, 0)) {
        val out = cbObj()
        out.type = "syncmap"
        out.arr = r
        out.target = syncLabel
        out.map = p.mapFunc
        return out
    }
    return r
}

internal fun cbBuildPatternRange(api: dynamic): dynamic {
    val p = cbObj()
    p.name = "等差数列"
    p.description = "一个等差数列的列表"
    p.options = cbPatternOptions(")", "|)", "|", "|")
    p.create = {
        val o = cbObj()
        o.from = 1
        o.to = 10
        o.step = 1
        o.syncLabel = ""
        p.buildLayout(o)
    }
    p.parse = { s: dynamic ->
        cbPatternCreateParse(p, s, { r: dynamic ->
            val d = cbObj()
            d.from = cbParseFloat(r[0])
            d.to = cbParseFloat(r[1])
            d.step = if (cbTruthy(r[2])) cbParseFloat(r[2]) else 1
            d.syncLabel = cbOr(r[3], "")
            d
        })
    }
    p.stringify = { o: dynamic ->
        p.update(o)
        cbAdd(
            cbAdd("(", js("ISegment").writeLenientStringArray(
                cbArray(cbString(o.from), cbString(o.to), cbString(o.step), o.syncLabel),
                p.options
            )),
            ")"
        )
    }
    p.export = { o: dynamic, controller: dynamic ->
        cbPatternRangeExport(p, o, controller)
    }
    p.mapFunc = cbThis3Js { thisObj: dynamic, e: dynamic, i: dynamic, n: dynamic ->
        cbPatternMapFunc(thisObj, e, i, n)
    }
    p.buildLayout = { o: dynamic ->
        val inputType = cbBitOr(
            cbBitOr(
                js("G.InputType.TYPE_CLASS_NUMBER"),
                js("G.InputType.TYPE_NUMBER_FLAG_SIGNED")
            ),
            js("G.InputType.TYPE_NUMBER_FLAG_DECIMAL")
        )
        val fromOpts = cbObj()
        fromOpts.text = o.from
        fromOpts.inputType = inputType
        val fromBox = api.createParamTextbox(fromOpts)
        o._from = fromBox

        val toOpts = cbObj()
        toOpts.text = o.to
        toOpts.inputType = inputType
        val toBox = api.createParamTextbox(toOpts)
        o._to = toBox

        val stepOpts = cbObj()
        stepOpts.text = o.step
        stepOpts.inputType = inputType
        val stepBox = api.createParamTextbox(stepOpts)
        o._step = stepBox

        val syncOpts = cbObj()
        syncOpts.checked = cbGt(cbLength(o.syncLabel), 0)
        syncOpts.onCheckedChange = { _view: dynamic, checked: dynamic ->
            if (cbTruthy(checked)) {
                o._labelrow.visibility = js("G.View.VISIBLE")
            } else {
                o._labelrow.visibility = js("G.View.GONE")
                o._label.text = ""
                o.syncLabel = ""
            }
            js("undefined")
        }
        o._sync = js("L").CheckBox(syncOpts)

        val labelOpts = cbObj()
        labelOpts.text = o.syncLabel
        labelOpts.hint = "点击选择标签"
        val labelBox = api.createParamTextbox(labelOpts)
        val selector = api.createVariableSelector({ label: dynamic ->
            o.syncLabel = label
            js("undefined")
        }, labelBox)
        o._label = selector
        o._labelrow = api.createParamRow("同步标签", selector)

        o.layout = api.createParamTable(cbArray(
            api.createParamRow("开始计数", fromBox),
            api.createParamRow("结束计数", toBox),
            api.createParamRow("步长", stepBox),
            api.createParamRow("启用同步", o._sync),
            o._labelrow
        ))
        o._labelrow.visibility = if (cbGt(cbLength(o.syncLabel), 0)) {
            js("G.View.VISIBLE")
        } else {
            js("G.View.GONE")
        }
        o
    }
    p.update = { o: dynamic ->
        o.from = cbParseFloat(o._from.getText())
        o.to = cbParseFloat(o._to.getText())
        o.step = cbParseFloat(o._step.getText())
        js("undefined")
    }
    return p
}

internal fun cbBuildPatternGeometric(api: dynamic): dynamic {
    val p = cbObj()
    p.name = "等比数列"
    p.description = "一个等比数列的列表"
    p.options = cbPatternOptions(")", "|)", "|", "|")
    p.create = {
        val o = cbObj()
        o.start = 1024
        o.count = 10
        o.scale = 0.5
        o.syncLabel = ""
        p.buildLayout(o)
    }
    p.parse = { s: dynamic ->
        cbPatternCreateParse(p, s, { r: dynamic ->
            val d = cbObj()
            d.start = cbParseFloat(r[0])
            d.count = cbParseInt(r[1])
            d.scale = if (cbTruthy(r[2])) cbParseFloat(r[2]) else 1
            d.syncLabel = cbOr(r[3], "")
            d
        })
    }
    p.stringify = { o: dynamic ->
        p.update(o)
        cbAdd(
            cbAdd("(", js("ISegment").writeLenientStringArray(
                cbArray(cbString(o.start), cbString(o.count), cbString(o.scale), o.syncLabel),
                p.options
            )),
            ")"
        )
    }
    p.export = { o: dynamic, controller: dynamic ->
        p.update(o)
        val start: dynamic = o.start
        var count: dynamic = o.count
        var scale: dynamic = o.scale
        var syncLabel: dynamic = o.syncLabel
        val r = cbArray()
        if (cbLooseEq(scale, 0) || cbIsNaN(scale)) scale = 1
        if (cbLt(count, 0)) {
            count = cbNeg(count)
            scale = cbDiv(1, scale)
        }
        var i: dynamic = 0
        var t = start
        while (cbLt(i, count)) {
            r.push(cbString(t))
            t = cbMul(t, scale)
            i = cbAdd(i, 1)
        }
        syncLabel = controller.getBundleIndexByLabel(syncLabel)
        if (cbGe(syncLabel, 0)) {
            val out = cbObj()
            out.type = "syncmap"
            out.arr = r
            out.target = syncLabel
            out.map = p.mapFunc
            out
        } else {
            r
        }
    }
    p.mapFunc = cbThis3Js { thisObj: dynamic, e: dynamic, i: dynamic, n: dynamic ->
        cbPatternMapFunc(thisObj, e, i, n)
    }
    p.buildLayout = { o: dynamic ->
        val inputType = cbBitOr(
            cbBitOr(
                js("G.InputType.TYPE_CLASS_NUMBER"),
                js("G.InputType.TYPE_NUMBER_FLAG_SIGNED")
            ),
            js("G.InputType.TYPE_NUMBER_FLAG_DECIMAL")
        )
        val countType = cbBitOr(
            js("G.InputType.TYPE_CLASS_NUMBER"),
            js("G.InputType.TYPE_NUMBER_FLAG_SIGNED")
        )
        val startOpts = cbObj()
        startOpts.text = o.start
        startOpts.inputType = inputType
        val startBox = api.createParamTextbox(startOpts)
        o._start = startBox

        val countOpts = cbObj()
        countOpts.text = o.count
        countOpts.inputType = countType
        val countBox = api.createParamTextbox(countOpts)
        o._count = countBox

        val scaleOpts = cbObj()
        scaleOpts.text = o.scale
        scaleOpts.inputType = inputType
        val scaleBox = api.createParamTextbox(scaleOpts)
        o._scale = scaleBox

        val syncOpts = cbObj()
        syncOpts.checked = cbGt(cbLength(o.syncLabel), 0)
        syncOpts.onCheckedChange = { _view: dynamic, checked: dynamic ->
            if (cbTruthy(checked)) {
                o._labelrow.visibility = js("G.View.VISIBLE")
            } else {
                o._labelrow.visibility = js("G.View.GONE")
                o._label.text = ""
                o.syncLabel = ""
            }
            js("undefined")
        }
        o._sync = js("L").CheckBox(syncOpts)

        val labelOpts = cbObj()
        labelOpts.text = o.syncLabel
        labelOpts.hint = "点击选择标签"
        val labelBox = api.createParamTextbox(labelOpts)
        val selector = api.createVariableSelector({ label: dynamic ->
            o.syncLabel = label
            js("undefined")
        }, labelBox)
        o._label = selector
        o._labelrow = api.createParamRow("同步标签", selector)

        o.layout = api.createParamTable(cbArray(
            api.createParamRow("首项", startBox),
            api.createParamRow("项数", countBox),
            api.createParamRow("公比", scaleBox),
            api.createParamRow("启用同步", o._sync),
            o._labelrow
        ))
        o._labelrow.visibility = if (cbGt(cbLength(o.syncLabel), 0)) {
            js("G.View.VISIBLE")
        } else {
            js("G.View.GONE")
        }
        o
    }
    p.update = { o: dynamic ->
        // 原实现用 parseFloat 读取项数（parseInt 只在 parse 时使用）。
        o.start = cbParseFloat(o._start.getText())
        o.count = cbParseFloat(o._count.getText())
        o.scale = cbParseFloat(o._scale.getText())
        js("undefined")
    }
    return p
}

internal fun cbBuildPatternLink(api: dynamic): dynamic {
    val p = cbObj()
    p.name = "链接"
    p.description = "显示与指定标签相同的内容"
    p.options = cbPatternOptions2(")", ")")
    p.create = {
        val o = cbObj()
        o.label = ""
        p.buildLayout(o)
    }
    p.parse = { s: dynamic ->
        val o = cbObj()
        o.str = cbSliceFrom(s, 1)
        o.cur = 0
        val r = js("ISegment").readLenientString(o, p.options)
        val res = cbObj()
        res.length = cbAdd(o.cur, 1)
        val d = cbObj()
        d.label = r
        res.data = p.buildLayout(d)
        res
    }
    p.stringify = { o: dynamic ->
        cbAdd(cbAdd("(", js("ISegment").writeLenientString(o.label, p.options)), ")")
    }
    p.export = { o: dynamic, controller: dynamic ->
        val index = controller.getBundleIndexByLabel(o.label)
        val out = cbObj()
        out.type = "map"
        out.index = index
        out.map = { arr: dynamic ->
            if (cbLt(index, 0)) "{找不到标签}" else arr[index]
        }
        out
    }
    p.buildLayout = { o: dynamic ->
        val selector = api.createVariableSelector({ label: dynamic ->
            o.label = label
            js("undefined")
        }, js("null"), o.label, "标签名")
        val opts = cbObj()
        opts.padding = cbArray(cbDp(10), cbDp(10), cbDp(10), cbDp(10))
        opts.gravity = js("L").Gravity("left|top")
        opts.imeOptions = js("L").EditorInfo("IME_FLAG_NO_FULLSCREEN")
        opts.style = "edittext_default"
        opts.fontSize = 3
        val edittext = js("L").attach(selector, opts)
        o.edittext = edittext
        o.layout = edittext
        o
    }
    return p
}

internal fun cbBuildExprVars(): dynamic {
    val keys = cbArray("i", "n", "global", "line", "param")
    val getters = cbArray(
        { prop: dynamic -> if (cbGe(prop.curSeqIndex, 0)) prop.seqIndex[prop.curSeqIndex] else 0 },
        { prop: dynamic -> prop.count },
        { prop: dynamic -> prop.controller.getGlobalData("expr:global") },
        { prop: dynamic -> prop.controller.getLineData("expr:line", prop.resultIndex) },
        { prop: dynamic -> prop.controller.getGlobalData("param:global") }
    )
    val descs = cbArray(
        "i - 当前子片段索引",
        "n - 子片段总数",
        "global - 全局变量",
        "line - 当前行变量",
        "param - 参数变量"
    )
    val o = cbObj()
    o.k = keys
    o.v = getters
    o.d = descs
    o.desc = cbJoin(descs, "\n")
    return o
}

internal fun cbExecExpr(
    p: dynamic,
    f: dynamic,
    o: dynamic,
    controller: dynamic,
    prop: dynamic,
    srcIndex: dynamic,
    dstArray: dynamic,
    srcArray: dynamic,
    resultIndex: dynamic,
    seqPos: dynamic,
    seqIndex: dynamic,
    seqLen: dynamic
): dynamic {
    prop.data = o
    prop.controller = controller
    prop.srcIndex = srcIndex
    prop.dstArray = dstArray
    prop.srcArray = srcArray
    prop.resultIndex = resultIndex
    prop.seqPos = seqPos
    prop.seqIndex = seqIndex
    prop.seqLen = seqLen
    prop.curSeqIndex = cbIndexOf(seqPos, srcIndex, 0)
    try {
        val args = cbMap(p.vars.v, { e: dynamic -> cbCall1(e, js("null"), prop) })
        return cbApply(f, prop, args)
    } catch (e: dynamic) {
        return cbAdd(cbAdd("{", e), "}")
    }
}

internal fun cbPatternExprExport(p: dynamic, o: dynamic, controller: dynamic): dynamic {
    p.update(o)
    var n: dynamic = js("undefined")
    var f: dynamic = js("undefined")
    try {
        val fn = cbEval(cbAdd(
            "function(global) {return (",
            cbAdd(o.count, ")}")
        ))
        n = cbParseInt(cbCall1(fn, js("null"), controller.getGlobalData("expr:global")))
        f = p.compileExpr(o.expr)
    } catch (e: dynamic) {
        return cbAdd(cbAdd("{", e), "}")
    }
    if (!(cbGt(n, 0) && cbLe(n, 10000))) {
        return cbAdd(cbAdd("{Error: Count cannot be ", n), "}")
    }
    val r = cbNewArray(n)
    val prop = cbObj()
    prop.count = n
    val item = cbObj()
    item.type = "expr"
    item.expr = {
            srcIndex: dynamic,
            dstArray: dynamic,
            srcArray: dynamic,
            resultIndex: dynamic,
            seqPos: dynamic,
            seqIndex: dynamic,
            seqLen: dynamic ->
        cbExecExpr(
            p, f, o, controller, prop, srcIndex, dstArray, srcArray,
            resultIndex, seqPos, seqIndex, seqLen
        )
    }
    r[0] = item
    var i: dynamic = 1
    while (cbLt(i, n)) {
        r[i] = item
        i = cbAdd(i, 1)
    }
    return r
}

internal fun cbBuildPatternExpr(api: dynamic): dynamic {
    val p = cbObj()
    p.name = "表达式"
    p.description = "计算表达式的值"
    p.options = cbPatternOptions(")", "|)", "|", "|")
    p.create = {
        val o = cbObj()
        o.count = "10"
        o.expr = "i * 10"
        p.buildLayout(o)
    }
    p.parse = { s: dynamic ->
        cbPatternCreateParse(p, s, { r: dynamic ->
            val d = cbObj()
            d.expr = r[0]
            d.count = r[1]
            d
        })
    }
    p.stringify = { o: dynamic ->
        p.update(o)
        cbAdd(
            cbAdd("(", js("ISegment").writeLenientStringArray(
                cbArray(o.expr, o.count),
                p.options
            )),
            ")"
        )
    }
    p.export = { o: dynamic, controller: dynamic ->
        cbPatternExprExport(p, o, controller)
    }
    p.compileExpr = { expr: dynamic ->
        cbEval(cbAdd(
            cbAdd(cbAdd("function(", cbJoin(p.vars.k, ",")), "){return ("),
            cbAdd(expr, ")}")
        ))
    }
    p.execExpr = {
            f: dynamic,
            o: dynamic,
            controller: dynamic,
            prop: dynamic,
            srcIndex: dynamic,
            dstArray: dynamic,
            srcArray: dynamic,
            resultIndex: dynamic,
            seqPos: dynamic,
            seqIndex: dynamic,
            seqLen: dynamic ->
        cbExecExpr(
            p, f, o, controller, prop, srcIndex, dstArray, srcArray,
            resultIndex, seqPos, seqIndex, seqLen
        )
    }
    p.buildLayout = { o: dynamic ->
        val countOpts = cbObj()
        countOpts.text = o.count
        val countBox = api.createParamTextbox(countOpts)
        o._count = countBox

        val exprOpts = cbObj()
        exprOpts.text = o.expr
        exprOpts.hint = "在这里填入表达式"
        exprOpts.style = "edittext_default"
        exprOpts.fontSize = 2
        o._expr = js("L").EditText(exprOpts)

        val descOpts = cbObj()
        descOpts.text = p.vars.desc
        descOpts.padding = cbArray(cbDp(10), cbDp(10), cbDp(10), cbDp(10))
        descOpts.style = "textview_prompt"
        descOpts.fontSize = 2

        o.layout = api.createParamTable(cbArray(
            api.createParamRow("项数", countBox),
            api.createParamRow("表达式", o._expr),
            js("L").TextView(descOpts)
        ))
        o
    }
    p.update = { o: dynamic ->
        o.expr = cbString(o._expr.getText())
        o.count = cbString(o._count.getText())
        js("undefined")
    }
    p.vars = cbBuildExprVars()
    return p
}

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

// ---------------- 安装 ----------------

/**
 * batch-pattern lazy chunk 的安装入口：只接管 BatchPattern。
 * 依赖块内 cbBuildPattern*；缺块时 CA.kt stub 给空对象，builder 侧按空类型表降级。
 */
fun installCaBatchPattern(api: dynamic) {
    api.BatchPattern = cbBuildBatchPattern(api)
}
