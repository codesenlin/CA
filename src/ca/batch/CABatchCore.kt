@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*



/**
 * modules/CA.js batch 组的 Kotlin/JS 版本（原文件约 6478-7989 行，以成员名为准）。
 *
 * 只提供 installCaBatch(api)：把本组的顶层成员挂到调用方传入的 CA 共享 API 上；
 * 不注册模块、不定义全局 caApi、也不调用任何安装函数。
 *
 * 本组成员：
 *   SpecialTips / getTip / showBatchBuilder / BatchPattern /
 *   createParamTable / createParamRow / createParamTextbox /
 *   createVariableSelector / PluginMenu / PluginExpression / showActions。
 *
 * 原实现里 showBatchBuilder / showActions 是具名函数表达式 `function self(...)`，
 * 把 variables / clipbard / linear / popup / vmaker / vbinder 等状态缓存在函数
 * 对象自身。这里用薄 JS wrapper 生成同名同 arity 的 `function self(...)`，把真实
 * self 传回 Kotlin，跨次调用与其它组通过 CA.showBatchBuilder.xxx 的访问保持有效。
 *
 * 原来的 `this` 改成显式 api；跨组成员（Actions / addHistory / showHistory /
 * showFavEditDialog / history）只通过 api 动态解析，本文件不定义它们。
 *
 * 原 JS 的既有行为/毛病按原样保留，并在对应位置注释：
 *   - createParamTable 的 for 循环没有 var，会写全局 i（这里收成局部变量）；
 *   - range.export 的 to/from 比较、geometric.update 用 parseFloat 读整数项数；
 *   - synclist.export 在 return 后还有一条不可达的 return o.list；
 *   - expr 的 eval 字符串在原 CA 模块作用域执行，迁移后在 bundle 作用域执行，
 *     表达式里能看到的模块局部变量因此略有不同（全局 G/Common/CA 仍可见）。
 */

// ---------------- JS 语义 helper ----------------

internal val cbTruthyJs: dynamic = js("function (v) { return !!v; }")
internal fun cbTruthy(v: dynamic): Boolean = cbTruthyJs(v)

internal val cbStringJs: dynamic = js("function (v) { return String(v); }")
internal fun cbString(v: dynamic): dynamic = cbStringJs(v)

/** Java/JS 的 length 统一按 `| 0` 读取。 */
internal val cbLengthJs: dynamic = js("function (v) { return v.length | 0; }")
internal fun cbLength(v: dynamic): Int = cbLengthJs(v)

internal val cbSetLengthJs: dynamic = js("function (v, n) { v.length = n; }")
internal fun cbSetLength(v: dynamic, n: dynamic) {
    cbSetLengthJs(v, n)
}

internal val cbAddJs: dynamic = js("function (a, b) { return a + b; }")
internal fun cbAdd(a: dynamic, b: dynamic): dynamic = cbAddJs(a, b)

internal val cbSubJs: dynamic = js("function (a, b) { return a - b; }")
internal fun cbSub(a: dynamic, b: dynamic): dynamic = cbSubJs(a, b)

internal val cbMulJs: dynamic = js("function (a, b) { return a * b; }")
internal fun cbMul(a: dynamic, b: dynamic): dynamic = cbMulJs(a, b)

internal val cbDivJs: dynamic = js("function (a, b) { return a / b; }")
internal fun cbDiv(a: dynamic, b: dynamic): dynamic = cbDivJs(a, b)

internal val cbModJs: dynamic = js("function (a, b) { return a % b; }")
internal fun cbMod(a: dynamic, b: dynamic): dynamic = cbModJs(a, b)

internal val cbNegJs: dynamic = js("function (v) { return -v; }")
internal fun cbNeg(v: dynamic): dynamic = cbNegJs(v)

internal val cbAbsJs: dynamic = js("function (v) { return Math.abs(v); }")
internal fun cbAbs(v: dynamic): dynamic = cbAbsJs(v)

internal val cbBitOrJs: dynamic = js("function (a, b) { return a | b; }")
internal fun cbBitOr(a: dynamic, b: dynamic): dynamic = cbBitOrJs(a, b)

internal val cbLooseEqJs: dynamic = js("function (a, b) { return a == b; }")
internal fun cbLooseEq(a: dynamic, b: dynamic): Boolean = cbLooseEqJs(a, b)

