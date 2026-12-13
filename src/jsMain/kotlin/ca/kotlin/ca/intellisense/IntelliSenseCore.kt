@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

/**
 * intellisense core 块：proc 管线 + 参数标签/selector/position + matchString。
 *
 * 原 `CAIntelliSenseModule.kt` 单块 126 KiB，超过 Rhino ClassCompiler 的 65,535 B
 * 常量池上限，无法成 jar。按「API 接缝」拆成 core / param / ui 三块后，三块共用
 * `IntelliSenseCommon.kt`，跨块调用一律走 `CA.IntelliSense` 上的方法
 * （原实现本来就用 `api.xxx`），因此各自可独立编译、独立 jar。
 *
 * 安装语义：启动期 CA.kt 已挂占位对象；这里直接在同一个对象上补齐字段与本块方法，
 * 保持对象身份（initLibrary 写入的 `library` 和外部持有的引用都不会丢）。
 */

// ---------------- callDelay / apply / proc ----------------

private fun iiCallDelay(self: dynamic, s: dynamic): dynamic {
    val mode = js("CA").settings.iiMode
    if (iiLooseNe(mode, 2) && iiLooseNe(mode, 3)) return js("undefined")
    if (!iiTruthy(self.pool)) {
        self.pool = js("java.util.concurrent.Executors").newCachedThreadPool()
        self.pool.setMaximumPoolSize(1)
        self.pool.setRejectedExecutionHandler(
            js("new java.util.concurrent.ThreadPoolExecutor.DiscardPolicy()")
        )
    }
    self.pool.execute({
        js("CA").IntelliSense.proc(s)
        js("undefined")
    })
    return js("undefined")
}

private fun iiApply(api: dynamic): dynamic {
    return if (iiTruthy(api.ui)) api.show.apply(api) else js("undefined")
}

private fun iiProc(api: dynamic, s: dynamic): dynamic {
    try {
        val mode = js("CA").settings.iiMode
        if ((iiLooseNe(mode, 2) && iiLooseNe(mode, 3)) || iiTruthy(js("CA").Library.loadingStatus)) {
            return js("undefined")
        }
        if (iiLooseEq(api.commandText, s)) return js("undefined")
        api.commandText = s
        val r = api.procCmd(s)
        api.source = r.source
        api.cmdname = r.cmdname
        api.hasSlash = r.hasSlash
        api.strParam = r.strParam
        api.input = r.input
        api.output = r.output
        api.help = r.help
        api.prompt = r.prompt
        api.patterns = r.patterns
        // 应用更改
        api.apply()
    } catch (e: dynamic) {
        js("erp")(e, true)
        js("Common").showTextDialog(
            iiAdd(
                iiAdd("当前命令库解析出错。\n", e),
                if (iiInstanceOf(e, js("Error"))) iiAdd("\n堆栈：\n", e.stack) else ""
            )
        )
    }
    return js("undefined")
}

