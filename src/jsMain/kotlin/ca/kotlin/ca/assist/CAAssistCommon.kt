@file:Suppress("LocalVariableName")

package ca.kotlin.ca.assist

/**
 * CA.Assist 的公共层：JS 语义 helper + Android UI helper + 跨块共用的小工具。
 *
 * 从 src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt 拆出（见 docs/assist-implementation.md）。四个 lazy chunk
 * （assist-core / assist-dialog / assist-geo / assist-component）各带一份：Kotlin/JS 把
 * 本文件的全部顶层 `js("...")` val 塞进同一个 `_init_properties` 整函数，只要用到任意
 * 一个 helper，整层都无法被 DCE 裁掉，所以没做成共享 chunk（方案 §9 的取舍）。
 *
 * 对 CA / Common / G / Accel / PWM / JSONEdit / PopupPage 的引用全部保持运行时动态查找；
 * `js("...")` 里不引用 Kotlin 局部变量。除本文件外，其余五个文件里的声明保持 private。
 */

// ---------------- JS 语义 helper ----------------

internal val caaTruthyJs: dynamic = js("function (v) { return !!v; }")
internal fun caaTruthy(v: dynamic): Boolean = caaTruthyJs(v)

internal val caaLooseEqJs: dynamic = js("function (a, b) { return a == b; }")
internal fun caaLooseEq(a: dynamic, b: dynamic): Boolean = caaLooseEqJs(a, b)

internal val caaLooseNeJs: dynamic = js("function (a, b) { return a != b; }")
internal fun caaLooseNe(a: dynamic, b: dynamic): Boolean = caaLooseNeJs(a, b)

internal val caaNullishJs: dynamic = js("function (v) { return v == null; }")
internal fun caaNullish(v: dynamic): Boolean = caaNullishJs(v)

internal val caaTypeofJs: dynamic = js("function (v) { return typeof v; }")
internal fun caaTypeof(v: dynamic): dynamic = caaTypeofJs(v)

internal val caaStringJs: dynamic = js("function (v) { return String(v); }")
internal fun caaString(v: dynamic): dynamic = caaStringJs(v)

internal val caaBooleanJs: dynamic = js("function (v) { return Boolean(v); }")
internal fun caaBoolean(v: dynamic): dynamic = caaBooleanJs(v)

// 所有 Java/JS 数组的 length 统一走 `| 0`。
internal val caaLengthJs: dynamic = js("function (v) { return v.length | 0; }")
internal fun caaLength(v: dynamic): Int = caaLengthJs(v)

internal val caaAddJs: dynamic = js("function (a, b) { return a + b; }")
internal fun caaAdd(a: dynamic, b: dynamic): dynamic = caaAddJs(a, b)

internal val caaOrJs: dynamic = js("function (a, b) { return a || b; }")
internal fun caaOr(a: dynamic, b: dynamic): dynamic = caaOrJs(a, b)

internal val caaBitOrJs: dynamic = js("function (a, b) { return a | b; }")
internal fun caaBitOr(a: dynamic, b: dynamic): dynamic = caaBitOrJs(a, b)

internal val caaIsNaNRawJs: dynamic = js("function (v) { return isNaN(v); }")
internal fun caaIsNaN(v: dynamic): Boolean = caaIsNaNRawJs(v)

internal val caaIsFiniteJs: dynamic = js("function (v) { return isFinite(v); }")
internal fun caaIsFinite(v: dynamic): Boolean = caaIsFiniteJs(v)

internal val caaParseIntJs: dynamic = js("function (v) { return parseInt(v); }")
internal fun caaParseInt(v: dynamic): dynamic = caaParseIntJs(v)

internal val caaParseFloatJs: dynamic = js("function (v) { return parseFloat(v); }")
internal fun caaParseFloat(v: dynamic): dynamic = caaParseFloatJs(v)

internal val caaAbsJs: dynamic = js("function (v) { return Math.abs(v); }")
internal fun caaAbs(v: dynamic): dynamic = caaAbsJs(v)

internal val caaNumberJs: dynamic = js("function (v) { return Number(v); }")
internal fun caaNumber(v: dynamic): dynamic = caaNumberJs(v)

internal val caaJsonStringifyJs: dynamic = js("function (v) { return JSON.stringify(v); }")
internal fun caaJsonStringify(v: dynamic): dynamic = caaJsonStringifyJs(v)

internal val caaObjectKeysJs: dynamic = js("function (o) { return Object.keys(o); }")
internal fun caaObjectKeys(o: dynamic): dynamic = caaObjectKeysJs(o)

internal val caaIsArrayJs: dynamic = js("function (v) { return Array.isArray(v); }")
internal fun caaIsArray(v: dynamic): Boolean = caaIsArrayJs(v)

internal val caaInstanceOfJs: dynamic = js("function (v, c) { return v instanceof c; }")
internal fun caaInstanceOf(v: dynamic, c: dynamic): Boolean = caaInstanceOfJs(v, c)