internal val cbLooseNeJs: dynamic = js("function (a, b) { return a != b; }")
internal fun cbLooseNe(a: dynamic, b: dynamic): Boolean = cbLooseNeJs(a, b)

internal val cbStrictEqJs: dynamic = js("function (a, b) { return a === b; }")
internal fun cbStrictEq(a: dynamic, b: dynamic): Boolean = cbStrictEqJs(a, b)

internal val cbLtJs: dynamic = js("function (a, b) { return a < b; }")
internal fun cbLt(a: dynamic, b: dynamic): Boolean = cbLtJs(a, b)

internal val cbGtJs: dynamic = js("function (a, b) { return a > b; }")
internal fun cbGt(a: dynamic, b: dynamic): Boolean = cbGtJs(a, b)

internal val cbLeJs: dynamic = js("function (a, b) { return a <= b; }")
internal fun cbLe(a: dynamic, b: dynamic): Boolean = cbLeJs(a, b)

internal val cbGeJs: dynamic = js("function (a, b) { return a >= b; }")
internal fun cbGe(a: dynamic, b: dynamic): Boolean = cbGeJs(a, b)

internal val cbIsNaNRawJs: dynamic = js("function (v) { return isNaN(v); }")
internal fun cbIsNaN(v: dynamic): Boolean = cbIsNaNRawJs(v)

internal val cbIsFiniteJs: dynamic = js("function (v) { return isFinite(v); }")
internal fun cbIsFinite(v: dynamic): Boolean = cbIsFiniteJs(v)

internal val cbParseIntJs: dynamic = js("function (v) { return parseInt(v); }")
internal fun cbParseInt(v: dynamic): dynamic = cbParseIntJs(v)

internal val cbParseFloatJs: dynamic = js("function (v) { return parseFloat(v); }")
internal fun cbParseFloat(v: dynamic): dynamic = cbParseFloatJs(v)

internal val cbTypeofJs: dynamic = js("function (v) { return typeof v; }")
internal fun cbTypeof(v: dynamic): dynamic = cbTypeofJs(v)

internal val cbIsArrayJs: dynamic = js("function (v) { return Array.isArray(v); }")
internal fun cbIsArray(v: dynamic): Boolean = cbIsArrayJs(v)

internal val cbIsObjectJs: dynamic = js("function (v) { return v instanceof Object; }")
internal fun cbIsObject(v: dynamic): Boolean = cbIsObjectJs(v)

internal val cbIsFunctionJs: dynamic = js("function (v) { return v instanceof Function; }")
internal fun cbIsFunction(v: dynamic): Boolean = cbIsFunctionJs(v)

internal val cbInJs: dynamic = js("function (k, o) { return k in o; }")
internal fun cbIn(k: dynamic, o: dynamic): Boolean = cbInJs(k, o)

internal val cbObjectKeysJs: dynamic = js("function (o) { return Object.keys(o); }")
internal fun cbObjectKeys(o: dynamic): dynamic = cbObjectKeysJs(o)

internal val cbObjectCreateJs: dynamic = js("function (p) { return Object.create(p); }")
internal fun cbObjectCreate(p: dynamic): dynamic = cbObjectCreateJs(p)

internal val cbIndexOfJs: dynamic = js("function (a, v, from) { return a.indexOf(v, from); }")
internal fun cbIndexOf(a: dynamic, v: dynamic, from: dynamic): dynamic = cbIndexOfJs(a, v, from)

internal val cbSliceJs: dynamic = js("function (s, a, b) { return s.slice(a, b); }")
internal fun cbSlice(s: dynamic, a: dynamic, b: dynamic): dynamic = cbSliceJs(s, a, b)

internal val cbSliceFromJs: dynamic = js("function (s, a) { return s.slice(a); }")
internal fun cbSliceFrom(s: dynamic, a: dynamic): dynamic = cbSliceFromJs(s, a)

internal val cbConcatJs: dynamic = js("function (a, b) { return a.concat(b); }")
internal fun cbConcat(a: dynamic, b: dynamic): dynamic = cbConcatJs(a, b)

internal val cbJoinJs: dynamic = js("function (a, s) { return a.join(s); }")
internal fun cbJoin(a: dynamic, s: dynamic): dynamic = cbJoinJs(a, s)

