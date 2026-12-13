@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

/**
 * CA.Library 的启动必需子集（留在主包，不进 lazy chunk）。
 *
 * 只保留 G.initialize / installBuiltinData / abInitIcon 启动链路会碰到的 API：
 *   - Library manager：仍在 CALibraryModule.kt，本文件不碰；
 *   - Icon：abInitIcon 启动期改写 CA.Icon.default / default0；
 *   - Features / checkFeatures / hasFeature：initializeAfterAgreement 直接用。
 *
 * showDonateDialog 被 LockClasses 在启动期锁定，因此 core 只保留一个委托：
 * 真正的界面实现由 library-views 注入到 Library.__lazy.donate，缺块时只 toast。
 *
 * 其余 UI 拆到 library-man / library-menus / library-views 三块，
 * 布局与 manifest 顺序见 docs/integration.md。
 */

private fun caBuildIcon(api: dynamic): dynamic {
    val icon = clObject()
    icon["default"] = { size: dynamic -> caIconDefault(size) }
    icon.default_old = { size: dynamic -> caIconDefaultOld(size) }
    return icon
}

private fun caIconDefault(size: dynamic): dynamic {
    val w = clMul(clDp(32), size)
    val bmp = js("G.Bitmap").createBitmap(w, w, js("G.Bitmap.Config.ARGB_8888"))
    val cv = clNewCanvas(bmp)
    cv.scale(clDiv(w, 256), clDiv(w, 256))
    val pt = clNewPaint()
    pt.setAntiAlias(true)
    js("IntColor").Paint.setColor(pt, js("Common").theme.go_bgcolor)
    js("IntColor").Paint.setShadowLayer(
        pt, 16, 0, 0, js("Common").theme.go_touchbgcolor
    )
    cv.drawCircle(128, 128, 112, pt)
    pt.setTextSize(128)
    pt.setTypeface(
        js("G.Typeface").create(
            clOr(js("G.Typeface.MONOSPACE"), js("G.Typeface.DEFAULT")),
            js("G.Typeface.BOLD")
        )
    )
    pt.clearShadowLayer()
    val fb = clNewRect()
    val fm = pt.getFontMetrics()
    pt.getTextBounds("CA", 0, 2, fb)
    js("IntColor").Paint.setColor(pt, js("Common").theme.go_textcolor)
    cv.drawText(
        "CA",
        clSub(128, fb.centerX()),
        clSub(128, clDiv(clAdd(fm.descent, fm.ascent), 2)),
        pt
    )
    val frm = clNewFrameLayout()
    val view = clNewImageView()
    view.setImageBitmap(bmp)
    view.setLayoutParams(clNewFrameParams2(w, w))
    frm.addView(view)
    return frm
}

private fun caIconDefaultOld(size: dynamic): dynamic {
    val zp = clMul(js("G.dp"), size)
    val view = clNewTextView()
    view.setText("CA")
    view.setPadding(clMul(5, zp), clMul(5, zp), clMul(5, zp), clMul(5, zp))
    view.setTextSize(clMul(18, size))
    view.setBackgroundColor(js("Common").theme.go_bgcolor)
    view.setTextColor(js("Common").theme.go_textcolor)
    view.setOnTouchListener(clNewTouchListener({ v: dynamic, e: dynamic ->
        try {
            val action = e.getAction()
            if (clLooseEq(action, e.ACTION_DOWN)) {
                v.setBackgroundColor(js("Common").theme.go_touchbgcolor)
                v.setTextColor(js("Common").theme.go_touchtextcolor)
            } else if (clLooseEq(action, e.ACTION_UP) ||
                clLooseEq(action, e.ACTION_CANCEL)
            ) {
                v.setBackgroundColor(js("Common").theme.go_bgcolor)
                v.setTextColor(js("Common").theme.go_textcolor)
            }
            false
        } catch (e: dynamic) {
            js("erp")(e)
            false
        }
    }))
    return view
}

// ---------------- checkFeatures / hasFeature / Features ----------------

private fun caCheckFeatures(api: dynamic) {
    clForIn(api.Features, { i: dynamic ->
        api.Features[i].flag = api.Library.checkPackVer(api.Features[i])
        js("undefined")
    })
}

private fun caHasFeature(api: dynamic, feature: dynamic): Boolean {
    return clLooseEq(api.Features[feature].flag, 0)
}