internal val caaInJs: dynamic = js("function (k, o) { return k in o; }")
internal fun caaIn(k: dynamic, o: dynamic): Boolean = caaInJs(k, o)

internal val caaForInJs: dynamic = js("function (o, f) { for (var k in o) f(k); }")
internal fun caaForIn(o: dynamic, f: dynamic) { caaForInJs(o, f) }

internal val caaForEachJs: dynamic = js("function (a, f) { a.forEach(f); }")
internal fun caaForEach(a: dynamic, f: dynamic) { caaForEachJs(a, f) }

internal val caaMapJs: dynamic = js("function (a, f) { return a.map(f); }")
internal fun caaMap(a: dynamic, f: dynamic): dynamic = caaMapJs(a, f)

internal val caaFilterJs: dynamic = js("function (a, f) { return a.filter(f); }")
internal fun caaFilter(a: dynamic, f: dynamic): dynamic = caaFilterJs(a, f)

internal val caaJoinJs: dynamic = js("function (a, s) { return a.join(s); }")
internal fun caaJoin(a: dynamic, s: dynamic): dynamic = caaJoinJs(a, s)

internal val caaSliceJs: dynamic = js("function (s, a, b) { return s.slice(a, b); }")
internal fun caaSlice(s: dynamic, a: dynamic, b: dynamic): dynamic = caaSliceJs(s, a, b)

internal val caaStartsWithJs: dynamic = js("function (s, p) { return s.startsWith(p); }")
internal fun caaStartsWith(s: dynamic, p: dynamic): Boolean = caaStartsWithJs(s, p)

internal val caaRegExpTestJs: dynamic = js(
    "function (p, f, s) { return new RegExp(p, f).test(s); }"
)
internal fun caaRegExpTest(p: dynamic, f: dynamic, s: dynamic): Boolean = caaRegExpTestJs(p, f, s)

internal val caaNewURLJs: dynamic = js("function (u) { return new java.net.URL(u); }")
internal fun caaNewURL(u: dynamic): dynamic = caaNewURLJs(u)

// ---------------- 函数对象 / 动态 this helper ----------------

/** 生成具名函数表达式 `function self(...)`，与旧 API 的 arity/name 对齐。 */
internal val caaSelf0Js: dynamic = js("function (f) { return function self() { return f(self); }; }")
internal val caaSelf3Js: dynamic = js(
    "function (f) { return function self(a, b, c) { return f(self, a, b, c); }; }"
)

/** JSONEdit 的 update 回调依赖动态 this（读取 this.source）。 */
internal val caaThis0Js: dynamic = js("function (f) { return function () { return f(this); }; }")

internal fun caaObj(): dynamic = js("({})")

internal fun caaArr(vararg items: dynamic): dynamic {
    val a = js("[]")
    var i = 0
    while (i < items.size) {
        a.push(items[i])
        i++
    }
    return a
}

internal fun caaParamObj(param: dynamic): dynamic {
    val o = caaObj()
    o.param = param
    return o
}

// ---------------- Android UI helper ----------------

internal val caaDpJs: dynamic = js("function (n) { return n * G.dp; }")
internal fun caaDp(n: Int): dynamic = caaDpJs(n)

internal val caaNewTextViewJs: dynamic = js("function () { return new G.TextView(ctx); }")
internal val caaNewEditTextJs: dynamic = js("function () { return new G.EditText(ctx); }")
internal val caaNewListViewJs: dynamic = js("function () { return new G.ListView(ctx); }")
internal val caaNewLinearLayoutJs: dynamic = js("function () { return new G.LinearLayout(ctx); }")
internal val caaNewScrollViewJs: dynamic = js("function () { return new G.ScrollView(ctx); }")
internal val caaNewTableLayoutJs: dynamic = js("function () { return new G.TableLayout(ctx); }")
internal val caaNewTableRowJs: dynamic = js("function () { return new G.TableRow(ctx); }")
internal val caaNewCheckBoxJs: dynamic = js("function () { return new G.CheckBox(ctx); }")

internal fun caaNewTextView(): dynamic = caaNewTextViewJs()
internal fun caaNewEditText(): dynamic = caaNewEditTextJs()
internal fun caaNewListView(): dynamic = caaNewListViewJs()
internal fun caaNewLinearLayout(): dynamic = caaNewLinearLayoutJs()
internal fun caaNewScrollView(): dynamic = caaNewScrollViewJs()
internal fun caaNewTableLayout(): dynamic = caaNewTableLayoutJs()
internal fun caaNewTableRow(): dynamic = caaNewTableRowJs()
internal fun caaNewCheckBox(): dynamic = caaNewCheckBoxJs()

