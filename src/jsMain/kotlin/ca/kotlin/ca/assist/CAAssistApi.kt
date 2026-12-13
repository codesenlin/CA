@file:Suppress("LocalVariableName")

package ca.kotlin.ca.assist

/**
 * CA.Assist 的顶层 API：buildCaAssistModule 构造 Assist 对象，其余是查询 / 选择逻辑。
 *
 * 从 src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt 拆出（见 docs/assist-implementation.md）。五个跨块方法
 * （editParamDialog / editParamJSON / editParamPosition / editParamSelector /
 * editComponent）在这里只留占位，由 assist-dialog / assist-geo / assist-component 的
 * installCaAssistXxx 覆盖 —— caaEditParam 调用时才取属性，所以晚绑定与原来的行为等价。
 */

// ---------------- 跨块方法的占位 ----------------

/**
 * 跨块方法的占位（方案 §6.3）：editParamDialog / editParamJSON / editParamPosition /
 * editParamSelector / editComponent 分别由 assist-dialog / assist-geo /
 * assist-component 三个 chunk 的 install 覆盖。
 *
 * 必须是 caaSelf3Js 生成的 3 参 `function self(a, b, c)`：这四个方法靠函数对象自身
 * 缓存 self.initTextBox / self.refresh / self.editmenu 等（原实现的一次性初始化守卫），
 * arity 与 self 语义都要和真实现保持一致。
 */
private fun caaUninstalled(feature: dynamic): dynamic = caaSelf3Js {
        _self: dynamic, _e: dynamic, _callback: dynamic, _onReset: dynamic ->
    js("Common").toast(caaAdd(caaAdd("参数编辑器尚未加载（", feature), "）"))
    js("undefined")
}

// ---------------- 顶层 API ----------------

fun buildCaAssistModule(): dynamic {
    val asApi: dynamic = js("({})")

    asApi.active = false
    asApi.show = caaSelf0Js { self: dynamic ->
        caaShow(asApi, self)
        js("undefined")
    }
    asApi.hide = {
        caaHide(asApi)
        js("undefined")
    }
    asApi.paramAdapter = { e: dynamic, i: dynamic, a: dynamic ->
        caaParamAdapter(asApi, e, i, a)
    }
    asApi.refreshCommand = {
        caaRefreshCommand(asApi)
        js("undefined")
    }
    asApi.editParam = { e: dynamic, callback: dynamic, onReset: dynamic ->
        caaEditParam(asApi, e, callback, onReset)
        js("undefined")
    }
    asApi.editParamDialog = caaUninstalled("editParamDialog")
    asApi.editParamEnum = { e: dynamic, callback: dynamic, onReset: dynamic ->
        caaEditParamEnum(asApi, e, callback, onReset)
        js("undefined")
    }
    asApi.editParamJSON = caaUninstalled("editParamJSON")
    asApi.editParamPosition = caaUninstalled("editParamPosition")
    asApi.editParamSelector = caaUninstalled("editParamSelector")
    asApi.smallVMaker = { holder: dynamic ->
        val view = caaNewTextView()
        holder.view = view
        view.setPadding(caaDp(10), caaDp(10), caaDp(10), caaDp(10))
        view.setLayoutParams(caaNewAbsListViewParams(-1, -2))
        js("Common").applyStyle(view, "textview_default", 2)
        view
    }
    asApi.smallVBinder = { holder: dynamic, s: dynamic ->
        holder.view.setText(s)
        js("undefined")
    }
    asApi.getParamType = { cp: dynamic -> caaGetParamType(cp) }
    asApi.formatPattern = { cmd: dynamic, pattern: dynamic ->
        caaFormatPattern(asApi, cmd, pattern)
    }
    asApi.getPatternDescription = { cmd: dynamic, pattern: dynamic ->
        caaGetPatternDescription(asApi, cmd, pattern)
    }
    asApi.chooseCommand = { callback: dynamic, optional: dynamic ->
        caaChooseCommand(asApi, callback, optional)
        js("undefined")
    }
    asApi.choosePatterns = { cmd: dynamic, callback: dynamic, optional: dynamic ->
        caaChoosePatterns(asApi, cmd, callback, optional)
        js("undefined")
    }
    asApi.editComponent = caaUninstalled("editComponent")

    return asApi
}