internal val cbSplitJs: dynamic = js("function (s, d) { return String(s).split(d); }")
internal fun cbSplit(s: dynamic, d: dynamic): dynamic = cbSplitJs(s, d)

internal val cbNewArrayJs: dynamic = js("function (n) { return new Array(n); }")
internal fun cbNewArray(n: dynamic): dynamic = cbNewArrayJs(n)

internal val cbArraySliceJs: dynamic = js("function (a) { return a.slice(); }")
internal fun cbArraySlice(a: dynamic): dynamic = cbArraySliceJs(a)

internal val cbSortJs: dynamic = js("function (a, f) { a.sort(f); }")
internal fun cbSort(a: dynamic, f: dynamic) {
    cbSortJs(a, f)
}

internal val cbMapJs: dynamic = js("function (a, f) { return a.map(f); }")
internal fun cbMap(a: dynamic, f: dynamic): dynamic = cbMapJs(a, f)

internal val cbFilterJs: dynamic = js("function (a, f) { return a.filter(f); }")
internal fun cbFilter(a: dynamic, f: dynamic): dynamic = cbFilterJs(a, f)

internal val cbForEachJs: dynamic = js("function (a, f) { a.forEach(f); }")
internal fun cbForEach(a: dynamic, f: dynamic) {
    cbForEachJs(a, f)
}

internal val cbForInJs: dynamic = js("function (o, f) { for (var k in o) f(k); }")
internal fun cbForIn(o: dynamic, f: dynamic) {
    cbForInJs(o, f)
}

internal val cbOrJs: dynamic = js("function (a, b) { return a || b; }")
internal fun cbOr(a: dynamic, b: dynamic): dynamic = cbOrJs(a, b)

internal val cbThis1Js: dynamic = js(
    "function (f) { return function (a) { return f(this, a); }; }"
)
internal val cbThis2Js: dynamic = js(
    "function (f) { return function (a, b) { return f(this, a, b); }; }"
)
internal val cbThis3Js: dynamic = js(
    "function (f) { return function (a, b, c) { return f(this, a, b, c); }; }"
)
internal val cbThis0Js: dynamic = js(
    "function (f) { return function () { return f(this); }; }"
)

/** 生成具名函数表达式 `function self(...)`，与旧 API 的 arity/name 对齐。 */
internal val cbMakeSelf2Js: dynamic = js(
    "function (f) { return function self(a, b) { return f(self, a, b); }; }"
)

internal val cbNewRunnableJs: dynamic = js(
    "function (f) { return new java.lang.Runnable(f); }"
)
internal fun cbNewRunnable(f: dynamic): dynamic = cbNewRunnableJs(f)

internal val cbEvalJs: dynamic = js("function (c) { return eval(c); }")
internal fun cbEval(c: dynamic): dynamic = cbEvalJs(c)

internal val cbCall1Js: dynamic = js("function (f, t, a) { return f.call(t, a); }")
internal fun cbCall1(f: dynamic, t: dynamic, a: dynamic): dynamic = cbCall1Js(f, t, a)

internal val cbApplyJs: dynamic = js("function (f, t, a) { return f.apply(t, a); }")
internal fun cbApply(f: dynamic, t: dynamic, a: dynamic): dynamic = cbApplyJs(f, t, a)

internal val cbThrowJs: dynamic = js("function (e) { throw e; }")
internal fun cbThrow(e: dynamic) {
    cbThrowJs(e)
}

internal const val cbDollarBrace: String = "$" + "{"

internal val cbReplaceDollarSpaceJs: dynamic = js(
    """function (s) { return s.replace(/\$ /g, "$"); }"""
)
internal fun cbReplaceDollarSpace(s: dynamic): dynamic = cbReplaceDollarSpaceJs(s)

internal val cbReplaceDollarJs: dynamic = js(
    """function (s) { return s.replace(/\$/g, "$ "); }"""
)
internal fun cbReplaceDollar(s: dynamic): dynamic = cbReplaceDollarJs(s)

internal val cbNewlineToSpaceJs: dynamic = js(
    """function (s) { return s.replace(/\n/g, " "); }"""
)
internal fun cbNewlineToSpace(s: dynamic): dynamic = cbNewlineToSpaceJs(s)

