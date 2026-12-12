@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

/**
 * CALibrary 三个 lazy chunk 的共享 helper（JS 语义 / Android 视图构造 / 具名函数包装）。
 *
 * 与 intellisense / batch / settings 的 common 层同构：每个 chunk 各编一份，
 * production DCE 只保留本块真正用到的 helper，块间没有共享状态，也没有链接期依赖。
 * 这些名字只给同包的 library chunk 文件用，统一 `internal`；`cl` 前缀避免和
 * CACore.kt / CAMain.kt 里同名的 file-private `ca*` helper 冲突。
 */

internal val clTruthyJs: dynamic = js("function (v) { return !!v; }")
internal fun clTruthy(v: dynamic): Boolean = clTruthyJs(v)

internal val clLengthJs: dynamic = js("function (v) { return v.length | 0; }")
internal fun clLength(v: dynamic): Int = clLengthJs(v)

internal val clStringJs: dynamic = js("function (v) { return String(v); }")
internal fun clString(v: dynamic): dynamic = clStringJs(v)

internal val clLooseEqJs: dynamic = js("function (a, b) { return a == b; }")
internal fun clLooseEq(a: dynamic, b: dynamic): Boolean = clLooseEqJs(a, b)

internal val clLooseNeJs: dynamic = js("function (a, b) { return a != b; }")
internal fun clLooseNe(a: dynamic, b: dynamic): Boolean = clLooseNeJs(a, b)

internal val clLtJs: dynamic = js("function (a, b) { return a < b; }")
internal fun clLt(a: dynamic, b: dynamic): Boolean = clLtJs(a, b)

internal val clGtJs: dynamic = js("function (a, b) { return a > b; }")
internal fun clGt(a: dynamic, b: dynamic): Boolean = clGtJs(a, b)

internal val clGeJs: dynamic = js("function (a, b) { return a >= b; }")
internal fun clGe(a: dynamic, b: dynamic): Boolean = clGeJs(a, b)

internal val clAddJs: dynamic = js("function (a, b) { return a + b; }")
internal fun clAdd(a: dynamic, b: dynamic): dynamic = clAddJs(a, b)

internal val clSubJs: dynamic = js("function (a, b) { return a - b; }")
internal fun clSub(a: dynamic, b: dynamic): dynamic = clSubJs(a, b)

internal val clMulJs: dynamic = js("function (a, b) { return a * b; }")
internal fun clMul(a: dynamic, b: dynamic): dynamic = clMulJs(a, b)

internal val clDivJs: dynamic = js("function (a, b) { return a / b; }")
internal fun clDiv(a: dynamic, b: dynamic): dynamic = clDivJs(a, b)

internal val clOrJs: dynamic = js("function (a, b) { return a || b; }")
internal fun clOr(a: dynamic, b: dynamic): dynamic = clOrJs(a, b)

internal val clAndJs: dynamic = js("function (a, b) { return a && b; }")
internal fun clAnd(a: dynamic, b: dynamic): dynamic = clAndJs(a, b)

internal val clIsNaNRawJs: dynamic = js("function (v) { return isNaN(v); }")
internal fun clIsNaN(v: dynamic): Boolean = clIsNaNRawJs(v)

internal val clInJs: dynamic = js("function (k, o) { return k in o; }")
internal fun clIn(k: dynamic, o: dynamic): Boolean = clInJs(k, o)

internal val clInstanceOfJs: dynamic = js("function (v, c) { return v instanceof c; }")
internal fun clInstanceOf(v: dynamic, c: dynamic): Boolean = clInstanceOfJs(v, c)

internal val clObjectKeysJs: dynamic = js("function (o) { return Object.keys(o); }")
internal fun clObjectKeys(o: dynamic): dynamic = clObjectKeysJs(o)

internal val clForInJs: dynamic = js("function (o, f) { for (var i in o) f(i); }")
internal fun clForIn(o: dynamic, f: dynamic) {
    clForInJs(o, f)
}

