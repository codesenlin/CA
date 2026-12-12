@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

/**
 * IntelliSense lazy 块的共享 helper（JS 语义 / 正则 / 宿主桥）。
 *
 * 与 batch/settings 的 common 层同构：每个 lazy chunk 各编一份，DCE 只保留本块
 * 真正用到的 helper，因此块与块之间没有共享状态，也没有链接期依赖。
 * 这些名字只给同包 chunk 文件用，统一 `internal`。
 */

// ---------------- JS 语义 helper ----------------

internal val iiTruthyJs: dynamic = js("function (v) { return !!v; }")
internal fun iiTruthy(v: dynamic): Boolean = iiTruthyJs(v)

internal val iiLengthJs: dynamic = js("function (v) { return v.length | 0; }")
internal fun iiLength(v: dynamic): Int = iiLengthJs(v)

internal val iiStringJs: dynamic = js("function (v) { return String(v); }")
internal fun iiString(v: dynamic): dynamic = iiStringJs(v)

internal val iiTypeofJs: dynamic = js("function (v) { return typeof v; }")
internal fun iiTypeof(v: dynamic): dynamic = iiTypeofJs(v)

internal val iiLooseEqJs: dynamic = js("function (a, b) { return a == b; }")
internal fun iiLooseEq(a: dynamic, b: dynamic): Boolean = iiLooseEqJs(a, b)

internal val iiLooseNeJs: dynamic = js("function (a, b) { return a != b; }")
internal fun iiLooseNe(a: dynamic, b: dynamic): Boolean = iiLooseNeJs(a, b)

internal val iiStrictEqJs: dynamic = js("function (a, b) { return a === b; }")
internal fun iiStrictEq(a: dynamic, b: dynamic): Boolean = iiStrictEqJs(a, b)

internal val iiStrictNeJs: dynamic = js("function (a, b) { return a !== b; }")
internal fun iiStrictNe(a: dynamic, b: dynamic): Boolean = iiStrictNeJs(a, b)

internal val iiInJs: dynamic = js("function (k, o) { return k in o; }")
internal fun iiIn(k: dynamic, o: dynamic): Boolean = iiInJs(k, o)

internal val iiInstanceOfJs: dynamic = js("function (v, c) { return v instanceof c; }")
internal fun iiInstanceOf(v: dynamic, c: dynamic): Boolean = iiInstanceOfJs(v, c)

internal val iiIsArrayJs: dynamic = js("function (v) { return Array.isArray(v); }")
internal fun iiIsArray(v: dynamic): Boolean = iiIsArrayJs(v)

internal val iiIsNaNJs: dynamic = js("function (v) { return isNaN(v); }")
internal fun iiIsNaN(v: dynamic): Boolean = iiIsNaNJs(v)

internal val iiIsUndefinedJs: dynamic = js("function (v) { return v === undefined; }")
internal fun iiIsUndefined(v: dynamic): Boolean = iiIsUndefinedJs(v)

internal val iiAndJs: dynamic = js("function (a, b) { return a && b; }")
internal fun iiAnd(a: dynamic, b: dynamic): dynamic = iiAndJs(a, b)

internal val iiOrJs: dynamic = js("function (a, b) { return a || b; }")
internal fun iiOr(a: dynamic, b: dynamic): dynamic = iiOrJs(a, b)

internal val iiNotJs: dynamic = js("function (v) { return !v; }")
internal fun iiNot(v: dynamic): dynamic = iiNotJs(v)

internal val iiAddJs: dynamic = js("function (a, b) { return a + b; }")
internal fun iiAdd(a: dynamic, b: dynamic): dynamic = iiAddJs(a, b)

internal val iiSubJs: dynamic = js("function (a, b) { return a - b; }")
internal fun iiSub(a: dynamic, b: dynamic): dynamic = iiSubJs(a, b)

