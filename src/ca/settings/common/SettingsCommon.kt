@file:Suppress("LocalVariableName")

package ca.kotlin.ca.settings

/**
 * settings 七块拆分的公共层：JS 语义 / Android UI helper、通用设置项工厂、
 * 跨块页面注册表（CaSettings.pages）与缺块占位。
 *
 * 说明见 docs/settings-implementation.md 与 docs/settings-split-plan.md。
 * 本文件在七个 chunk 里各编译一份：helper 层的 `js(...)` val 会被 Kotlin/JS 收进
 * 同一个文件级初始化函数，无法按使用情况裁剪（方案 §1.3），所以每块固定背这份体积。
 * 顶层声明统一改成 internal：Kotlin 的 private 是文件级，拆文件后同模块各块仍要能引用。
 */

// ---------------- JS 语义 helper ----------------

internal val casTruthyJs: dynamic = js("function (v) { return !!v; }")
internal fun casTruthy(v: dynamic): Boolean = casTruthyJs(v)

internal val casBoolJs: dynamic = js("function (v) { return Boolean(v); }")
internal fun casBool(v: dynamic): Boolean = casBoolJs(v)

internal val casStringJs: dynamic = js("function (v) { return String(v); }")
internal fun casString(v: dynamic): dynamic = casStringJs(v)

internal val casStartsWithJs: dynamic = js("function (s, p) { return s.startsWith(p); }")
internal fun casStartsWith(s: dynamic, p: dynamic): Boolean = casStartsWithJs(s, p)

internal val casAddJs: dynamic = js("function (a, b) { return a + b; }")
internal fun casAdd(a: dynamic, b: dynamic): dynamic = casAddJs(a, b)

internal val casSubJs: dynamic = js("function (a, b) { return a - b; }")
internal fun casSub(a: dynamic, b: dynamic): dynamic = casSubJs(a, b)

internal val casMulJs: dynamic = js("function (a, b) { return a * b; }")
internal fun casMul(a: dynamic, b: dynamic): dynamic = casMulJs(a, b)

internal val casDivJs: dynamic = js("function (a, b) { return a / b; }")
internal fun casDiv(a: dynamic, b: dynamic): dynamic = casDivJs(a, b)

internal val casNegJs: dynamic = js("function (v) { return -v; }")
internal fun casNeg(v: dynamic): dynamic = casNegJs(v)

internal val casAbsJs: dynamic = js("function (v) { return Math.abs(v); }")
internal fun casAbs(v: dynamic): dynamic = casAbsJs(v)

internal val casBitOrJs: dynamic = js("function (a, b) { return a | b; }")
internal fun casBitOr(a: dynamic, b: dynamic): dynamic = casBitOrJs(a, b)

// 所有 length 统一走 `| 0`，兼容 Rhino 的 Java 数组/包装对象。
internal val casLengthJs: dynamic = js("function (v) { return v.length | 0; }")
internal fun casLength(v: dynamic): Int = casLengthJs(v)

internal val casLooseEqJs: dynamic = js("function (a, b) { return a == b; }")
internal fun casLooseEq(a: dynamic, b: dynamic): Boolean = casLooseEqJs(a, b)

internal val casLooseNeJs: dynamic = js("function (a, b) { return a != b; }")
internal fun casLooseNe(a: dynamic, b: dynamic): Boolean = casLooseNeJs(a, b)

internal val casLtJs: dynamic = js("function (a, b) { return a < b; }")
internal fun casLt(a: dynamic, b: dynamic): Boolean = casLtJs(a, b)

internal val casGtJs: dynamic = js("function (a, b) { return a > b; }")
internal fun casGt(a: dynamic, b: dynamic): Boolean = casGtJs(a, b)

internal val casLeJs: dynamic = js("function (a, b) { return a <= b; }")
internal fun casLe(a: dynamic, b: dynamic): Boolean = casLeJs(a, b)

internal val casGeJs: dynamic = js("function (a, b) { return a >= b; }")
internal fun casGe(a: dynamic, b: dynamic): Boolean = casGeJs(a, b)

internal val casInJs: dynamic = js("function (k, o) { return k in o; }")
internal fun casIn(k: dynamic, o: dynamic): Boolean = casInJs(k, o)

internal val casIsArrayJs: dynamic = js("function (v) { return Array.isArray(v); }")
internal fun casIsArray(v: dynamic): Boolean = casIsArrayJs(v)

internal val casIsNaNRawJs: dynamic = js("function (v) { return isNaN(v); }")
internal fun casIsNaN(v: dynamic): Boolean = casIsNaNRawJs(v)