internal val clJsonStringifyJs: dynamic = js("function (v, r, s) { return JSON.stringify(v, r, s); }")
internal fun clJsonStringify(v: dynamic, r: dynamic, s: dynamic): dynamic = clJsonStringifyJs(v, r, s)

internal val clDateParseJs: dynamic = js("function (v) { return Date.parse(v); }")
internal fun clDateParse(v: dynamic): dynamic = clDateParseJs(v)

internal val clDpJs: dynamic = js("function (n) { return n * G.dp; }")
internal fun clDp(n: Int): dynamic = clDpJs(n)

internal val clGetMinecraftVersionJs: dynamic = js("function () { return getMinecraftVersion(); }")
internal fun clGetMinecraftVersion(): dynamic = clGetMinecraftVersionJs()

internal val clNewDateLocaleStringJs: dynamic = js("function () { return new Date().toLocaleString(); }")
internal fun clNewDateLocaleString(): dynamic = clNewDateLocaleStringJs()

internal val clRandomUuidJs: dynamic = js("function () { return String(java.util.UUID.randomUUID().toString()); }")
internal fun clRandomUuid(): dynamic = clRandomUuidJs()

internal val clThrowJs: dynamic = js("function (m) { throw m; }")
internal fun clThrow(m: dynamic) {
    clThrowJs(m)
}

internal val clCtxJs: dynamic = js("function () { return ctx; }")
internal fun clCtx(): dynamic = clCtxJs()

internal val clNewIntegerJs: dynamic = js("function (v) { return new java.lang.Integer(v); }")
internal fun clNewInteger(v: dynamic): dynamic = clNewIntegerJs(v)

/** 与 QR 码逐位读取保持一致的 Java byte 运算。 */
internal val clQrPixelJs: dynamic = js(
    "function (bytes, p) {" +
        " return !!(bytes[p >> 3] & new java.lang.Integer(1 << (p & 7)).byteValue());" +
        "}"
)
internal fun clQrPixel(bytes: dynamic, p: dynamic): Boolean = clQrPixelJs(bytes, p)

internal val clNewFile1Js: dynamic = js("function (p) { return new java.io.File(p); }")
internal fun clNewFile1(p: dynamic): dynamic = clNewFile1Js(p)

internal val clNewIntentJs: dynamic = js("function (a) { return new android.content.Intent(a); }")
internal fun clNewIntent(action: dynamic): dynamic = clNewIntentJs(action)

internal val clNewShortcutIntentJs: dynamic = js(
    "function () {" +
        " return new android.content.Intent(\"com.xero.ca.DEBUG_EXEC\")" +
        "  .setComponent(new android.content.ComponentName(ctx.getPackageName(), \"com.xero.ca.MainActivity\"))" +
        "  .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);" +
        "}"
)
internal fun clNewShortcutIntent(): dynamic = clNewShortcutIntentJs()

internal val clNewViewIntentJs: dynamic = js(
    "function (uri) {" +
        " return new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(uri))" +
        "  .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);" +
        "}"
)
internal fun clNewViewIntent(uri: dynamic): dynamic = clNewViewIntentJs(uri)

/** 旧壳子/启动器上 createShortcut 失败时使用的系统快捷方式接口。 */
internal val clCreatePinnedShortcutJs: dynamic = js(
    "function (name, intent) {" +
        " var mgr = ctx.getSystemService(ctx.SHORTCUT_SERVICE);" +
        " var si = new android.content.pm.ShortcutInfo.Builder(ctx, name)" +
        "  .setShortLabel(name).setLongLabel(name).setIntent(intent)" +
        "  .setIcon(android.graphics.drawable.Icon.createWithResource(ctx, com.xero.ca.R.mipmap.icon_small))" +
        "  .build();" +
        " mgr.requestPinShortcut(si, null);" +
        "}"
)
internal fun clCreatePinnedShortcut(name: dynamic, intent: dynamic) {
    clCreatePinnedShortcutJs(name, intent)
}