internal val caaNewAbsListViewParamsJs: dynamic = js(
    "function (w, h) { return new G.AbsListView.LayoutParams(w, h); }"
)
internal val caaNewLinearLayoutParams2Js: dynamic = js(
    "function (w, h) { return new G.LinearLayout.LayoutParams(w, h); }"
)
internal val caaNewLinearLayoutParams3Js: dynamic = js(
    "function (w, h, weight) { return new G.LinearLayout.LayoutParams(w, h, weight); }"
)
internal val caaNewFrameLayoutParamsJs: dynamic = js(
    "function (w, h) { return new G.FrameLayout.LayoutParams(w, h); }"
)
internal val caaNewTableLayoutParamsJs: dynamic = js(
    "function (w, h) { return new G.TableLayout.LayoutParams(w, h); }"
)
internal val caaNewTableRowParams2Js: dynamic = js(
    "function (w, h) { return new G.TableRow.LayoutParams(w, h); }"
)
internal val caaNewTableRowParams3Js: dynamic = js(
    "function (w, h, weight) { return new G.TableRow.LayoutParams(w, h, weight); }"
)

internal fun caaNewAbsListViewParams(w: dynamic, h: dynamic): dynamic =
    caaNewAbsListViewParamsJs(w, h)
internal fun caaNewLinearLayoutParams2(w: dynamic, h: dynamic): dynamic =
    caaNewLinearLayoutParams2Js(w, h)
internal fun caaNewLinearLayoutParams3(w: dynamic, h: dynamic, weight: dynamic): dynamic =
    caaNewLinearLayoutParams3Js(w, h, weight)
internal fun caaNewFrameLayoutParams(w: dynamic, h: dynamic): dynamic =
    caaNewFrameLayoutParamsJs(w, h)
internal fun caaNewTableLayoutParams(w: dynamic, h: dynamic): dynamic =
    caaNewTableLayoutParamsJs(w, h)
internal fun caaNewTableRowParams2(w: dynamic, h: dynamic): dynamic =
    caaNewTableRowParams2Js(w, h)
internal fun caaNewTableRowParams3(w: dynamic, h: dynamic, weight: dynamic): dynamic =
    caaNewTableRowParams3Js(w, h, weight)

internal val caaNewClickListenerJs: dynamic = js(
    "function (f) { return new G.View.OnClickListener({ onClick: f }); }"
)
internal val caaNewItemClickListenerJs: dynamic = js(
    "function (f) { return new G.AdapterView.OnItemClickListener({ onItemClick: f }); }"
)
internal val caaNewCheckedChangeListenerJs: dynamic = js(
    "function (f) { return new G.CompoundButton.OnCheckedChangeListener({ onCheckedChanged: f }); }"
)
internal val caaNewTextWatcherJs: dynamic = js(
    "function (f) { return new G.TextWatcher({ afterTextChanged: f }); }"
)

internal fun caaNewClickListener(f: dynamic): dynamic = caaNewClickListenerJs(f)
internal fun caaNewItemClickListener(f: dynamic): dynamic = caaNewItemClickListenerJs(f)
internal fun caaNewCheckedChangeListener(f: dynamic): dynamic = caaNewCheckedChangeListenerJs(f)
internal fun caaNewTextWatcher(f: dynamic): dynamic = caaNewTextWatcherJs(f)

internal val caaNewSpannableStringBuilderJs: dynamic = js(
    "function (s) { return new G.SpannableStringBuilder(s); }"
)
internal val caaNewForegroundColorSpanJs: dynamic = js(
    "function (c) { return new G.ForegroundColorSpan(c); }"
)

internal fun caaNewSpannableStringBuilder(s: dynamic): dynamic = caaNewSpannableStringBuilderJs(s)
internal fun caaNewForegroundColorSpan(c: dynamic): dynamic = caaNewForegroundColorSpanJs(c)

internal val caaNewRhinoListAdapterJs: dynamic = js(
    "function (a, v, p) { return new RhinoListAdapter(a, v, p); }"
)
internal val caaNewSimpleListAdapterJs: dynamic = js(
    "function (a, m, b, p) { return new SimpleListAdapter(a, m, b, p); }"
)
internal val caaNewFilterListAdapterJs: dynamic = js(
    "function (w) { return new FilterListAdapter(w); }"
)

internal fun caaNewRhinoListAdapter(a: dynamic, v: dynamic, p: dynamic): dynamic =
    caaNewRhinoListAdapterJs(a, v, p)
internal fun caaNewSimpleListAdapter(a: dynamic, m: dynamic, b: dynamic, p: dynamic): dynamic =
    caaNewSimpleListAdapterJs(a, m, b, p)
internal fun caaNewFilterListAdapter(w: dynamic): dynamic = caaNewFilterListAdapterJs(w)

// ---------------- 跨块共用：重置参数 ----------------

/** 选择器 / 组件编辑器共用的「重置参数」：先 onReset() 再关弹窗，异常交给 erp。 */
internal fun caaDialogReset(onReset: dynamic, popup: dynamic) {
    try {
        onReset()
        popup.exit()
    } catch (e: dynamic) {
        js("erp")(e)
    }
}