private fun iiProcCmd(api: dynamic, s: dynamic): dynamic {
    var ca: dynamic
    var t: dynamic
    var pp: dynamic

    // 分析命令结构 - 拆分
    val c = iiExecCmdJs(s)
    // c = [匹配文本, 是否存在/, 命令名称, 是否存在命令名称后的空格, 命令参数]
    if (!iiTruthy(c)) return js("undefined")

    val r = iiObject()
    r.source = c[0]
    r.cmdname = c[2]
    r.hasSlash = iiTruthy(c[1])
    r.strParam = c[4]
    r.input = iiArray()
    r.output = iiObject()
    r.prompt = iiArray()
    r.patterns = iiArray()
    r.help = js("null")
    r.canFinish = false

    if (iiTruthy(c[3])) {
        // 分类 - 输入参数中
        if (iiIn(c[2], api.library.commands)) {
            // 分类 - 存在命令
            api.procParams(r)
        } else {
            // 分类 - 不存在命令 / 提示命令未找到
            pp = iiNewSpannableStringBuilder1Js(
                iiAdd(if (iiTruthy(c[1])) "/" else "", iiAdd(c[2], " "))
            )
            js("appendSSB")(pp, "...", iiNewForegroundColorSpanJs(js("Common").theme.highlightcolor))
            pp.append("\n")
            js("appendSSB")(
                pp,
                iiAdd(iiAdd("无法在库中找到命令“", c[2]), "”。"),
                iiNewForegroundColorSpanJs(js("Common").theme.criticalcolor)
            )
            r.prompt.push(pp)
            r.help = "找不到这样的命令"
            r.mode = api.UNKNOWN_COMMAND
        }
    } else {
        // 分类 - 未输入参数
        // 获得可选命令：优先 Java 缓存命令表；无 jar 时用 QuickJS worker；最后 JS
        t = api.library.command_snap
        ca = js("null")
        try {
            if (iiAccelDefined() && iiTruthy(iiAccelAvailable())) {
                ca = iiAccelMatchCommandNames(t, c[2])
            }
        } catch (e: dynamic) {
            ca = js("null")
        }
        if (iiLooseEq(ca, js("null"))) {
            try {
                if (iiQuickAccelDefined()) ca = iiQuickAccelMatchCommandNames(t, c[2])
            } catch (e: dynamic) {
                ca = js("null")
            }
        }
        if (iiLooseEq(ca, js("null"))) {
            val keys = iiKeys(t)
            val matched = iiArray()
            var ki = 0
            while (ki < iiLength(keys)) {
                val e = keys[ki]
                if (iiGe(iiIndexOf(e, c[2]), 0) || iiGe(iiIndexOf(t[e], c[2]), 0)) {
                    matched.push(e)
                }
                ki++
            }
            matched.sort()
            ca = matched
        }

        if (iiGt(iiLength(ca), 0)) {
            // 分类 - 可选命令长度大于0
            var cai = 0
            while (cai < iiLength(ca)) {
                val e = ca[cai]
                pp = iiNewSpannableStringBuilder1Js(if (iiTruthy(c[1])) "/" else "")
                js("appendSSB")(
                    pp,
                    e,
                    iiNewForegroundColorSpanJs(js("Common").theme.highlightcolor)
                )
                t = api.library.commands[e]
                while (iiTruthy(t.alias)) t = api.library.commands[t.alias]

                // 存在无参数用法
                if (!iiTruthy(t.noparams)) pp.append(" ...")
                if (iiTruthy(t.noparams) && iiLooseEq(c[2], e) && iiTruthy(t.noparams.description)) {
                    // 当命令全输入且存在无参数用法时
                    r.canFinish = true
                    pp.append("\n")
                    js("appendSSB")(
                        pp,
                        t.noparams.description,
                        iiNewForegroundColorSpanJs(js("Common").theme.promptcolor)
                    )
                } else if (iiIn("description", t)) {
                    // 存在提示则显示提示
                    pp.append("\n")
                    js("appendSSB")(
                        pp,
                        t.description,
                        iiNewForegroundColorSpanJs(js("Common").theme.promptcolor)
                    )
                }
                r.prompt.push(pp)
                r.output[if (iiTruthy(t.description)) iiAdd(iiAdd(e, " - "), t.description) else e] =
                    iiAdd(
                        iiAdd(if (iiTruthy(r.hasSlash)) "/" else "", e),
                        if (iiTruthy(t.noparams)) "" else " "
                    )
                cai++
            }

            t = api.library.commands[ca[0]]
            while (iiTruthy(t.alias)) t = api.library.commands[t.alias]
            r.help = if (iiTruthy(t.help)) t.help else "该命令帮助还未上线"
            r.mode = api.ONLY_COMMAND_NAME
        } else {
            // 分类 - 可选命令长度等于0（无可选命令）/ 提示命令不存在
            pp = iiNewSpannableStringBuilder1Js(if (iiTruthy(c[1])) "/" else "")
            js("appendSSB")(
                pp,
                c[2],
                iiNewForegroundColorSpanJs(js("Common").theme.highlightcolor)
            )
            pp.append(" ...\n")
            js("appendSSB")(
                pp,
                iiAdd(iiAdd("无法在库中找到命令“", c[2]), "”。"),
                iiNewForegroundColorSpanJs(js("Common").theme.criticalcolor)
            )
            r.prompt.push(pp)
            r.help = "命令不存在"
            r.mode = api.UNKNOWN_COMMAND
        }

        // 设置列表内容及反应
        r.input = iiKeys(r.output)
    }
    return r
}

// ---------------- procParams ----------------