// ---------------- 其余查询 / 选择逻辑 ----------------

private fun caaGetParamType(cp: dynamic): dynamic {
    val type = cp.type
    if (caaLooseEq(type, "int")) return "整数"
    if (caaLooseEq(type, "uint")) return "自然数"
    if (caaLooseEq(type, "float") || caaLooseEq(type, "relative")) return "数值"
    if (caaLooseEq(type, "nbt")) return "数据标签"
    if (caaLooseEq(type, "rawjson")) return "文本JSON"
    if (caaLooseEq(type, "json")) return "JSON"
    if (caaLooseEq(type, "selector")) return "实体"
    if (caaLooseEq(type, "enum")) return "列表"
    if (caaLooseEq(type, "plain")) return "常量"
    if (caaLooseEq(type, "custom")) {
        if (caaTruthy(cp.vtype)) return cp.vtype
        return "自定义类型"
    }
    if (caaLooseEq(type, "position")) return "坐标"
    if (caaLooseEq(type, "command")) return "命令"
    if (caaLooseEq(type, "subcommand")) return "子命令"
    return "文本"
}

private fun caaFormatPattern(asApi: dynamic, cmd: dynamic, pattern: dynamic): dynamic {
    val c = js("CA").IntelliSense.library.commands[cmd]
    val r = caaArr(caaAdd("/", cmd))
    if (caaTruthy(pattern)) {
        caaForEach(c.patterns[pattern].params, { item: dynamic ->
            r.push(js("CA").IntelliSense.getParamTag(item, js("null"), 0, js("null")))
            js("undefined")
        })
    }
    return caaJoin(r, " ")
}

private fun caaGetPatternDescription(asApi: dynamic, cmd: dynamic, pattern: dynamic): dynamic {
    val c = js("CA").IntelliSense.library.commands[cmd]
    val desc = if (caaTruthy(pattern)) {
        c.patterns[pattern].description
    } else {
        c.noparams.description
    }
    return caaOr(desc, c.description)
}

private fun caaChooseCommand(asApi: dynamic, callback: dynamic, optional: dynamic) {
    val lib = js("CA").IntelliSense.library
    val cmds = caaFilter(caaObjectKeys(lib.commands), { key: dynamic ->
        !caaTruthy(lib.commands[key].alias)
    })
    cmds.sort()
    if (caaLength(cmds) == 0) {
        js("Common").toast("没有可选的命令")
        return
    }
    val items = caaMap(cmds, { key: dynamic ->
        val o = caaObj()
        o.text = key
        o.description = lib.commands[key].description
        o
    })
    js("Common").showListChooser(items, { id: dynamic ->
        callback(cmds[id])
        js("undefined")
    }, optional)
}

private fun caaChoosePatterns(asApi: dynamic, cmd: dynamic, callback: dynamic, optional: dynamic) {
    val c = js("CA").IntelliSense.library.commands[cmd]
    if (!caaTruthy(c.patterns) && !caaTruthy(c.noparams)) {
        js("Common").toast("该命令不存在命令模式")
        return
    }
    val ps = if (caaTruthy(c.patterns)) caaObjectKeys(c.patterns) else js("[]")
    if (caaTruthy(c.noparams)) ps.unshift(js("null"))
    if (caaLength(ps) == 0) {
        js("Common").toast("没有可选的命令模式")
        return
    }
    val items = caaMap(ps, { item: dynamic ->
        val o = caaObj()
        o.text = asApi.formatPattern(cmd, item)
        o.description = asApi.getPatternDescription(cmd, item)
        o
    })
    js("Common").showListChooser(items, { id: dynamic ->
        callback(ps[id])
        js("undefined")
    }, optional)
}

/**
 * assist-core chunk 的安装入口：在 CA 上建立 Assist 门面。
 *
 * 对应方案 §5.2 里 A 块的 `js("CA").Assist = buildCaAssistModule()`；包成函数只是为了
 * 让四个 chunk 走同一条 `--install` 构建路径。必须最先执行：B/C/D 的 install 都要求
 * CA.Assist 已存在。
 */
fun installCaAssistCore(ca: dynamic) {
    ca.Assist = buildCaAssistModule()
}