internal val iiMulJs: dynamic = js("function (a, b) { return a * b; }")
internal fun iiMul(a: dynamic, b: dynamic): dynamic = iiMulJs(a, b)

internal val iiDivJs: dynamic = js("function (a, b) { return a / b; }")
internal fun iiDiv(a: dynamic, b: dynamic): dynamic = iiDivJs(a, b)

internal val iiNegJs: dynamic = js("function (v) { return -v; }")
internal fun iiNeg(v: dynamic): dynamic = iiNegJs(v)

internal val iiLtJs: dynamic = js("function (a, b) { return a < b; }")
internal fun iiLt(a: dynamic, b: dynamic): Boolean = iiLtJs(a, b)

internal val iiLeJs: dynamic = js("function (a, b) { return a <= b; }")
internal fun iiLe(a: dynamic, b: dynamic): Boolean = iiLeJs(a, b)

internal val iiGtJs: dynamic = js("function (a, b) { return a > b; }")
internal fun iiGt(a: dynamic, b: dynamic): Boolean = iiGtJs(a, b)

internal val iiGeJs: dynamic = js("function (a, b) { return a >= b; }")
internal fun iiGe(a: dynamic, b: dynamic): Boolean = iiGeJs(a, b)

internal val iiMinJs: dynamic = js("function (a, b) { return Math.min(a, b); }")
internal fun iiMin(a: dynamic, b: dynamic): dynamic = iiMinJs(a, b)

internal val iiMaxJs: dynamic = js("function (a, b) { return Math.max(a, b); }")
internal fun iiMax(a: dynamic, b: dynamic): dynamic = iiMaxJs(a, b)

internal val iiObjectKeysJs: dynamic = js("function (o) { return Object.keys(o); }")
internal fun iiKeys(o: dynamic): dynamic = iiObjectKeysJs(o)

/** for...in 的键快照；保留原实现包含继承属性的语义。 */
internal val iiForInKeysJs: dynamic = js(
    "function (o) { var a = []; for (var k in o) a.push(k); return a; }"
)
internal fun iiForInKeys(o: dynamic): dynamic = iiForInKeysJs(o)

internal val iiHasOwnJs: dynamic = js("function (o, k) { return o.hasOwnProperty(k); }")
internal fun iiHasOwn(o: dynamic, k: dynamic): Boolean = iiHasOwnJs(o, k)

/** 原 procParams 里未声明的 t2 实际是全局变量；显式读写 globalThis.t2 保留该行为。 */
internal val iiSetGlobalT2Js: dynamic = js("function (v) { globalThis.t2 = v; }")
internal val iiGetGlobalT2Js: dynamic = js("function () { return globalThis.t2; }")

internal val iiSortCountDescJs: dynamic = js("function (a, b) { return b.count - a.count; }")
internal val iiSortOffsetAscJs: dynamic = js("function (a, b) { return a.offset - b.offset; }")

internal fun iiObject(): dynamic = js("({})")

internal fun iiArray(): dynamic = js("[]")

internal fun iiArrayOf(vararg items: dynamic): dynamic {
    val a = js("[]")
    var i = 0
    while (i < items.size) {
        a.push(items[i])
        i++
    }
    return a
}

internal fun iiDescription(msg: dynamic): dynamic {
    val o = iiObject()
    o.description = msg
    return o
}

// ---------------- 字符串 helper ----------------

internal val iiSliceJs: dynamic = js("function (s, a, b) { return s.slice(a, b); }")
internal fun iiSlice(s: dynamic, a: dynamic, b: dynamic): dynamic = iiSliceJs(s, a, b)

internal val iiSliceFromJs: dynamic = js("function (s, a) { return s.slice(a); }")
internal fun iiSliceFrom(s: dynamic, a: dynamic): dynamic = iiSliceFromJs(s, a)

internal val iiSubstringJs: dynamic = js("function (s, a, b) { return s.substring(a, b); }")
internal fun iiSubstring(s: dynamic, a: dynamic, b: dynamic): dynamic = iiSubstringJs(s, a, b)

