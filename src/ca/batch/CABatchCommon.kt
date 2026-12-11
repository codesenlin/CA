@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

// batch 三块共用的 JS 语义 / Android UI helper。
// 每个 lazy chunk 各编一份（与 settings 的 common 层同构）；不注册到 CA，
// 跨块只通过 CA 上的公开成员协作。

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