// ---------------- UI 构造 helper ----------------

internal val clNewLinearLayoutJs: dynamic = js("function () { return new G.LinearLayout(ctx); }")
internal val clNewFrameLayoutJs: dynamic = js("function () { return new G.FrameLayout(ctx); }")
internal val clNewTextViewJs: dynamic = js("function () { return new G.TextView(ctx); }")
internal val clNewImageViewJs: dynamic = js("function () { return new G.ImageView(ctx); }")
internal val clNewListViewJs: dynamic = js("function () { return new G.ListView(ctx); }")
internal val clNewGridViewJs: dynamic = js("function () { return new G.GridView(ctx); }")
internal val clNewScrollViewJs: dynamic = js("function () { return new G.ScrollView(ctx); }")
internal val clNewCanvasJs: dynamic = js("function (b) { return new G.Canvas(b); }")
internal val clNewPaintJs: dynamic = js("function () { return new G.Paint(); }")
internal val clNewPaintWithJs: dynamic = js("function (p) { return new G.Paint(p); }")
internal val clNewRectJs: dynamic = js("function () { return new G.Rect(); }")
internal val clNewColorDrawableJs: dynamic = js("function (c) { return new G.ColorDrawable(c); }")
internal val clNewAbsParamsJs: dynamic = js(
    "function (w, h) { return new G.AbsListView.LayoutParams(w, h); }"
)
internal val clNewLinearParams2Js: dynamic = js(
    "function (w, h) { return new G.LinearLayout.LayoutParams(w, h); }"
)
internal val clNewLinearParams3Js: dynamic = js(
    "function (w, h, wt) { return new G.LinearLayout.LayoutParams(w, h, wt); }"
)
internal val clNewFrameParams2Js: dynamic = js(
    "function (w, h) { return new G.FrameLayout.LayoutParams(w, h); }"
)
internal val clNewClickListenerJs: dynamic = js(
    "function (f) { return new G.View.OnClickListener({ onClick: f }); }"
)
internal val clNewLongClickListenerJs: dynamic = js(
    "function (f) { return new G.View.OnLongClickListener({ onLongClick: f }); }"
)
internal val clNewTouchListenerJs: dynamic = js(
    "function (f) { return new G.View.OnTouchListener({ onTouch: f }); }"
)
internal val clNewItemClickListenerJs: dynamic = js(
    "function (f) { return new G.AdapterView.OnItemClickListener({ onItemClick: f }); }"
)
internal val clNewHeaderDecodedListenerJs: dynamic = js(
    "function (f) { return new G.ImageDecoder.OnHeaderDecodedListener({ onHeaderDecoded: f }); }"
)
internal val clNewPopupPageJs: dynamic = js(
    "function (v, n) { return new PopupPage(v, n); }"
)
internal val clNewSimpleListAdapter5Js: dynamic = js(
    "function (a, b, c, d, e) { return new SimpleListAdapter(a, b, c, d, e); }"
)
internal val clSimpleGetControllerJs: dynamic = js(
    "function (a) { return SimpleListAdapter.getController(a); }"
)
internal val clNewRhinoListAdapterJs: dynamic = js(
    "function (a, v) { return new RhinoListAdapter(a, v); }"
)