private fun iiProcParams(api: dynamic, c: dynamic): dynamic {
    var cm = api.library.commands[c.cmdname]
    var ps: dynamic = js("null")
    var pa: dynamic = js("null")
    var ci: dynamic = 0
    var cp: dynamic = js("null")
    var t: dynamic = js("null")
    var f = true
    var u: dynamic = js("null")
    var pp: dynamic = js("null")
    var nn = false
    val cpl = iiArray()
    val erm = iiArray()
    var parsedParams: dynamic = iiArray()
    var paramStart: dynamic = 0

    // 别名处理
    while (iiTruthy(cm.alias)) cm = api.library.commands[cm.alias]

    c.help = if (iiTruthy(cm.help)) cm.help else "该命令帮助还未上线"
    ps = cm.patterns
    c.canFinish = false

    // 对每一种模式进行判断
    val patternKeys = iiForInKeys(ps)
    var patternIndex = 0
    while (patternIndex < iiLength(patternKeys)) {
        val i = patternKeys[patternIndex]
        pa = ps[i].params
        ci = 0
        parsedParams = iiArray()

        // 重置提示
        pp = iiNewSpannableStringBuilder1Js(
            iiAdd(if (iiTruthy(c.hasSlash)) "/" else "", c.cmdname)
        )
        cpl.length = 0

        val paLen = iiLength(pa)
        var j = 0
        while (j < paLen) {
            cp = pa[j]

            // 匹配参数
            paramStart = ci
            t = api.matchParam(cp, iiSliceFrom(c.strParam, ci), parsedParams)

            var matched = false
            if (iiTruthy(t) && iiGe(t.length, 0)) {
                // 原实现把 `ci += t.length` 和 `++ci` 写在 if 条件里；
                // 即使后面的空白检查失败，ci 也已经前进。这里按原顺序先更新 ci。
                val sliceStart = iiAdd(ci, t.length)
                ci = iiAdd(sliceStart, 1)
                matched = iiTestWs01Js(iiSlice(c.strParam, sliceStart, ci))
            }

            if (matched) {
                // 分类 - 匹配成功
                ci = iiAdd(ci, iiLeadingWsLength(iiSliceFrom(c.strParam, ci)))
                // 记下这个参数的值，给后续参数当上下文（方块状态要靠方块 id 找 schema）。
                // 原实现这里写的是未声明的 t2，会在非严格模式下落到全局对象上；
                // Kotlin 产物是严格模式，所以用 globalThis.t2 显式保留同样的全局读写。
                iiSetGlobalT2Js(
                    iiTrim(iiSlice(c.strParam, paramStart, iiAdd(paramStart, t.length)))
                )
                if (iiTruthy(iiGetGlobalT2Js())) parsedParams.push(iiGetGlobalT2Js())

                if (iiGt(ci, iiLength(c.strParam))) {
                    // 分类 - 到达末尾 / 处理提示与输入
                    u = iiAdd(
                        iiAdd(
                            iiAdd(if (iiTruthy(c.hasSlash)) "/" else "", c.cmdname),
                            " "
                        ),
                        iiSlice(c.strParam, 0, iiSub(iiSub(ci, t.length), 1))
                    )
                    val next = pa[j + 1]
                    if (iiTruthy(next) && !iiTruthy(next.optional)) {
                        val outKeys = iiForInKeys(t.output)
                        var oi = 0
                        while (oi < iiLength(outKeys)) {
                            val k = outKeys[oi]
                            t.output[k] = iiAdd(t.output[k], " ")
                            oi++
                        }
                    }
                    if (iiTruthy(t.length) && iiTruthy(t.canFinish) && iiTruthy(next)) nn = true

                    if (iiTruthy(t.input)) {
                        val inKeys = iiForInKeys(t.input)
                        var ini = 0
                        while (ini < iiLength(inKeys)) {
                            val k = inKeys[ini]
                            if (iiLt(iiIndexOf(c.input, t.input[k]), 0)) {
                                c.input.push(t.input[k])
                            }
                            ini++
                        }
                    }
                    if (iiTruthy(t.output)) {
                        val outKeys = iiForInKeys(t.output)
                        var oi = 0
                        while (oi < iiLength(outKeys)) {
                            val k = outKeys[oi]
                            if (!iiIn(k, c.output)) c.output[k] = iiAdd(u, t.output[k])
                            oi++
                        }
                    }
                    if (iiTruthy(t.recommend)) {
                        val recKeys = iiForInKeys(t.recommend)
                        var ri = 0
                        while (ri < iiLength(recKeys)) {
                            val k = recKeys[ri]
                            if (!iiIn(k, c.output)) c.output[k] = iiAdd(u, t.recommend[k])
                            ri++
                        }
                    }
                    if (iiTruthy(t.assist)) {
                        val asKeys = iiForInKeys(t.assist)
                        var ai = 0
                        while (ai < iiLength(asKeys)) {
                            val k = asKeys[ai]
                            if (!iiIn(k, c.output)) c.output[k] = iiAdd(c.source, t.assist[k])
                            ai++
                        }
                    }
                    if (iiTruthy(t.menu)) {
                        val menuKeys = iiForInKeys(t.menu)
                        var mi = 0
                        while (mi < iiLength(menuKeys)) {
                            val k = menuKeys[mi]
                            if (!iiIn(k, c.output)) c.output[k] = t.menu[k]
                            mi++
                        }
                    }
                    if (iiTruthy(t.canFinish) && (!iiTruthy(next) || iiTruthy(next.optional))) {
                        c.canFinish = true
                    }
                    f = false
                    pp.append(" ")
                    pp.append(
                        api.getParamTag(
                            cp,
                            iiSlice(c.strParam, iiSub(iiSub(ci, t.length), 1), ci),
                            1,
                            t
                        )
                    )
                    // 原实现的 `for (j++; j < pa.length; j++)`：先自增，再补后续未输入参数。
                    j++
                    while (j < paLen) {
                        pp.append(" ")
                        pp.append(api.getParamTag(pa[j], "", 2, js("null")))
                        j++
                    }
                    if (iiTruthy(t.description) || iiTruthy(cp.description) ||
                        iiTruthy(ps[i].description) || iiTruthy(cm.description)
                    ) {
                        var desc: dynamic = js("null")
                        desc = if (iiTruthy(t.description)) iiString(t.description)
                        else if (iiTruthy(cp.description)) iiString(cp.description)
                        else if (iiTruthy(ps[i].description)) iiString(ps[i].description)
                        else iiString(cm.description)
                        js("appendSSB")(
                            pp,
                            iiAdd("\n", desc),
                            iiNewForegroundColorSpanJs(js("Common").theme.promptcolor)
                        )
                    }
                    // 详情优先级：匹配函数动态产生 > 当前参数 > 当前用法 > 当前命令 > 不显示

                    c.prompt.push(pp)
                    // 保持原实现：所有 pattern 复用同一个 cpl 数组引用。
                    c.patterns.push(cpl)
                    break
                } else {
                    // 分类 - 未到达末尾
                    if (!iiTruthy(t.canFinish)) {
                        if (iiTruthy(cp.canIgnore)) {
                            j++
                            continue
                        } else {
                            pp.append(" ")
                            pp.append(api.getParamTag(cp, "", 3, t))
                            var k = j + 1
                            while (k < paLen) {
                                pp.append(" ")
                                pp.append(api.getParamTag(pa[k], "", 2, js("null")))
                                k++
                            }
                            val e = iiObject()
                            e.desp = "未结束的参数"
                            e.count = j
                            e.pp = pp
                            erm.push(e)
                            break
                        }
                    }
                    pp.append(" ")
                    pp.append(
                        api.getParamTag(
                            cp,
                            iiSlice(c.strParam, iiSub(iiSub(ci, t.length), 1), iiSub(ci, 1)),
                            0
                        )
                    )
                    cpl.push(t)
                }
            } else {
                // 分类 - 匹配失败
                if (iiTruthy(cp.canIgnore)) {
                    // 忽略参数
                    j++
                    continue
                } else {
                    pp.append(" ")
                    pp.append(api.getParamTag(cp, "", 3, t))
                    var k = j + 1
                    while (k < paLen) {
                        pp.append(" ")
                        pp.append(api.getParamTag(pa[k], "", 2, js("null")))
                        k++
                    }
                    val e = iiObject()
                    if (!iiTruthy(t)) {
                        e.desp = js("null")
                    } else if (iiGe(t.length, 0)) {
                        e.desp = iiAdd("字符多余：", iiSliceFrom(c.strParam, iiSub(ci, 1)))
                    } else {
                        e.desp = t.description
                    }
                    e.count = j
                    e.pp = pp
                    erm.push(e)
                    break
                    // 下一个模式
                }
            }
            if (iiTruthy(cp.repeat)) {
                // 原实现是 `j--; continue;`，for 的更新表达式随后再 j++，
                // 所以下一轮仍是同一个 j；while 里等价于先 j-- 再落到下面的 j++。
                j--
            }
            j++
        }
        patternIndex++
    }

    // 如果未找到正确用法
    if (f) {
        c.input = iiArray()
        erm.sort(iiSortCountDescJs)
        var ei = 0
        while (ei < iiLength(erm)) {
            val e = erm[ei]
            e.pp.append("\n")
            js("appendSSB")(
                e.pp,
                if (iiTruthy(e.desp)) e.desp else "用法不存在",
                iiNewForegroundColorSpanJs(js("Common").theme.criticalcolor)
            )
            c.prompt.push(e.pp)
            ei++
        }
        if (iiStrictEq(iiLength(erm), 0)) {
            pp = iiNewSpannableStringBuilder1Js(
                iiAdd(if (iiTruthy(c.hasSlash)) "/" else "", iiAdd(c.cmdname, " "))
            )
            js("appendSSB")(
                pp,
                "...",
                iiNewForegroundColorSpanJs(js("Common").theme.highlightcolor)
            )
            pp.append("\n")
            js("appendSSB")(
                pp,
                iiAdd(iiAdd("无法在库中找到命令“", c.cmdname), "”的此类用法。"),
                iiNewForegroundColorSpanJs(js("Common").theme.criticalcolor)
            )
            c.prompt.push(pp)
        }
    } else if (nn) {
        c.input.push("  - 下一个参数")
        c.output["  - 下一个参数"] = iiAdd(c.source, " ")
    }
    c.mode = if (f) api.UNKNOWN_PATTERN else api.COMMAND_WITH_PATTERN
    return js("undefined")
}


