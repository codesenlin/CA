@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

/**
 * batch-core lazy chunk 的提示部分：SpecialTips / getTip。
 *
 * 安装入口 installCaBatchCore 在 CABatchUi.kt（与本文件同块编译）；
 * 缺块时 CA.kt 的 installCaBatchStub 提供空数组 / 空串降级。
 */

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