internal val casParseIntJs: dynamic = js("function (v) { return parseInt(v); }")
internal fun casParseInt(v: dynamic): dynamic = casParseIntJs(v)

internal val casDpJs: dynamic = js("function (n) { return n * G.dp; }")
internal fun casDp(n: Int): dynamic = casDpJs(n)

internal val casOrJs: dynamic = js("function (a, b) { return a || b; }")
internal fun casOr(a: dynamic, b: dynamic): dynamic = casOrJs(a, b)

internal val casThrowJs: dynamic = js("function (m) { throw m; }")
internal fun casThrow(m: dynamic) {
    casThrowJs(m)
}

/** 保留回调里的真实 this（设置项的 get/set/current/hidden/onclick 依赖它）。 */
internal val casThis0Js: dynamic = js("function (f) { return function () { return f(this); }; }")
internal val casThis1Js: dynamic = js("function (f) { return function (a) { return f(this, a); }; }")

/** 生成具名函数表达式 `function self(...)`，与旧 API 的 arity/name 对齐。 */
internal val casSelf0Js: dynamic = js("function (f) { return function self() { f(self); }; }")
internal val casSelf1Js: dynamic = js("function (f) { return function self(o) { f(self, o); }; }")

/** 丢弃 Kotlin Unit 返回值，保持旧 API 返回 undefined。 */
internal val casVoid0Js: dynamic = js("function (f) { return function () { f(); }; }")
internal val casVoid1Js: dynamic = js("function (f) { return function (a) { f(a); }; }")

/** function touch(v, e) { ... }：状态挂在 OnTouchListener 的函数对象上。 */
internal val casTouchFactoryJs: dynamic = js(
    "function (impl) { var self = function touch(v, e) { return impl(self, v, e); }; return self; }"
)

internal val casUrlObjJs: dynamic = js("function (u) { return { url: u }; }")
internal fun casUrlObj(u: dynamic): dynamic = casUrlObjJs(u)

internal fun casObj(): dynamic = js("({})")

internal fun casArray(vararg items: dynamic): dynamic {
    val a = js("[]")
    var i = 0
    while (i < items.size) {
        a.push(items[i])
        i++
    }
    return a
}

// ---------------- Android UI helper ----------------

internal val casNewLinearLayoutJs: dynamic = js("function () { return new G.LinearLayout(ctx); }")
internal val casNewFrameLayoutJs: dynamic = js("function () { return new G.FrameLayout(ctx); }")
internal val casNewTextViewJs: dynamic = js("function () { return new G.TextView(ctx); }")
internal val casNewImageViewJs: dynamic = js("function () { return new G.ImageView(ctx); }")
internal val casNewListViewJs: dynamic = js("function () { return new G.ListView(ctx); }")
internal val casNewScrollViewJs: dynamic = js("function () { return new G.ScrollView(ctx); }")
internal val casNewLinearParams2Js: dynamic = js(
    "function (w, h) { return new G.LinearLayout.LayoutParams(w, h); }"
)
internal val casNewLinearParams3Js: dynamic = js(
    "function (w, h, weight) { return new G.LinearLayout.LayoutParams(w, h, weight); }"
)
internal val casNewFrameParams2Js: dynamic = js(
    "function (w, h) { return new G.FrameLayout.LayoutParams(w, h); }"
)
internal val casNewFrameParams3Js: dynamic = js(
    "function (w, h, gravity) { return new G.FrameLayout.LayoutParams(w, h, gravity); }"
)
internal val casNewAbsParamsJs: dynamic = js(
    "function (w, h) { return new G.AbsListView.LayoutParams(w, h); }"
)
internal val casNewTranslate4Js: dynamic = js(
    "function (a, b, c, d) { return new G.TranslateAnimation(a, b, c, d); }"
)
internal val casNewDecelerateJs: dynamic = js(
    "function (v) { return new G.DecelerateInterpolator(v); }"
)
internal val casNewAccelerateJs: dynamic = js(
    "function (v) { return new G.AccelerateInterpolator(v); }"
)
internal val casNewClickListenerJs: dynamic = js(
    "function (f) { return new G.View.OnClickListener({ onClick: f }); }"
)
internal val casNewLongClickListenerJs: dynamic = js(
    "function (f) { return new G.View.OnLongClickListener({ onLongClick: f }); }"
)
internal val casNewTouchListenerJs: dynamic = js(
    "function (f) { return new G.View.OnTouchListener({ onTouch: f }); }"
)
internal val casNewItemClickListenerJs: dynamic = js(
    "function (f) { return new G.AdapterView.OnItemClickListener({ onItemClick: f }); }"
)
internal val casNewItemLongClickListenerJs: dynamic = js(
    "function (f) { return new G.AdapterView.OnItemLongClickListener({ onItemLongClick: f }); }"
)
internal val casNewAnimationListenerJs: dynamic = js(
    "function (f) { return new G.Animation.AnimationListener({ onAnimationEnd: f }); }"
)
internal val casNewPopupPageJs: dynamic = js(
    "function (v, n) { return new PopupPage(v, n); }"
)
internal val casNewPopupWindowJs: dynamic = js(
    "function (v, n) { return new PopupWindow(v, n); }"
)
internal val casNewSimpleListAdapterJs: dynamic = js(
    "function (a, m, b) { return new SimpleListAdapter(a, m, b); }"
)
internal val casSimpleGetControllerJs: dynamic = js(
    "function (a) { return SimpleListAdapter.getController(a); }"
)
internal val casNewFile1Js: dynamic = js("function (p) { return new java.io.File(p); }")
internal val casNewFile2Js: dynamic = js("function (p, n) { return new java.io.File(p, n); }")
internal val casNewBundleJs: dynamic = js("function () { return new android.os.Bundle(); }")
internal val casNewViewIntentJs: dynamic = js(
    "function () { return new android.content.Intent(android.content.Intent.ACTION_VIEW); }"
)