// ---------------- getParamTag ----------------

private fun iiGetParamTag(cp: dynamic, ms: dynamic, mt: dynamic, md: dynamic): dynamic {
    var z: dynamic = cp.name
    var t: dynamic
    var t2: dynamic

    if (iiLooseEq(mt, 1) || iiLooseEq(mt, 3)) {
        val type = cp.type
        if (iiStrictEq(type, "int")) {
            z = iiAdd(z, ":整数")
        } else if (iiStrictEq(type, "uint")) {
            z = iiAdd(z, ":正整数")
        } else if (iiStrictEq(type, "float") || iiStrictEq(type, "relative")) {
            z = iiAdd(z, ":数值")
        } else if (iiStrictEq(type, "nbt")) {
            z = iiAdd(z, ":数据标签")
        } else if (iiStrictEq(type, "rawjson")) {
            z = iiAdd(z, ":文本JSON")
        } else if (iiStrictEq(type, "json")) {
            z = iiAdd(z, ":JSON")
        } else if (iiStrictEq(type, "selector")) {
            z = iiAdd(z, ":实体")
        } else if (iiStrictEq(type, "enum")) {
            z = iiAdd(z, ":列表")
        } else if (iiStrictEq(type, "plain")) {
            // 不追加类型
        } else if (iiStrictEq(type, "custom")) {
            if (iiTruthy(cp.vtype)) z = iiAdd(iiAdd(z, ":"), cp.vtype)
        } else if (iiStrictEq(type, "position")) {
            if (iiLooseEq(mt, 3)) {
                z = iiAdd(z, ":x y z")
            } else {
                t2 = if (iiTruthy(md.uv)) {
                    iiArrayOf("左", "上", "前")
                } else {
                    iiArrayOf("x", "y", "z")
                }
                t = iiExecPositionTagJs(ms)
                if (iiTruthy(t[1])) t2[0] = t[1]
                if (iiTruthy(t[2])) t2[1] = t[2]
                if (iiTruthy(t[3])) t2[2] = t[3]
                z = iiAdd(iiAdd(z, ":"), iiJoin(t2, " "))
            }
        } else if (iiStrictEq(type, "command")) {
            if (iiTruthy(md)) return md.tag
            z = iiAdd(z, ":命令")
        } else if (iiStrictEq(type, "subcommand")) {
            if (iiTruthy(md)) return md.tag
            z = iiAdd(z, ":子命令")
        } else {
            z = iiAdd(z, ":文本")
        }
    }

    if (iiLooseNe(cp.type, "plain") && !iiTruthy(cp.optional) && !iiTruthy(cp.canIgnore) &&
        !iiTruthy(cp.chainOptional)
    ) {
        z = iiAdd(iiAdd("<", z), ">")
    }
    if (iiTruthy(cp.optional) || iiTruthy(cp.canIgnore) || iiTruthy(cp.chainOptional)) {
        z = iiAdd(iiAdd("[", z), "]")
    }
    if (iiStrictEq(cp.type, "custom")) {
        if (iiTruthy(cp.prefix)) z = iiAdd(cp.prefix, z)
        if (iiTruthy(cp.suffix)) z = iiAdd(z, cp.suffix)
    }
    if (iiTruthy(cp.repeat) && iiLooseEq(mt, 1)) z = iiAdd(z, " ...")
    z = iiNewSpannableStringJs(z)
    if (iiLooseEq(mt, 2)) {
        z.setSpan(
            iiNewForegroundColorSpanJs(js("Common").theme.promptcolor),
            0,
            z.length(),
            z.SPAN_INCLUSIVE_EXCLUSIVE
        )
    } else if (iiLooseEq(mt, 1)) {
        z.setSpan(
            iiNewForegroundColorSpanJs(js("Common").theme.highlightcolor),
            0,
            z.length(),
            z.SPAN_INCLUSIVE_EXCLUSIVE
        )
    } else if (iiLooseEq(mt, 3)) {
        z.setSpan(
            iiNewForegroundColorSpanJs(js("Common").theme.criticalcolor),
            0,
            z.length(),
            z.SPAN_INCLUSIVE_EXCLUSIVE
        )
    }
    return z
}

