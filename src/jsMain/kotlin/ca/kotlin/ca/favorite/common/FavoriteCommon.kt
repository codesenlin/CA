@file:Suppress("LocalVariableName")

package ca.kotlin.ca.favorite.common

import ca.kotlin.core.*

import ca.kotlin.core.*

internal val cafTruthyJs: dynamic = js("function (v) { return !!v; }")
internal fun cafTruthy(v: dynamic): Boolean = cafTruthyJs(v)

internal val cafLooseEqJs: dynamic = js("function (a, b) { return a == b; }")
internal fun cafLooseEq(a: dynamic, b: dynamic): Boolean = cafLooseEqJs(a, b)

internal val cafNotNullJs: dynamic = js("function (v) { return v != null; }")
internal fun cafNotNull(v: dynamic): Boolean = cafNotNullJs(v)

internal val cafOrJs: dynamic = js("function (a, b) { return a || b; }")
internal fun cafOr(a: dynamic, b: dynamic): dynamic = cafOrJs(a, b)

internal val cafStringJs: dynamic = js("function (v) { return String(v); }")
internal fun cafString(v: dynamic): dynamic = cafStringJs(v)

// 所有 length 统一走 `| 0`，兼容 Rhino 的 Java 数组/包装对象。
internal val cafLengthJs: dynamic = js("function (v) { return v.length | 0; }")
internal fun cafLength(v: dynamic): Int = cafLengthJs(v)

internal val cafSetLengthJs: dynamic = js("function (a, n) { a.length = n; }")
internal fun cafSetLength(a: dynamic, n: Int) {
    cafSetLengthJs(a, n)
}

internal val cafNegJs: dynamic = js("function (v) { return -v; }")
internal fun cafNeg(v: dynamic): dynamic = cafNegJs(v)

internal val cafAbsJs: dynamic = js("function (v) { return Math.abs(v); }")
internal fun cafAbs(v: dynamic): dynamic = cafAbsJs(v)

internal val cafMulJs: dynamic = js("function (a, b) { return a * b; }")
internal fun cafMul(a: dynamic, b: dynamic): dynamic = cafMulJs(a, b)

internal val cafDpJs: dynamic = js("function (n) { return n * G.dp; }")
internal fun cafDp(n: Int): dynamic = cafDpJs(n)

internal val cafDepthDpJs: dynamic = js("function (d) { return (1 + d) * 15 * G.dp; }")
internal fun cafDepthDp(depth: dynamic): dynamic = cafDepthDpJs(depth)

internal val cafNewArrayJs: dynamic = js("function (n) { return new Array(n); }")
internal fun cafNewArray(n: Int): dynamic = cafNewArrayJs(n)

internal val cafArray1Js: dynamic = js("function (a) { return [a]; }")
internal fun cafArray1(a: dynamic): dynamic = cafArray1Js(a)

internal val cafThrowJs: dynamic = js("function (m) { throw m; }")
internal fun cafThrow(m: dynamic) {
    cafThrowJs(m)
}

internal val cafJsonParseJs: dynamic = js("function (s) { return JSON.parse(s); }")
internal fun cafJsonParse(s: dynamic): dynamic = cafJsonParseJs(s)

internal val cafJsonStringifyJs: dynamic = js("function (v) { return JSON.stringify(v, null, 4); }")
internal fun cafJsonStringify(v: dynamic): dynamic = cafJsonStringifyJs(v)

internal val cafIsArrayJs: dynamic = js("function (v) { return Array.isArray(v); }")
internal fun cafIsArray(v: dynamic): Boolean = cafIsArrayJs(v)

/** 保留回调里的真实 this（原实现有 `this.folder` 的用法）。 */
internal val cafThisJs: dynamic = js("function (f) { return function () { f(this); }; }")

/** 生成具名函数表达式 `function self(...)`，与旧 API 的 arity/name 对齐。 */
internal val cafSelf0Js: dynamic = js("function (f) { return function self() { f(self); }; }")
internal val cafSelf1Js: dynamic = js("function (f) { return function self(o) { f(self, o); }; }")
internal val cafSelf2Js: dynamic = js("function (f) { return function self(a, b) { f(self, a, b); }; }")