internal fun casNewLinearLayout(): dynamic = casNewLinearLayoutJs()
internal fun casNewFrameLayout(): dynamic = casNewFrameLayoutJs()
internal fun casNewTextView(): dynamic = casNewTextViewJs()
internal fun casNewImageView(): dynamic = casNewImageViewJs()
internal fun casNewListView(): dynamic = casNewListViewJs()
internal fun casNewScrollView(): dynamic = casNewScrollViewJs()
internal fun casNewLinearParams2(w: dynamic, h: dynamic): dynamic = casNewLinearParams2Js(w, h)
internal fun casNewLinearParams3(w: dynamic, h: dynamic, weight: dynamic): dynamic =
    casNewLinearParams3Js(w, h, weight)
internal fun casNewFrameParams2(w: dynamic, h: dynamic): dynamic = casNewFrameParams2Js(w, h)
internal fun casNewFrameParams3(w: dynamic, h: dynamic, gravity: dynamic): dynamic =
    casNewFrameParams3Js(w, h, gravity)
internal fun casNewAbsParams(w: dynamic, h: dynamic): dynamic = casNewAbsParamsJs(w, h)
internal fun casNewTranslate4(a: dynamic, b: dynamic, c: dynamic, d: dynamic): dynamic =
    casNewTranslate4Js(a, b, c, d)
internal fun casNewDecelerate(v: dynamic): dynamic = casNewDecelerateJs(v)
internal fun casNewAccelerate(v: dynamic): dynamic = casNewAccelerateJs(v)
internal fun casNewClickListener(f: dynamic): dynamic = casNewClickListenerJs(f)
internal fun casNewLongClickListener(f: dynamic): dynamic = casNewLongClickListenerJs(f)
internal fun casNewTouchListener(f: dynamic): dynamic = casNewTouchListenerJs(f)
internal fun casNewItemClickListener(f: dynamic): dynamic = casNewItemClickListenerJs(f)
internal fun casNewItemLongClickListener(f: dynamic): dynamic = casNewItemLongClickListenerJs(f)
internal fun casNewAnimationListener(f: dynamic): dynamic = casNewAnimationListenerJs(f)
internal fun casNewPopupPage(v: dynamic, n: dynamic): dynamic = casNewPopupPageJs(v, n)
internal fun casNewPopupWindow(v: dynamic, n: dynamic): dynamic = casNewPopupWindowJs(v, n)
internal fun casNewSimpleListAdapter(a: dynamic, m: dynamic, b: dynamic): dynamic =
    casNewSimpleListAdapterJs(a, m, b)
internal fun casSimpleGetController(a: dynamic): dynamic = casSimpleGetControllerJs(a)
internal fun casNewFile1(p: dynamic): dynamic = casNewFile1Js(p)
internal fun casNewFile2(p: dynamic, n: dynamic): dynamic = casNewFile2Js(p, n)
internal fun casNewBundle(): dynamic = casNewBundleJs()
internal fun casNewViewIntent(): dynamic = casNewViewIntentJs()