// ---------------- procSelector ----------------

private fun iiProcSelector(api: dynamic, cp: dynamic, ps: dynamic): dynamic {
    var t: dynamic
    var pl: dynamic
    var ms: dynamic
    var ls: dynamic
    var cp2: dynamic
    var mr: dynamic
    var bb: dynamic
    var sk: dynamic = false

    // [全文, 选择器类型, "[", 修饰符, "]", 后置空格]
    val c = iiExecSelectorJs(ps)
    if (!iiTruthy(c)) {
        // 正在输入@ / 输入的是玩家名
        ms = iiFirstToken(ps)
        t = iiObject()
        t.length = iiLength(ms)
        t.recommend = iiObject()
        t.canFinish = iiGt(iiLength(ps), 0)
        if (!iiTestPlayerNameJs(ms) || (iiLength(ms) != 0 && !iiIsNaN(ms))) {
            return iiDescription(iiAdd(ms, "不是合法的玩家名或选择器"))
        }
        if (iiLooseEq(cp.target, "entity") || iiLooseEq(cp.target, "player")) {
            t.recommend["@a - 选择所有玩家"] = "@a"
            t.recommend["@p - 选择距离最近的玩家"] = "@p"
            t.recommend["@r - 选择随机玩家"] = "@r"
        }
        if (iiLooseEq(cp.target, "entity") || iiLooseEq(cp.target, "nonplayer")) {
            t.recommend["@e - 选择所有实体"] = "@e"
        }
        if (iiLooseNe(cp.target, "nonselector")) {
            t.recommend["@s - 选择命令执行者"] = "@s"
        }
        t.input = iiKeys(t.recommend)
        if (iiTruthy(iiMcAvailable())) {
            t.output = iiObject()
            pl = iiMcGetInfo("playernames")
            if (iiTruthy(pl)) {
                val plKeys = iiForInKeys(pl)
                var pi = 0
                while (pi < iiLength(plKeys)) {
                    val k = plKeys[pi]
                    if (iiStartsWith(iiString(pl[k]), ms)) {
                        t.output[pl[k]] = iiString(pl[k])
                    }
                    pi++
                }
                t.input = iiConcat2(t.input, iiKeys(t.output))
            }
        } else {
            iiMcApplySense(t)
        }
        return t
    } else if (iiLt(iiLength(c[1]), 1)) {
        // 正在输入p/e/a/r
        t = iiObject()
        t.length = 1
        t.recommend = iiObject()
        t.recommend["@a - 选择所有玩家"] = "@a"
        t.recommend["@p - 选择距离最近的玩家"] = "@p"
        t.recommend["@r - 选择随机玩家"] = "@r"
        t.recommend["@s - 选择命令执行者"] = "@s"
        t.canFinish = false
        if (iiLooseEq(cp.target, "entity")) t.recommend["@e - 选择所有实体"] = "@e"
        t.input = iiKeys(t.recommend)
        return t
    } else if (iiLooseEq(iiLength(c[1]), 1) && !iiTruthy(c[2])) {
        // 正在输入[ / 结束
        t = iiObject()
        t.length = 2
        t.assist = iiObject()
        t.assist["[...] - 插入参数"] = "["
        t.input = iiArrayOf("[...] - 插入参数")
        t.canFinish = true
        return t
    } else if (iiTruthy(c[2]) && !iiTruthy(c[4]) && !iiTruthy(c[5])) {
        // 正在输入修饰符
        t = iiObject()
        t.length = iiAdd(3, iiLength(c[3]))
        t.recommend = iiObject()
        t.output = iiObject()
        t.menu = iiObject()
        t.input = iiArray()
        t.canFinish = false

        val ml = iiSplit(c[3], ",")
        pl = iiObject()
        ls = ml.pop()
        bb = iiSlice(ps, 0, iiSub(iiLength(ps), iiLength(ls)))
        if (iiLt(iiLength(ml), 4) && iiGt(iiLength(ml), 0)) {
            sk = true
            var mi = 0
            while (mi < iiLength(ml)) {
                // 特殊情况：前面是纯数字坐标
                sk = iiAnd(sk, iiTestNumPairJs(ml[mi]))
                mi++
            }
        }
        var mi = 0
        while (mi < iiLength(ml)) {
            // 检验之前的参数，此处需更新
            ms = if (iiTruthy(sk)) iiExecSelectorNumJs(ml[mi]) else iiExecSelectorPairJs(ml[mi])
            if (!iiTruthy(ms)) {
                return iiDescription(iiAdd(ml[mi], "不是合法的选择器参数对"))
            }
            if (iiTruthy(sk)) {
                mi++
                continue
            }
            cp2 = api.library.selectors[ms[1]]
            if (!iiTruthy(cp2)) {
                mi++
                continue
            }
            if (iiTruthy(cp2.hasInverted) && iiTestInvertedJs(ms[3])) {
                ms[3] = iiSliceFrom(ms[3], 1)
            } else {
                pl[ms[1]] = true
            }
            mr = api.matchParam(cp2, iiAdd(ms[3], " "))
            if (!iiTruthy(mr) || !iiGe(mr.length, 0)) {
                return iiDescription(
                    if (iiTruthy(mr)) mr.description
                    else iiAdd(ml[mi], "不是合法的选择器参数对")
                )
            } else if (iiLt(mr.length, iiLength(ms[3])) || !iiTruthy(mr.canFinish)) {
                return iiDescription(iiAdd("未结束的选择器参数：", ms[3]))
            }
            mi++
        }

        ms = if (iiTruthy(sk)) iiExecSelectorNumJs(ls) else iiExecSelectorPartialJs(ls)
        if (!iiTruthy(ms)) {
            return iiDescription(iiAdd(ls, "不是合法的选择器参数对"))
        }
        if (iiTruthy(sk)) { // 特殊处理
            t.recommend[", - 下一个参数"] = iiAdd(iiAdd(bb, ls), ",")
            t.output["] - 结束参数"] = iiAdd(iiAdd(bb, ls), "]")
            t.input.push(", - 下一个参数", "] - 结束参数")
            return t
        }
        if (iiTruthy(ms[2])) { // 输入修饰符内容
            if (!iiTruthy(ms[1])) {
                return iiDescription(iiAdd(ls, "缺少等号"))
            }
            bb = iiAdd(bb, iiAdd(ms[1], ms[2]))
            cp2 = api.library.selectors[ms[1]]
            if (iiTruthy(cp2)) {
                if (iiTruthy(cp2.hasInverted)) {
                    if (iiStartsWith(ms[3], "!")) {
                        ms[3] = iiSliceFrom(ms[3], 1)
                        bb = iiAdd(bb, "!")
                    } else if (!iiTruthy(ms[3])) {
                        t.recommend["! - 反向选择"] = iiAdd(bb, "!")
                        t.input.push("! - 反向选择")
                    }
                }
                mr = api.matchParam(cp2, ms[3])
                if (!iiTruthy(mr) || iiLt(mr.length, iiLength(ms[3]))) {
                    return iiDescription(
                        if (iiTruthy(mr)) mr.description
                        else iiAdd(ls, "不是合法的选择器参数对")
                    )
                }
                if (iiTruthy(mr.canFinish)) {
                    t.recommend[", - 下一个参数"] = iiAdd(iiAdd(bb, ms[3]), ",")
                    t.output["] - 结束参数"] = iiAdd(iiAdd(bb, ms[3]), "]")
                    t.input.push(", - 下一个参数", "] - 结束参数")
                }
                val assistKeys = iiForInKeys(mr.assist)
                var ai = 0
                while (ai < iiLength(assistKeys)) {
                    val k = assistKeys[ai]
                    if (!iiIn(k, t.recommend)) t.recommend[k] = iiAdd(ps, mr.assist[k])
                    ai++
                }
                val recKeys = iiForInKeys(mr.recommend)
                var ri = 0
                while (ri < iiLength(recKeys)) {
                    val k = recKeys[ri]
                    if (!iiIn(k, t.recommend)) t.recommend[k] = iiAdd(bb, mr.recommend[k])
                    ri++
                }
                val outKeys = iiForInKeys(mr.output)
                var oi = 0
                while (oi < iiLength(outKeys)) {
                    val k = outKeys[oi]
                    if (!iiIn(k, t.recommend)) t.recommend[k] = iiAdd(bb, mr.output[k])
                    oi++
                }
                val menuKeys = iiForInKeys(mr.menu)
                var mi2 = 0
                while (mi2 < iiLength(menuKeys)) {
                    val k = menuKeys[mi2]
                    if (!iiIn(k, t.menu)) t.menu[k] = mr.menu[k]
                    mi2++
                }
                val inKeys = iiForInKeys(mr.input)
                var ini = 0
                while (ini < iiLength(inKeys)) {
                    val k = inKeys[ini]
                    if (iiLt(iiIndexOf(t.input, mr.input[k]), 0)) t.input.push(mr.input[k])
                    ini++
                }
            } else {
                t.recommend[", - 下一个参数"] = iiAdd(iiAdd(bb, ms[3]), ",")
                t.output["] - 结束参数"] = iiAdd(iiAdd(bb, ms[3]), "]")
                t.input.push(", - 下一个参数", "] - 结束参数")
            }
        } else { // 输入修饰符名称
            if (iiTruthy(ms[1])) {
                t.recommend["= - 输入参数"] = iiAdd(iiAdd(bb, ms[1]), "=")
                t.input.push("= - 输入参数")
            }
            val selectorKeys = iiKeys(api.library.selectors)
            var si = 0
            while (si < iiLength(selectorKeys)) {
                val e = selectorKeys[si]
                if (!iiStartsWith(e, ms[1])) {
                    si++
                    continue
                }
                if (iiTruthy(pl[e])) {
                    si++
                    continue
                }
                val label = iiAdd(iiAdd(e, " - "), api.library.selectors[e].name)
                t.recommend[label] = iiAdd(iiAdd(bb, e), "=")
                t.input.push(label)
                si++
            }
        }
        return t
    } else if (iiTruthy(c[4])) {
        // 输入完毕
        ms = iiFirstToken(ps)
        t = iiObject()
        t.length = iiLength(ms)
        t.canFinish = true
        return t
    }
    return iiDescription(iiAdd(c[0], "不是合法的选择器"))
}