internal val iiSubstringFromJs: dynamic = js("function (s, a) { return s.substring(a); }")
internal fun iiSubstringFrom(s: dynamic, a: dynamic): dynamic = iiSubstringFromJs(s, a)

internal val iiCharAtJs: dynamic = js("function (s, i) { return s.charAt(i); }")
internal fun iiCharAt(s: dynamic, i: dynamic): dynamic = iiCharAtJs(s, i)

internal val iiIndexOfJs: dynamic = js("function (s, x) { return s.indexOf(x); }")
internal fun iiIndexOf(s: dynamic, x: dynamic): dynamic = iiIndexOfJs(s, x)

internal val iiLastIndexOfJs: dynamic = js("function (s, x) { return s.lastIndexOf(x); }")
internal fun iiLastIndexOf(s: dynamic, x: dynamic): dynamic = iiLastIndexOfJs(s, x)

internal val iiStartsWithJs: dynamic = js("function (s, p) { return s.startsWith(p); }")
internal fun iiStartsWith(s: dynamic, p: dynamic): Boolean = iiStartsWithJs(s, p)

internal val iiEndsWithJs: dynamic = js("function (s, p) { return s.endsWith(p); }")
internal fun iiEndsWith(s: dynamic, p: dynamic): Boolean = iiEndsWithJs(s, p)

internal val iiTrimJs: dynamic = js("function (s) { return s.trim(); }")
internal fun iiTrim(s: dynamic): dynamic = iiTrimJs(s)

internal val iiSplitJs: dynamic = js("function (s, d) { return s.split(d); }")
internal fun iiSplit(s: dynamic, d: dynamic): dynamic = iiSplitJs(s, d)

internal val iiJoinJs: dynamic = js("function (a, s) { return a.join(s); }")
internal fun iiJoin(a: dynamic, s: dynamic): dynamic = iiJoinJs(a, s)

internal val iiConcat2Js: dynamic = js("function (a, b) { return a.concat(b); }")
internal fun iiConcat2(a: dynamic, b: dynamic): dynamic = iiConcat2Js(a, b)

internal val iiConcat3Js: dynamic = js("function (a, b, c) { return a.concat(b, c); }")
internal fun iiConcat3(a: dynamic, b: dynamic, c: dynamic): dynamic = iiConcat3Js(a, b, c)

/** 原实现里反复出现的 `search(" ") < 0 ? ps : ps.slice(0, search(" "))`。 */
internal val iiFirstTokenJs: dynamic = js(
    "function (s) { return s.search(\" \") < 0 ? s : s.slice(0, s.search(\" \")); }"
)
internal fun iiFirstToken(s: dynamic): dynamic = iiFirstTokenJs(s)

internal val iiFloorJoin3Js: dynamic = js(
    "function (a, b, c) { return [Math.floor(a), Math.floor(b), Math.floor(c)].join(\" \"); }"
)
internal fun iiFloorJoin3(a: dynamic, b: dynamic, c: dynamic): dynamic = iiFloorJoin3Js(a, b, c)

// ---------------- 正则 helper ----------------

internal val iiExecCmdJs: dynamic = js(
    """function (s) { return /^(\/)?(\S*)(\s+)?(.*)/.exec(s); }"""
)

internal val iiTestWs01Js: dynamic = js(
    """function (s) { return /^\s?$/.test(s); }"""
)

internal val iiLeadingWsLengthJs: dynamic = js(
    """function (s) { return /^\s*/.exec(s)[0].length; }"""
)
internal fun iiLeadingWsLength(s: dynamic): dynamic = iiLeadingWsLengthJs(s)

internal val iiExecPositionTagJs: dynamic = js(
    """function (s) { return /(\S*)\s*(\S*)\s*(\S*)/.exec(s); }"""
)