private fun caBuildFeatures(): dynamic {
    val features = clObject()
    val enableCommand = clObject()
    enableCommand.minSupportVer = "0.16"
    features.enableCommand = enableCommand

    val enableCommandBlock = clObject()
    enableCommandBlock.minSupportVer = "1.0.5"
    features.enableCommandBlock = enableCommandBlock

    val enableLocalCoord = clObject()
    enableLocalCoord.minSupportVer = "1.2"
    features.enableLocalCoord = enableLocalCoord

    val version11 = clObject()
    version11.minSupportVer = "1.1"
    version11.maxSupportVer = "1.1.*"
    features.version_1_1 = version11
    return features
}

// ---------------- 安装（core） ----------------

/** 缺 UI 块时的保底提示；调用方可能来自首次启动，失败也不能打断调用链。 */
private fun caLazyUiMissing(feature: dynamic): dynamic {
    try {
        js("Common").toast("模块尚未加载：" + feature)
    } catch (e: dynamic) {
        // 提示失败也不能影响调用方
    }
    return js("undefined")
}

/**
 * UI API 的启动占位。
 *
 * 三块 UI lazy chunk 加载后分别覆盖这些方法；缺任意一块时调用只 toast，
 * 不会因为属性不存在或对象被替换而抛错。这些方法都挂在同一个 CA 对象上，
 * 不创建新对象、不替换 api.Library 的身份。
 */
fun installCaLibraryStub(api: dynamic) {
    api.showSourceMan = { caLazyUiMissing("showSourceMan") }
    api.showLibraryMan = { _cb: dynamic -> caLazyUiMissing("showLibraryMan") }
    api.showOnlineLib = { _cb: dynamic -> caLazyUiMissing("showOnlineLib") }
    api.showModeChooser = { _cb: dynamic -> caLazyUiMissing("showModeChooser") }
    api.showManageBgImage = { _cb: dynamic -> caLazyUiMissing("showManageBgImage") }
    api.showIconChooser = { _cb: dynamic, _dismiss: dynamic ->
        caLazyUiMissing("showIconChooser")
    }
    api.customIcon = { _p: dynamic, size: dynamic, _preview: dynamic ->
        // CAIcon 刷新时会直接 addView 返回值；缺块时退回默认图标，避免空视图。
        val icon = api.Icon
        if (clTruthy(icon)) icon.default(size) else caLazyUiMissing("customIcon")
    }
    api.drawQRCode = { _b: dynamic, _c: dynamic, _d: dynamic -> js("undefined") }
    api.showDonateDialog = { _s: dynamic, _d: dynamic ->
        caLazyUiMissing("showDonateDialog")
    }
}

/**
 * 启动必需实现：Icon / Features / checkFeatures / hasFeature。
 *
 * 同时建立 `Library.__lazy` 这个 chunk 间桥（menus / donate 两个槽），
 * 它是 Library 对象上的新属性，不替换 Library 本身，也不覆盖被 lock 的方法。
 */
fun installCaLibraryCore(api: dynamic) {
    val lib = api.Library
    if (clTruthy(lib)) {
        // 幂等：installLazy 可能被外部再调一次，不能把 chunk 已登记的实现清掉。
        if (!clTruthy(lib.__lazy)) {
            val lazy = clObject()
            lazy.menus = js("null")
            lazy.donate = js("null")
            lib.__lazy = lazy
        }
    }

    api.Icon = caBuildIcon(api)
    api.checkFeatures = {
        caCheckFeatures(api)
        js("undefined")
    }
    api.hasFeature = { feature: dynamic -> caHasFeature(api, feature) }
    api.Features = caBuildFeatures()

    // showDonateDialog 在 LockClasses 里被 lockProperty 锁成不可写；这里先挂委托，
    // library-views 加载后把实现写进 Library.__lazy.donate，公开方法身份保持不变。
    api.showDonateDialog = clSelf1Js { self: dynamic, donateMethods: dynamic ->
        val lazy = api.Library.__lazy
        val impl = if (clTruthy(lazy)) lazy.donate else js("null")
        if (clTruthy(impl)) {
            impl(self, donateMethods)
        } else {
            caLazyUiMissing("showDonateDialog")
        }
        js("undefined")
    }
}