// ---------------- procPosition ----------------

private fun iiProcPosition(api: dynamic, cp: dynamic, ps: dynamic): dynamic {
    val l = iiSplitWsJs(ps)
    var f = true
    var uv = false
    val n = iiMin(iiLength(l), 3)
    var t: dynamic
    var pp: dynamic
    var t2: dynamic

    var i = 0
    while (iiLt(i, n)) {
        if (iiLooseEq(i, 0) && iiStartsWith(l[0], "^") &&
            iiTruthy(js("CA").hasFeature("enableLocalCoord"))
        ) {
            uv = true
        }
        t = if (uv) iiExecCoordLocalJs(l[i]) else iiExecCoordJs(l[i])
        if (!iiTruthy(t)) {
            return iiDescription(iiAdd(l[i], "不是合法的坐标值"))
        }
        if ((!iiTruthy(t[1]) || iiTruthy(t[2])) && !iiTestCoordValueJs(t[2])) {
            if (iiLooseEq(i, iiSub(n, 1))) {
                f = false
            } else {
                return iiDescription(iiAdd(l[i], "不是合法的坐标值"))
            }
        }
        i++
    }

    val r = iiObject()
    r.length = if (iiLooseEq(n, 3) && iiGt(iiLength(l[2]), 0)) {
        iiLength(iiExecPosition3Js(ps)[0])
    } else {
        iiLength(ps)
    }
    r.input = iiArray()
    r.assist = iiObject()
    r.canFinish = f && iiLooseEq(n, 3)
    r.uv = uv

    if (iiGt(iiLength(l[iiSub(n, 1)]), 0)) {
        if (iiLt(n, 3)) {
            r.input.push("  - 空格")
            r.assist["  - 空格"] = " "
        }
    } else {
        if (!uv) {
            r.input.push("~ - 相对坐标")
            r.assist["~ - 相对坐标"] = "~"
        }
        if ((iiStrictEq(iiLength(ps), 0) || uv) &&
            iiTruthy(js("CA").hasFeature("enableLocalCoord"))
        ) {
            r.input.push("^ - 局部坐标(^左 ^上 ^前)")
            r.assist["^ - 局部坐标(^左 ^上 ^前)"] = "^"
        }
    }

    if (iiTruthy(iiMcAvailable())) {
        r.output = iiObject()
        pp = iiMcGetInfo("playerposition").slice()
        if (iiTruthy(pp) && iiLooseNe(pp[1], 0)) {
            pp[1] = iiSub(pp[1], 1.619999885559082)
            t2 = iiJoin(pp, " ")
            r.output[iiAdd(t2, " - 玩家实际坐标")] = t2
            t2 = iiFloorJoin3(pp[0], pp[1], pp[2])
            r.output[iiAdd(t2, " - 玩家脚部方块坐标")] = t2
            t2 = iiFloorJoin3(pp[0], iiAdd(pp[1], 1), pp[2])
            r.output[iiAdd(t2, " - 玩家头部方块坐标")] = t2
            t2 = iiFloorJoin3(pp[0], iiSub(pp[1], 1), pp[2])
            r.output[iiAdd(t2, " - 玩家脚下方块坐标")] = t2
            pp = iiMcGetInfo("pointedblockpos")
            if (iiTruthy(pp) && iiGe(pp[1], 0)) {
                t2 = iiJoin(pp, " ")
                r.output[iiAdd(t2, " - 玩家指向方块坐标")] = t2
            }
        }
        r.input = iiConcat2(r.input, iiKeys(r.output))
    } else {
        iiMcApplySense(r)
    }
    return r
}