internal val iiExecSelectorJs: dynamic = js(
    """function (s) { return /^@(p|e|a|r|s|)(\[)?([^\s\]]*)(\])?(\s)?/.exec(s); }"""
)

internal val iiTestPlayerNameJs: dynamic = js(
    """function (s) { return /^[^@\^~]*$/.test(s); }"""
)

internal val iiTestNumPairJs: dynamic = js(
    """function (s) { return /^(\+|-)?(\d*\.)?\d+$/.test(s); }"""
)

internal val iiExecSelectorPairJs: dynamic = js(
    """function (s) { return /^([^\=]+)(\=)(.*)$/.exec(s); }"""
)

internal val iiExecSelectorNumJs: dynamic = js(
    """function (s) { return /^(\+|-)?(\d*\.)?\d*$/.exec(s); }"""
)

internal val iiExecSelectorPartialJs: dynamic = js(
    """function (s) { return /^([^\=]*)(\=)?(.*)$/.exec(s); }"""
)

internal val iiTestInvertedJs: dynamic = js(
    """function (s) { return s.search(/^!/) == 0; }"""
)

internal val iiTestUintJs: dynamic = js(
    """function (s) { return /^\d*$/.test(s); }"""
)

internal val iiTestIntJs: dynamic = js(
    """function (s) { return /^(\+|-)?\d*$/.test(s); }"""
)

internal val iiExecFloatJs: dynamic = js(
    """function (s) { return /^(\+|-)?(\d*\.)?(\d)*$/.exec(s); }"""
)

internal val iiExecRelativeJs: dynamic = js(
    """function (s) { return /^(~)?((\+|-)?(\d*\.)?(\d)*)$/.exec(s); }"""
)

internal val iiTestCoordValueJs: dynamic = js(
    """function (s) { return /^(\+|-)?(\d*\.)?\d+$/.test(s); }"""
)

internal val iiExecCoordLocalJs: dynamic = js(
    """function (s) { return /^(?:(\^)((\+|-)?(\d*\.)?\d*))?$/.exec(s); }"""
)

internal val iiExecCoordJs: dynamic = js(
    """function (s) { return /^(~)?((\+|-)?(\d*\.)?\d*)$/.exec(s); }"""
)

internal val iiExecPosition3Js: dynamic = js(
    """function (s) { return /^\S+\s+\S+\s+\S+/.exec(s); }"""
)

internal val iiSplitWsJs: dynamic = js(
    """function (s) { return s.split(/\s+/); }"""
)

internal val iiRemoveSnippetJs: dynamic = js(
    """function (s) { return s.replace(/\$\d+/g, ""); }"""
)

internal val iiEscapeSelectorValueJs: dynamic = js(
    """function (s) { return s.replace(/\\/g, '\\\\').replace(/"/g, '\\"'); }"""
)

internal val iiNewRegExpExecJs: dynamic = js(
    "function (p, s) { return new RegExp(p, \"\").exec(s); }"
)
internal fun iiNewRegExpExec(p: dynamic, s: dynamic): dynamic = iiNewRegExpExecJs(p, s)

internal val iiRegExpTestJs: dynamic = js(
    "function (p, s) { return new RegExp(p, \"\").test(s); }"
)
internal fun iiRegExpTest(p: dynamic, s: dynamic): Boolean = iiRegExpTestJs(p, s)

// ---------------- 全局对象 / 构造 helper ----------------

internal val iiAccelDefinedJs: dynamic = js(
    "function () { return typeof Accel !== 'undefined'; }"
)
internal fun iiAccelDefined(): Boolean = iiAccelDefinedJs()

internal val iiAccelAvailableJs: dynamic = js(
    "function () { return Accel.available(); }"
)
internal fun iiAccelAvailable(): dynamic = iiAccelAvailableJs()