internal fun clNewLinearLayout(): dynamic = clNewLinearLayoutJs()
internal fun clNewFrameLayout(): dynamic = clNewFrameLayoutJs()
internal fun clNewTextView(): dynamic = clNewTextViewJs()
internal fun clNewImageView(): dynamic = clNewImageViewJs()
internal fun clNewListView(): dynamic = clNewListViewJs()
internal fun clNewGridView(): dynamic = clNewGridViewJs()
internal fun clNewScrollView(): dynamic = clNewScrollViewJs()
internal fun clNewCanvas(bitmap: dynamic): dynamic = clNewCanvasJs(bitmap)
internal fun clNewPaint(): dynamic = clNewPaintJs()
internal fun clNewPaintWith(paint: dynamic): dynamic = clNewPaintWithJs(paint)
internal fun clNewRect(): dynamic = clNewRectJs()
internal fun clNewColorDrawable(color: dynamic): dynamic = clNewColorDrawableJs(color)
internal fun clNewAbsParams(w: dynamic, h: dynamic): dynamic = clNewAbsParamsJs(w, h)
internal fun clNewLinearParams2(w: dynamic, h: dynamic): dynamic = clNewLinearParams2Js(w, h)
internal fun clNewLinearParams3(w: dynamic, h: dynamic, weight: dynamic): dynamic =
    clNewLinearParams3Js(w, h, weight)
internal fun clNewFrameParams2(w: dynamic, h: dynamic): dynamic = clNewFrameParams2Js(w, h)
internal fun clNewClickListener(f: dynamic): dynamic = clNewClickListenerJs(f)
internal fun clNewLongClickListener(f: dynamic): dynamic = clNewLongClickListenerJs(f)
internal fun clNewTouchListener(f: dynamic): dynamic = clNewTouchListenerJs(f)
internal fun clNewItemClickListener(f: dynamic): dynamic = clNewItemClickListenerJs(f)
internal fun clNewHeaderDecodedListener(f: dynamic): dynamic = clNewHeaderDecodedListenerJs(f)
internal fun clNewPopupPage(view: dynamic, name: dynamic): dynamic = clNewPopupPageJs(view, name)
internal fun clNewSimpleListAdapter5(
    arr: dynamic, maker: dynamic, binder: dynamic, params: dynamic, readOnly: dynamic
): dynamic = clNewSimpleListAdapter5Js(arr, maker, binder, params, readOnly)
internal fun clSimpleGetController(adapter: dynamic): dynamic = clSimpleGetControllerJs(adapter)
internal fun clNewRhinoListAdapter(arr: dynamic, maker: dynamic): dynamic =
    clNewRhinoListAdapterJs(arr, maker)

internal fun clObject(): dynamic = js("({})")
internal fun clEmptyArray(): dynamic = js("[]")
internal fun clArray(vararg items: dynamic): dynamic {
    val a = js("[]")
    var i = 0
    while (i < items.size) {
        a.push(items[i])
        i++
    }
    return a
}

// ---------------- 具名函数 / 动态 this helper ----------------

/** function self() */
internal val clSelf0Js: dynamic = js("function (f) { return function self() { f(self); }; }")
/** function self(a) */
internal val clSelf1Js: dynamic = js("function (f) { return function self(a) { f(self, a); }; }")
/** function self(a, b) */
internal val clSelf2Js: dynamic = js("function (f) { return function self(a, b) { f(self, a, b); }; }")

/** function (a) { ... }, 并把调用时的真实 this 作为第一个参数传给 Kotlin。 */
internal val clThis1Js: dynamic = js("function (f) { return function (a) { return f(this, a); }; }")
/** function (a, b) { ... }, 并把调用时的真实 this 作为第一个参数传给 Kotlin。 */
internal val clThis2Js: dynamic = js("function (f) { return function (a, b) { return f(this, a, b); }; }")

internal fun clMenuItem(text: dynamic, onclick: dynamic): dynamic {
    val o = clObject()
    o.text = text
    o.onclick = onclick
    return o
}

internal fun clMenuItemHidden(text: dynamic, hidden: dynamic, onclick: dynamic): dynamic {
    val o = clObject()
    o.text = text
    o.hidden = hidden
    o.onclick = onclick
    return o
}

internal fun clMenuGap(gap: dynamic): dynamic {
    val o = clObject()
    o.gap = gap
    return o
}


internal val clParseIntJs: dynamic = js("function (v) { return parseInt(v); }")
internal fun clParseInt(v: dynamic): dynamic = clParseIntJs(v)