// ---------------- matchString / assistJSON ----------------

private fun iiMatchString(ps: dynamic, a: dynamic, r: dynamic): dynamic {
    // 匹配实现在 Kotlin/JS 的 Accel.kt：有 jar 走 Java，没有走那里的等价 JS 实现
    return iiAccelMatchString(ps, a, r)
}

private fun iiAssistJson(param: dynamic): dynamic {
    val options = iiObject()
    options.param = param
    js("CA").Assist.editParamJSON(options, { text: dynamic ->
        js("CA").cmd.getText().append(text)
        js("undefined")
    })
    return js("undefined")
}


// ---------------- 安装入口（core 块） ----------------

fun installCaIntelliSenseCore(api: dynamic) {
    val old = api.IntelliSense
    val isApi = if (iiTruthy(old)) old else iiObject()

    isApi.UNINITIALIZED = 0
    isApi.ONLY_COMMAND_NAME = 1
    isApi.UNKNOWN_COMMAND = -1
    isApi.COMMAND_WITH_PATTERN = 2
    isApi.UNKNOWN_PATTERN = -2

    isApi.commandText = js("null")
    isApi.input = iiArray()
    isApi.output = iiArray()
    isApi.cmdname = ""
    isApi.prompt = iiArray()
    isApi.help = ""
    isApi.patterns = iiArray()
    isApi.mode = 0
    isApi.last = iiObject()
    // 枚举对象分类缓存：对象身份不变时复用 keys/descs，避免每次输入都 Object.keys
    isApi.enumClassifyCache = js("null")
    // jsonPro 参数的 JSON Language Service 实例缓存（按 schema 名）
    isApi.jsonLanguageServices = iiObject()

    isApi.callDelay = iiCallDelayFactoryJs { self: dynamic, s: dynamic ->
        iiCallDelay(self, s)
    }
    isApi.apply = { iiApply(isApi) }
    isApi.proc = { s: dynamic -> iiProc(isApi, s) }
    isApi.procCmd = { s: dynamic -> iiProcCmd(isApi, s) }
    isApi.procParams = { c: dynamic -> iiProcParams(isApi, c) }
    isApi.getParamTag = { cp: dynamic, ms: dynamic, mt: dynamic, md: dynamic ->
        iiGetParamTag(cp, ms, mt, md)
    }
    isApi.procSelector = { cp: dynamic, ps: dynamic -> iiProcSelector(isApi, cp, ps) }
    isApi.procPosition = { cp: dynamic, ps: dynamic -> iiProcPosition(isApi, cp, ps) }
    isApi.matchString = { ps: dynamic, a: dynamic, r: dynamic -> iiMatchString(ps, a, r) }
    isApi.assistJSON = { param: dynamic -> iiAssistJson(param) }

    api.IntelliSense = isApi
}