/** 丢弃 Kotlin Unit 返回值，保持旧 API/回调返回 undefined。 */
internal val cafVoid0Js: dynamic = js("function (f) { return function () { f(); }; }")
internal val cafVoid1Js: dynamic = js("function (f) { return function (a) { f(a); }; }")
internal val cafVoid2Js: dynamic = js("function (f) { return function (a, b) { f(a, b); }; }")

// ---------------- Android UI helper ----------------

internal val cafNewLinearLayoutJs: dynamic = js("function () { return new G.LinearLayout(ctx); }")
internal val cafNewFrameLayoutJs: dynamic = js("function () { return new G.FrameLayout(ctx); }")
internal val cafNewTextViewJs: dynamic = js("function () { return new G.TextView(ctx); }")
internal val cafNewEditTextJs: dynamic = js("function () { return new G.EditText(ctx); }")
internal val cafNewListViewJs: dynamic = js("function () { return new G.ListView(ctx); }")
internal val cafNewImageViewJs: dynamic = js("function () { return new G.ImageView(ctx); }")
internal val cafNewCheckBoxJs: dynamic = js("function () { return new G.CheckBox(ctx); }")
internal val cafNewHorizontalScrollViewJs: dynamic = js("function () { return new G.HorizontalScrollView(ctx); }")
internal val cafNewFrameLayoutParamsJs: dynamic = js(
    "function (w, h) { return new G.FrameLayout.LayoutParams(w, h); }"
)
internal val cafNewLinearLayoutParamsJs: dynamic = js(
    "function (w, h) { return new G.LinearLayout.LayoutParams(w, h); }"
)
internal val cafNewWeightedLayoutParamsJs: dynamic = js(
    "function (w, h, weight) { return new G.LinearLayout.LayoutParams(w, h, weight); }"
)
internal val cafNewAbsListViewParamsJs: dynamic = js(
    "function (w, h) { return new G.AbsListView.LayoutParams(w, h); }"
)
internal val cafNewLayoutChangeListenerJs: dynamic = js(
    "function (f) { return new G.View.OnLayoutChangeListener({ onLayoutChange: f }); }"
)
internal val cafNewTouchListenerJs: dynamic = js(
    "function (f) { return new G.View.OnTouchListener({ onTouch: f }); }"
)
internal val cafNewClickListenerJs: dynamic = js(
    "function (f) { return new G.View.OnClickListener({ onClick: f }); }"
)
internal val cafNewItemClickListenerJs: dynamic = js(
    "function (f) { return new G.AdapterView.OnItemClickListener({ onItemClick: f }); }"
)
internal val cafNewCheckedChangeListenerJs: dynamic = js(
    "function (f) { return new G.CompoundButton.OnCheckedChangeListener({ onCheckedChanged: f }); }"
)
internal val cafNewPopupPageJs: dynamic = js(
    "function (v, n) { return new PopupPage(v, n); }"
)
internal val cafNewSimpleListAdapterJs: dynamic = js(
    "function (a, m, b) { return new SimpleListAdapter(a, m, b); }"
)
internal val cafNewExpandableListAdapterJs: dynamic = js(
    "function (a, gc, im, ib, gm, gb, p) { return new ExpandableListAdapter(a, gc, im, ib, gm, gb, p); }"
)
internal val cafNewTranslateAnimationJs: dynamic = js(
    "function (a, b, c, d, e, f, g, h) { return new G.TranslateAnimation(a, b, c, d, e, f, g, h); }"
)
internal val cafNewDecelerateInterpolatorJs: dynamic = js(
    "function (f) { return new G.DecelerateInterpolator(f); }"
)