internal val cbHasQuickAccelJs: dynamic = js(
    "function () { return typeof QuickAccel !== 'undefined'; }"
)
internal fun cbHasQuickAccel(): dynamic = cbHasQuickAccelJs()

internal fun cbObj(): dynamic = js("({})")

internal fun cbArray(vararg items: dynamic): dynamic {
    val a = js("[]")
    var i = 0
    while (i < items.size) {
        a.push(items[i])
        i++
    }
    return a
}

// ---------------- Android UI helper ----------------

internal val cbNewLinearLayoutJs: dynamic = js("function () { return new G.LinearLayout(ctx); }")
internal val cbNewEditTextJs: dynamic = js("function () { return new G.EditText(ctx); }")
internal val cbNewTextViewJs: dynamic = js("function () { return new G.TextView(ctx); }")
internal val cbNewFrameLayoutJs: dynamic = js("function () { return new G.FrameLayout(ctx); }")
internal val cbNewScrollViewJs: dynamic = js("function () { return new G.ScrollView(ctx); }")
internal val cbNewListViewJs: dynamic = js("function () { return new G.ListView(ctx); }")
internal val cbNewTableLayoutJs: dynamic = js("function () { return new G.TableLayout(ctx); }")
internal val cbNewTableRowJs: dynamic = js("function () { return new G.TableRow(ctx); }")
internal val cbNewPaintJs: dynamic = js("function () { return new G.Paint(); }")
internal val cbNewRectJs: dynamic = js("function () { return new G.Rect(); }")
internal val cbNewCanvasJs: dynamic = js("function (b) { return new G.Canvas(b); }")
internal val cbNewSpannableStringBuilderJs: dynamic = js(
    "function () { return new G.SpannableStringBuilder(); }"
)
internal val cbNewSpannableStringJs: dynamic = js(
    "function (s) { return new G.SpannableString(s); }"
)
internal val cbNewImageSpanJs: dynamic = js(
    "function (c, b, a) { return new G.ImageSpan(c, b, a); }"
)
internal val cbNewFrameParams2Js: dynamic = js(
    "function (w, h) { return new G.FrameLayout.LayoutParams(w, h); }"
)
internal val cbNewLinearParams2Js: dynamic = js(
    "function (w, h) { return new G.LinearLayout.LayoutParams(w, h); }"
)
internal val cbNewLinearParams3Js: dynamic = js(
    "function (w, h, weight) { return new G.LinearLayout.LayoutParams(w, h, weight); }"
)
internal val cbNewTableParamsJs: dynamic = js(
    "function (w, h) { return new G.TableLayout.LayoutParams(w, h); }"
)
internal val cbNewTableRowParams2Js: dynamic = js(
    "function (w, h) { return new G.TableRow.LayoutParams(w, h); }"
)
internal val cbNewTableRowParams3Js: dynamic = js(
    "function (w, h, weight) { return new G.TableRow.LayoutParams(w, h, weight); }"
)
internal val cbNewAbsParamsJs: dynamic = js(
    "function (w, h) { return new G.AbsListView.LayoutParams(w, h); }"
)
internal val cbNewTouchListenerJs: dynamic = js(
    "function (f) { return new G.View.OnTouchListener({ onTouch: f }); }"
)
internal val cbNewClickListenerJs: dynamic = js(
    "function (f) { return new G.View.OnClickListener({ onClick: f }); }"
)
internal val cbNewItemClickListenerJs: dynamic = js(
    "function (f) { return new G.AdapterView.OnItemClickListener({ onItemClick: f }); }"
)
internal val cbNewPopupPageJs: dynamic = js(
    "function (v, n) { return new PopupPage(v, n); }"
)
internal val cbNewSimpleListAdapterJs: dynamic = js(
    "function (a, m, b) { return new SimpleListAdapter(a, m, b); }"
)