internal val iiAccelMatchCommandNamesJs: dynamic = js(
    "function (t, s) { return Accel.matchCommandNames(t, s); }"
)
internal fun iiAccelMatchCommandNames(t: dynamic, s: dynamic): dynamic =
    iiAccelMatchCommandNamesJs(t, s)

internal val iiQuickAccelDefinedJs: dynamic = js(
    "function () { return typeof QuickAccel !== 'undefined'; }"
)
internal fun iiQuickAccelDefined(): Boolean = iiQuickAccelDefinedJs()

internal val iiQuickAccelMatchCommandNamesJs: dynamic = js(
    "function (t, s) { return QuickAccel.matchCommandNames(t, s); }"
)
internal fun iiQuickAccelMatchCommandNames(t: dynamic, s: dynamic): dynamic =
    iiQuickAccelMatchCommandNamesJs(t, s)

internal val iiAccelClassifyArrayJs: dynamic = js(
    "function (t, ps) { return Accel.classifyArray(t, ps); }"
)
internal fun iiAccelClassifyArray(t: dynamic, ps: dynamic): dynamic = iiAccelClassifyArrayJs(t, ps)

internal val iiAccelClassifyJs: dynamic = js(
    "function (keys, descs, ps) { return Accel.classify(keys, descs, ps); }"
)
internal fun iiAccelClassify(keys: dynamic, descs: dynamic, ps: dynamic): dynamic =
    iiAccelClassifyJs(keys, descs, ps)

internal val iiAccelMatchStringJs: dynamic = js(
    "function (ps, a, r) { return Accel.matchString(ps, a, r); }"
)
internal fun iiAccelMatchString(ps: dynamic, a: dynamic, r: dynamic): dynamic =
    iiAccelMatchStringJs(ps, a, r)

internal val iiMcAvailableJs: dynamic = js(
    "function () { return MCAdapter.available(); }"
)
internal fun iiMcAvailable(): dynamic = iiMcAvailableJs()

internal val iiMcGetInfoJs: dynamic = js(
    "function (k) { return MCAdapter.getInfo(k); }"
)
internal fun iiMcGetInfo(k: dynamic): dynamic = iiMcGetInfoJs(k)

internal val iiMcApplySenseJs: dynamic = js(
    "function (t) { MCAdapter.applySense(t); }"
)
internal fun iiMcApplySense(t: dynamic) {
    iiMcApplySenseJs(t)
}

internal val iiJsonLanguageServiceJs: dynamic = js(
    "function (o) { return JSONLanguageService.getLanguageService(o); }"
)
internal fun iiJsonLanguageService(o: dynamic): dynamic = iiJsonLanguageServiceJs(o)

internal val iiTextDocumentCreateJs: dynamic = js(
    "function (uri, lang, v, text) { return JSONLanguageService.TextDocument.create(uri, lang, v, text); }"
)
internal fun iiTextDocumentCreate(uri: dynamic, lang: dynamic, v: dynamic, text: dynamic): dynamic =
    iiTextDocumentCreateJs(uri, lang, v, text)

internal val iiFindNodeAtOffsetJs: dynamic = js(
    "function (root, off, b) { return JSONLanguageService.findNodeAtOffset(root, off, b); }"
)
internal fun iiFindNodeAtOffset(root: dynamic, off: dynamic, b: dynamic): dynamic =
    iiFindNodeAtOffsetJs(root, off, b)

internal val iiLogEJs: dynamic = js("function (m) { Log.e(m); }")
internal fun iiLogE(m: dynamic) {
    iiLogEJs(m)
}

internal val iiThrowNewErrorJs: dynamic = js("function (m) { throw new Error(m); }")
internal fun iiThrowNewError(m: dynamic) {
    iiThrowNewErrorJs(m)
}