internal fun cafNewLinearLayout(): dynamic = cafNewLinearLayoutJs()
internal fun cafNewFrameLayout(): dynamic = cafNewFrameLayoutJs()
internal fun cafNewTextView(): dynamic = cafNewTextViewJs()
internal fun cafNewEditText(): dynamic = cafNewEditTextJs()
internal fun cafNewListView(): dynamic = cafNewListViewJs()
internal fun cafNewImageView(): dynamic = cafNewImageViewJs()
internal fun cafNewCheckBox(): dynamic = cafNewCheckBoxJs()
internal fun cafNewHorizontalScrollView(): dynamic = cafNewHorizontalScrollViewJs()
internal fun cafNewFrameLayoutParams(w: dynamic, h: dynamic): dynamic = cafNewFrameLayoutParamsJs(w, h)
internal fun cafNewLinearLayoutParams(w: dynamic, h: dynamic): dynamic = cafNewLinearLayoutParamsJs(w, h)
internal fun cafNewWeightedLayoutParams(w: dynamic, h: dynamic, weight: dynamic): dynamic =
    cafNewWeightedLayoutParamsJs(w, h, weight)
internal fun cafNewAbsListViewParams(w: dynamic, h: dynamic): dynamic = cafNewAbsListViewParamsJs(w, h)
internal fun cafNewLayoutChangeListener(f: dynamic): dynamic = cafNewLayoutChangeListenerJs(f)
internal fun cafNewTouchListener(f: dynamic): dynamic = cafNewTouchListenerJs(f)
internal fun cafNewClickListener(f: dynamic): dynamic = cafNewClickListenerJs(f)
internal fun cafNewItemClickListener(f: dynamic): dynamic = cafNewItemClickListenerJs(f)
internal fun cafNewCheckedChangeListener(f: dynamic): dynamic = cafNewCheckedChangeListenerJs(f)
internal fun cafNewPopupPage(v: dynamic, n: dynamic): dynamic = cafNewPopupPageJs(v, n)
internal fun cafNewSimpleListAdapter(a: dynamic, m: dynamic, b: dynamic): dynamic =
    cafNewSimpleListAdapterJs(a, m, b)
internal fun cafNewExpandableListAdapter(
    a: dynamic,
    gc: dynamic,
    im: dynamic,
    ib: dynamic,
    gm: dynamic,
    gb: dynamic,
    p: dynamic
): dynamic = cafNewExpandableListAdapterJs(a, gc, im, ib, gm, gb, p)
internal fun cafNewTranslateAnimation(
    a: dynamic,
    b: dynamic,
    c: dynamic,
    d: dynamic,
    e: dynamic,
    f: dynamic,
    g: dynamic,
    h: dynamic
): dynamic = cafNewTranslateAnimationJs(a, b, c, d, e, f, g, h)
internal fun cafNewDecelerateInterpolator(f: dynamic): dynamic = cafNewDecelerateInterpolatorJs(f)


internal fun cafSelectionSelectAll(self: dynamic) {
    var i = 0
    while (i < cafLength(self.selection)) {
        self.selection[i] = true
        i++
    }
    if (cafTruthy(self.adapter)) self.adapter.notifyChange()
    self.refreshBar()
}

internal fun cafSelectionInvert(self: dynamic) {
    var i = 0
    while (i < cafLength(self.selection)) {
        self.selection[i] = !cafTruthy(self.selection[i])
        i++
    }
    if (cafTruthy(self.adapter)) self.adapter.notifyChange()
    self.refreshBar()
}

internal fun cafSelectionClear(self: dynamic) {
    var i = 0
    while (i < cafLength(self.selection)) {
        self.selection[i] = false
        i++
    }
    if (cafTruthy(self.adapter)) self.adapter.notifyChange()
    self.refreshBar()
}

internal fun cafPushAction(actions: dynamic, type: Int, text: String, action: dynamic) {
    val o = js("({})")
    o.type = type
    o.text = text
    o.action = action
    actions.push(o)
}

internal fun cafAddActionView(self: dynamic, o: dynamic) {
    val b = cafNewTextView()
    b.setLayoutParams(cafNewLinearLayoutParams(-2, -1))
    b.setText(o.text)
    b.setGravity(js("G.Gravity.CENTER"))
    b.setPadding(cafDp(5), cafDp(5), cafDp(5), cafDp(5))
    js("Common").applyStyle(b, "button_highlight", 2)
    b.setOnClickListener(cafNewClickListener({ v: dynamic ->
        try {
            o.action()
        } catch (e: dynamic) {
            js("erp")(e)
        }
    }))
    o.view = b
    self.bar.addView(b)
}