internal fun cbNewLinearLayout(): dynamic = cbNewLinearLayoutJs()
internal fun cbNewEditText(): dynamic = cbNewEditTextJs()
internal fun cbNewTextView(): dynamic = cbNewTextViewJs()
internal fun cbNewFrameLayout(): dynamic = cbNewFrameLayoutJs()
internal fun cbNewScrollView(): dynamic = cbNewScrollViewJs()
internal fun cbNewListView(): dynamic = cbNewListViewJs()
internal fun cbNewTableLayout(): dynamic = cbNewTableLayoutJs()
internal fun cbNewTableRow(): dynamic = cbNewTableRowJs()
internal fun cbNewPaint(): dynamic = cbNewPaintJs()
internal fun cbNewRect(): dynamic = cbNewRectJs()
internal fun cbNewCanvas(b: dynamic): dynamic = cbNewCanvasJs(b)
internal fun cbNewSpannableStringBuilder(): dynamic = cbNewSpannableStringBuilderJs()
internal fun cbNewSpannableString(s: dynamic): dynamic = cbNewSpannableStringJs(s)
internal fun cbNewImageSpan(c: dynamic, b: dynamic, a: dynamic): dynamic = cbNewImageSpanJs(c, b, a)
internal fun cbNewFrameParams2(w: dynamic, h: dynamic): dynamic = cbNewFrameParams2Js(w, h)
internal fun cbNewLinearParams2(w: dynamic, h: dynamic): dynamic = cbNewLinearParams2Js(w, h)
internal fun cbNewLinearParams3(w: dynamic, h: dynamic, weight: dynamic): dynamic =
    cbNewLinearParams3Js(w, h, weight)
internal fun cbNewTableParams(w: dynamic, h: dynamic): dynamic = cbNewTableParamsJs(w, h)
internal fun cbNewTableRowParams2(w: dynamic, h: dynamic): dynamic = cbNewTableRowParams2Js(w, h)
internal fun cbNewTableRowParams3(w: dynamic, h: dynamic, weight: dynamic): dynamic =
    cbNewTableRowParams3Js(w, h, weight)
internal fun cbNewAbsParams(w: dynamic, h: dynamic): dynamic = cbNewAbsParamsJs(w, h)
internal fun cbNewTouchListener(f: dynamic): dynamic = cbNewTouchListenerJs(f)
internal fun cbNewClickListener(f: dynamic): dynamic = cbNewClickListenerJs(f)
internal fun cbNewItemClickListener(f: dynamic): dynamic = cbNewItemClickListenerJs(f)
internal fun cbNewPopupPage(v: dynamic, n: dynamic): dynamic = cbNewPopupPageJs(v, n)
internal fun cbNewSimpleListAdapter(a: dynamic, m: dynamic, b: dynamic): dynamic =
    cbNewSimpleListAdapterJs(a, m, b)

internal val cbDpJs: dynamic = js("function (n) { return n * G.dp; }")
internal fun cbDp(n: Int): dynamic = cbDpJs(n)

internal val cbNewDateJs: dynamic = js("function () { return new Date(); }")
internal fun cbNewDate(): dynamic = cbNewDateJs()

// ---------------- SpecialTips / getTip ----------------

internal fun cbBuildSpecialTips(): dynamic {
    val a = cbArray()
    a.push({ d: dynamic ->
        if (cbGt(d.getFullYear(), 2017) && cbLooseEq(d.getMonth(), 2) && cbLooseEq(d.getDate(), 20)) {
            cbAdd(cbAdd("命令助手", cbSub(d.getFullYear(), 2017)), "周年！感谢你们的支持！")
        } else {
            js("undefined")
        }
    })
    a.push({ d: dynamic ->
        if (cbLooseEq(d.getMonth(), 4) && cbLooseEq(d.getDate(), 1)) "劳动节快乐！" else js("undefined")
    })
    a.push({ d: dynamic ->
        if (cbLooseEq(d.getMonth(), 5) && cbLooseEq(d.getDate(), 1)) "儿童节快乐！" else js("undefined")
    })
    a.push({ d: dynamic ->
        if (cbLooseEq(d.getMonth(), 9) && cbLooseEq(d.getDate(), 1)) "国庆节快乐！" else js("undefined")
    })
    return a
}

internal fun cbGetTip(api: dynamic): dynamic {
    val date = cbNewDate()
    val special = api.SpecialTips
    var i = 0
    while (i < cbLength(special)) {
        val t = special[i](date)
        if (cbTruthy(t)) return t
        i++
    }
    val read = api.settings.tipsRead
    api.settings.tipsRead = if (cbIsNaN(read)) 0 else cbMod(cbAdd(read, 1), cbLength(api.tips))
    return api.tips[api.settings.tipsRead]
}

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
    self.getDefaultContent = { cbBatchDefaultContent(api, self) }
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