// ---------------- 性能 / 兼容性支持判断 helper（performance 与 appearance 块共用） ----------------

internal fun casAndroidSdk(): Int = try {
    js("ScriptInterface").getAndroidSdk() as Int
} catch (e: dynamic) {
    0
}

internal fun casAnalyticsSupported(): Boolean = try {
    casTruthy(js("ScriptInterface").isAnalyticsSupported())
} catch (e: dynamic) {
    false
}

internal fun casPerformanceStatus(available: Boolean, reason: String): String =
    if (available) "状态：可用" else "不可用：$reason"

internal fun casExtensionSupported(name: String): Boolean = try {
    casTruthy(js("ScriptInterface")[name]())
} catch (e: dynamic) {
    false
}
internal fun casPrimaryAbi(): String = try {
    casString(js("ScriptInterface").getPrimaryAbi())
} catch (e: dynamic) {
    ""
}

internal fun casJavaClassAvailable(name: String): Boolean = try {
    casTruthy(js("ScriptInterface").isJavaClassAvailable(name))
} catch (e: dynamic) {
    false
}

internal fun casCHelperAbiSupported(): Boolean {
    val abi = casPrimaryAbi()
    val sdk = casAndroidSdk()
    return when {
        abi.startsWith("riscv") -> sdk >= 37
        abi.contains("arm") || abi.contains("x86") -> sdk >= 23
        else -> false
    }
}

internal fun casCHelperRuntimeAvailable(): Boolean =
    casCHelperAbiSupported() && try {
        casTruthy(js("ScriptInterface").isCHelperAvailable()) &&
            casTruthy(js("ScriptInterface").isCHelperNativeAvailable())
    } catch (e: dynamic) {
        false
    }

// ---------------- 通用设置项工厂（space / nav / tag） ----------------

internal fun casSpaceItem(height: Int): dynamic {
    val o = casObj()
    o.type = "space"
    o.height = casDp(height)
    return o
}

internal fun casNavItem(name: dynamic, description: dynamic, onclick: dynamic): dynamic {
    val o = casObj()
    o.name = name
    if (casTruthy(description)) o.description = description
    o.type = "custom"
    o.onclick = onclick
    return o
}

internal fun casTagItem(name: dynamic): dynamic {
    val o = casObj()
    o.name = name
    o.type = "tag"
    return o
}

// ---------------- 通用设置项：文本 / 布尔 ----------------

internal fun casTextItem(text: dynamic): dynamic {
    val o = casObj()
    o.text = text
    return o
}

internal fun casBoolSettingsItem(id: dynamic, name: dynamic, description: dynamic, self: dynamic): dynamic {
    val o = casObj()
    o.id = id
    o.name = name
    if (casTruthy(description)) o.description = description
    o.type = "boolean"
    o.get = self.getsettingbool
    o.set = self.setsettingbool
    return o
}

// ---------------- 跨 chunk 桥：页面注册表 / 缺块占位 ----------------

/**
 * 设置子页注册表：挂在宿主全局（Rhino 下是 MapScript.global）的 `CaSettings.pages` 上。
 * 每块启动时把本块的 builder 注册进来；根页只在打开设置时按名字取。
 * 用 `||` 取或建，所以块间加载顺序不敏感（只要 installCaSettings 先于第一次打开设置）。
 */
internal fun casSettingsRegistry(): dynamic =
    js("(function () { var g = (typeof MapScript !== 'undefined' ? MapScript.global : globalThis); return g.CaSettings || (g.CaSettings = { pages: {} }); })()")

/** 根页按名字取子页 builder；对应 chunk 缺载时降级成空页 + 日志，不影响其它页。 */
internal fun casSettingsPage(name: String, api: dynamic, self: dynamic): dynamic {
    val builder = casSettingsRegistry().pages[name]
    if (!casTruthy(builder)) {
        val err = js("new Error('settings page chunk not loaded')")
        err.message = casAdd(err.message, casAdd(": ", name))
        try {
            js("erp")(err)
        } catch (e: dynamic) {
        }
        return casArray()
    }
    return builder(api, self)
}

/** 占位 API 实现：所属 chunk 未加载时 toast + 日志，避免 undefined is not a function。 */
internal fun casSettingsMissing(name: String) {
    try {
        js("Common").toast(casAdd("设置模块尚未加载：", name))
    } catch (e: dynamic) {
    }
    val err = js("new Error('settings chunk not loaded')")
    err.message = casAdd(err.message, casAdd(": ", name))
    try {
        js("erp")(err)
    } catch (e: dynamic) {
    }
}