internal val iiNewSpannableStringBuilderJs: dynamic = js(
    "function () { return new G.SpannableStringBuilder(); }"
)
internal val iiNewSpannableStringBuilder1Js: dynamic = js(
    "function (s) { return new G.SpannableStringBuilder(s); }"
)
internal val iiNewSpannableStringJs: dynamic = js(
    "function (s) { return new G.SpannableString(s); }"
)
internal val iiNewForegroundColorSpanJs: dynamic = js(
    "function (c) { return new G.ForegroundColorSpan(c); }"
)
internal val iiNewTranslate8Js: dynamic = js(
    "function (a, b, c, d, e, f, g, h) { return new G.TranslateAnimation(a, b, c, d, e, f, g, h); }"
)
internal val iiNewTextViewJs: dynamic = js(
    "function () { return new G.TextView(ctx); }"
)
internal val iiNewListViewJs: dynamic = js(
    "function () { return new G.ListView(ctx); }"
)
internal val iiNewAbsParamsJs: dynamic = js(
    "function (w, h) { return new G.AbsListView.LayoutParams(w, h); }"
)
internal val iiNewFrameParams2Js: dynamic = js(
    "function (w, h) { return new G.FrameLayout.LayoutParams(w, h); }"
)
internal val iiNewRectJs: dynamic = js(
    "function () { return new G.Rect(); }"
)
internal val iiNewItemClickListenerJs: dynamic = js(
    "function (f) { return new G.AdapterView.OnItemClickListener({ onItemClick: f }); }"
)
internal val iiNewItemLongClickListenerJs: dynamic = js(
    "function (f) { return new G.AdapterView.OnItemLongClickListener({ onItemLongClick: f }); }"
)
internal val iiNewLayoutChangeListenerJs: dynamic = js(
    "function (f) { return new G.View.OnLayoutChangeListener({ onLayoutChange: f }); }"
)
internal val iiNewSimpleListAdapter5Js: dynamic = js(
    "function (a, b, c, d, e) { return new SimpleListAdapter(a, b, c, d, e); }"
)
internal val iiSimpleGetControllerJs: dynamic = js(
    "function (a) { return SimpleListAdapter.getController(a); }"
)
internal val iiToastMakeTextJs: dynamic = js(
    "function (c, t, d) { return G.Toast.makeText(c, t, d); }"
)
internal val iiUiJs: dynamic = js("function (f) { return G.ui(f); }")
internal val iiPostJs: dynamic = js("function (v, f) { return v.post(f); }")
internal val iiNewUrlJs: dynamic = js("function (s) { return new java.net.URL(s); }")
internal val iiOpenWikiJs: dynamic = js(
    "function (url) {" +
        // 拆成两步：Kotlin/JS 的 js() 生成器会把 new Intent(...).addFlags(...)
        // 重排成 new (Intent(...).addFlags)(...)，这里显式保留先构造再加 flag 的顺序。
        " var intent = new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url));" +
        " intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);" +
        " AndroidBridge.startActivity(intent);" +
        "}"
)
internal val iiShowWebViewDialogJs: dynamic = js(
    "function (url) { Common.showWebViewDialog({ url: url }); }"
)
internal val iiDpJs: dynamic = js("function (n) { return n * G.dp; }")
internal fun iiDp(n: dynamic): dynamic = iiDpJs(n)

/** 原 show 里的 `function self()`：状态挂在函数对象上，arity 0。 */
internal val iiShowFactoryJs: dynamic = js(
    "function (impl) { var self = function self() { return impl(self); }; return self; }"
)

/** 原 callDelay 里的 `function self(s)`：pool 挂在函数对象上，arity 1。 */
internal val iiCallDelayFactoryJs: dynamic = js(
    "function (impl) { var self = function self(s) { return impl(self, s); }; return self; }"
)

/** 原 getSchemaByContext 的 `this && this.library && ... || []` 短路语义。 */
internal val iiStateListJs: dynamic = js(
    "function (api, type) { return api && api.library && api.library.states && api.library.states[type] || []; }"
)
internal fun iiStateList(api: dynamic, type: dynamic): dynamic = iiStateListJs(api, type)

