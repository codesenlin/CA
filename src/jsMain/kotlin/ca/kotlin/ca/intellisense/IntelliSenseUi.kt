@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

/**
 * intellisense ui 块：showHelp / show / hide / 补全入口 / selector 解析 / schema。
 *
 * 依赖 core 块安装在 `CA.IntelliSense` 上的 proc 管线和 param 块的
 * matchParam / procSelector；运行期按 `api.xxx` 取用，manifest 最后加载。
 */

// ---------------- showHelp / show / hide ----------------

private fun iiShowHelp(api: dynamic): dynamic {
    val pp = iiNewSpannableStringBuilderJs()
    api.source = "/help"
    api.cmdname = "help"
    api.hasSlash = true
    api.strParam = ""
    api.output = iiObject()
    api.output["设置"] = {
        js("CA").showSettings()
        js("undefined")
    }
    api.output["关于命令助手..."] = {
        iiShowAssistAbout()
    }
    api.output["查看中文Wiki"] = {
        iiShowWiki()
    }
    api.output["意见反馈"] = {
        js("GiteeFeedback").showFeedbacks()
        js("undefined")
    }
    api.input = iiKeys(api.output)
    pp.append("命令助手 - 设置 & 关于\n")
    js("appendSSB")(
        pp,
        "（这个命令的用途是显示帮助，不过你有这个工具就不需要帮助了吧）",
        iiNewForegroundColorSpanJs(js("Common").theme.promptcolor)
    )
    api.prompt = iiArrayOf(pp)
    api.help = "https://ca.projectxero.top/blog/about/"
    api.patterns = iiArray()
    return api.apply()
}

private fun iiShowAssistAbout(): dynamic {
    if (iiTruthy(js("CA").settings.splitScreenMode)) return js("undefined")
    js("CA").showAssist.tx = iiNeg(js("CA").showAssist.screenWidth)
    js("CA").showAssist.linear.setTranslationX(js("CA").showAssist.tx)
    js("CA").showAssist.hCheck()
    if (iiTruthy(js("CA").settings.noAnimation)) return js("undefined")
    val animation = iiNewTranslate8Js(
        js("G").Animation.ABSOLUTE,
        js("CA").showAssist.screenWidth,
        js("G").Animation.ABSOLUTE,
        0,
        js("G").Animation.RELATIVE_TO_SELF,
        0,
        js("G").Animation.RELATIVE_TO_SELF,
        0
    )
    animation.setDuration(200)
    js("CA").showAssist.linear.startAnimation(animation)
    return js("undefined")
}

private fun iiShowWiki(): dynamic {
    try {
        iiOpenWikiJs("https://minecraft-zh.gamepedia.com/%E5%91%BD%E4%BB%A4")
    } catch (e: dynamic) {
        iiShowWebViewDialogJs("https://minecraft-zh.gamepedia.com/%E5%91%BD%E4%BB%A4")
    }
    return js("undefined")
}

private fun iiShow(self: dynamic, api: dynamic): dynamic {
    iiUiJs {
        iiShowUi(self, api)
        js("undefined")
    }
    return js("undefined")
}

private fun iiShowUi(self: dynamic, api: dynamic): dynamic {
    try {
        // 原实现这里读的是 CA.IntelliSense.ui，不是闭包里的 this。
        if (iiTruthy(js("CA").IntelliSense.ui)) return js("undefined")
        if (!iiTruthy(self.prompt)) {
            self.adptcon = js("null")
            self.apply = { z: dynamic -> iiShowApply(self, api, z) }
            self.vmaker = { _holder: dynamic -> iiShowVmaker() }
            self.vbinder = { holder: dynamic, s: dynamic, _i: dynamic, _a: dynamic ->
                iiShowVbinder(self, holder, s)
            }
            self.prompt = iiNewTextViewJs()
            self.prompt.setLayoutParams(iiNewAbsParamsJs(-1, -2))
            self.prompt.setPadding(iiDp(20), iiDp(10), iiDp(20), iiDp(10))
            self.prompt.setTypeface(iiOr(js("G").Typeface.MONOSPACE, js("G").Typeface.DEFAULT))
            self.prompt.setLineSpacing(10, 1)
            js("Common").applyStyle(self.prompt, "textview_default", 2)
            self.list = iiNewListViewJs()
            self.list.setOnItemClickListener(iiNewItemClickListenerJs { parent: dynamic, view: dynamic, pos: dynamic, id: dynamic ->
                iiShowItemClick(api, parent, view, pos, id)
            })
            self.list.setOnItemLongClickListener(iiNewItemLongClickListenerJs { parent: dynamic, view: dynamic, pos: dynamic, id: dynamic ->
                iiShowItemLongClick(self, api, parent, view, pos, id)
            })
            self.list.addOnLayoutChangeListener(iiNewLayoutChangeListenerJs { v: dynamic, l: dynamic, t: dynamic, r: dynamic, b: dynamic,
                                                                              ol: dynamic, ot: dynamic, or: dynamic, ob: dynamic ->
                iiShowLayoutChange(self, api, v, l, t, r, b, ol, ot, or, ob)
            })
            self.list.addHeaderView(self.prompt)
            self.list.setLayoutParams(iiNewFrameParams2Js(-1, -1))
            if (iiLooseEq(js("G").style, "Material")) {
                // Fixed：Android 5.0以下FastScroller会尝试将RhinoListAdapter强转为BaseAdapter
                self.list.setFastScrollEnabled(true)
                self.list.setFastScrollAlwaysVisible(false)
            }
            js("CA").showAssist.initContent(self.list)
            js("PWM").registerResetFlag(js("CA").IntelliSense, "ui")
            js("PWM").registerResetFlag(self, "prompt")
        }
        js("CA").IntelliSense.ui = self.list
        js("CA").showAssist.con.addView(self.list)
    } catch (e: dynamic) {
        js("erp")(e)
    }
    return js("undefined")
}

private fun iiShowApply(self: dynamic, api: dynamic, z: dynamic): dynamic {
    iiUiJs {
        iiShowApplyUi(self, api, z)
        js("undefined")
    }
    return js("undefined")
}

private fun iiShowApplyUi(self: dynamic, api: dynamic, z: dynamic): dynamic {
    try {
        self.prompt.setText(iiOr(z.prompt[0], ""))
        try {
            iiNewUrlJs(z.help)
            js("CA").showAssist.postHelp(0, z.help)
        } catch (e: dynamic) {
            js("CA").showAssist.postHelp(
                1,
                iiOr(z.help, "暂时没有帮助，以后会加上的啦")
            )
        }
        if (iiTruthy(self.adptcon)) {
            self.adptcon.setArray(z.input)
        } else {
            val a = iiNewSimpleListAdapter5Js(
                z.input.slice(),
                self.vmaker,
                self.vbinder,
                js("null"),
                true
            )
            self.adptcon = iiSimpleGetControllerJs(a)
            self.list.setAdapter(a)
        }
    } catch (e: dynamic) {
        js("erp")(e)
    }
    return js("undefined")
}

private fun iiShowVmaker(): dynamic {
    val view = iiNewTextViewJs()
    view.setLayoutParams(iiNewAbsParamsJs(-1, -2))
    js("Common").applyStyle(view, "textview_default", 3)
    return view
}

private fun iiShowVbinder(self: dynamic, holder: dynamic, s: dynamic): dynamic {
    val target = holder.self
    if (iiTruthy(self.keep)) {
        target.setPadding(iiDp(15), iiDp(15), iiDp(15), iiDp(15))
    } else {
        target.setPadding(iiDp(15), iiDp(2), iiDp(15), iiDp(2))
    }
    target.setText(s)
    return js("undefined")
}

private fun iiShowItemClick(
    api: dynamic,
    parent: dynamic,
    view: dynamic,
    pos: dynamic,
    id: dynamic
): dynamic {
    try {
        if (iiLooseEq(pos, 0)) {
            js("CA").IntelliSense.showMoreUsage()
            return js("undefined")
        }
        // 原实现从 CA.IntelliSense.output/input 取当前列表数据。
        val intelli = js("CA").IntelliSense
        val a = intelli.output[intelli.input[iiSub(pos, parent.getHeaderViewsCount())]]
        if (iiInstanceOf(a, js("Function"))) {
            a()
        } else if (iiTruthy(a)) {
            js("CA").cmd.setText(iiString(a))
            js("CA").showGen.activate(false)
        }
    } catch (e: dynamic) {
        js("erp")(e)
    }
    return js("undefined")
}

private fun iiShowItemLongClick(
    self: dynamic,
    api: dynamic,
    parent: dynamic,
    view: dynamic,
    pos: dynamic,
    id: dynamic
): dynamic {
    try {
        if (iiLooseEq(pos, 0)) {
            js("CA").IntelliSense.showMoreUsage()
            return true
        }
        // 原实现从 CA.IntelliSense.output/input 取当前列表数据。
        val intelli = js("CA").IntelliSense
        val a = intelli.output[intelli.input[iiSub(pos, parent.getHeaderViewsCount())]]
        if (iiTruthy(a) && !iiInstanceOf(a, js("Function"))) {
            val metrics = js("Common").getMetrics()
            if (iiTruthy(self.lastToast)) self.lastToast.cancel()
            self.lastToast = iiToastMakeTextJs(js("ctx"), iiString(a), 0)
            val rect = iiNewRectJs()
            view.getGlobalVisibleRect(rect)
            self.lastToast.setGravity(
                js("G").Gravity.CENTER,
                iiSub(rect.centerX(), iiDiv(metrics[0], 2)),
                iiSub(rect.centerY(), iiDiv(metrics[1], 2))
            )
            self.lastToast.show()
        }
        return true
    } catch (e: dynamic) {
        js("erp")(e)
        return true
    }
}

private fun iiShowLayoutChange(
    self: dynamic,
    api: dynamic,
    v: dynamic,
    l: dynamic,
    t: dynamic,
    r: dynamic,
    b: dynamic,
    ol: dynamic,
    ot: dynamic,
    or: dynamic,
    ob: dynamic
): dynamic {
    try {
        val isKeep = iiOr(
            iiGt(
                iiSub(b, t),
                iiMul(iiMul(js("Common").theme.textsize[3], js("G").sp), 8)
            ),
            js("CA").settings.keepWhenIME
        )
        if (iiLooseEq(self.keep, isKeep)) return js("undefined")
        self.keep = isKeep
        if (iiTruthy(isKeep)) {
            self.prompt.setPadding(iiDp(20), iiDp(10), iiDp(20), iiDp(10))
        } else {
            self.prompt.setPadding(iiDp(20), iiDp(2), iiDp(20), iiDp(2))
        }
        iiPostJs(v) {
            js("CA").IntelliSense.apply()
            js("undefined")
        }
    } catch (e: dynamic) {
        js("erp")(e)
    }
    return js("undefined")
}

private fun iiHide(api: dynamic): dynamic {
    iiUiJs {
        iiHideUi(api)
        js("undefined")
    }
    return js("undefined")
}

private fun iiHideUi(api: dynamic): dynamic {
    try {
        // 原实现读写的都是 CA.IntelliSense.ui。
        if (!iiTruthy(js("CA").IntelliSense.ui)) return js("undefined")
        js("CA").showAssist.con.removeView(js("CA").IntelliSense.ui)
        js("CA").IntelliSense.ui = js("null")
    } catch (e: dynamic) {
        js("erp")(e)
    }
    return js("undefined")
}

private fun iiShowMoreUsage(api: dynamic): dynamic {
    val pp = iiNewSpannableStringBuilderJs()
    val l = iiLength(js("CA").IntelliSense.prompt)
    pp.append(api.prompt[0])
    var i = 1
    while (i < l) {
        pp.append("\n\n")
        pp.append(api.prompt[i])
        i++
    }
    js("Common").showTextDialog(pp)
    return js("undefined")
}

// ---------------- getParserCompletions ----------------

private fun iiAddEnumItems(
    api: dynamic,
    enumName: dynamic,
    valueStart: dynamic,
    valueEnd: dynamic,
    result: dynamic
) {
    val enumData = api.library.enums[enumName]
    if (!iiTruthy(enumData)) return
    val keys = iiForInKeys(enumData)
    var i = 0
    while (i < iiLength(keys)) {
        val id = keys[i]
        if (!iiHasOwn(enumData, id)) {
            i++
            continue
        }
        val displayName = enumData[id]
        val newText = iiAdd(iiAdd("\"", id), "\"")
        val item = iiObject()
        item.label = iiAdd(iiAdd(id, " - "), displayName)
        item.insertText = newText
        val range = iiObject()
        range.start = iiObject()
        range.start.line = 0
        range.start.character = valueStart
        range.end = iiObject()
        range.end.line = 0
        range.end.character = valueEnd
        item.textEdit = iiObject()
        item.textEdit.range = range
        item.textEdit.newText = newText
        result.push(item)
        i++
    }
}

private fun iiGetParserCompletions(
    api: dynamic,
    parserType: dynamic,
    ps: dynamic,
    cursorOffset: dynamic,
    node: dynamic
): dynamic {
    var valueStart: dynamic
    var valueEnd: dynamic
    var value: dynamic

    if (iiTruthy(node) && (iiStrictEq(node.type, "string") || iiStrictEq(node.type, "number") ||
            iiStrictEq(node.type, "boolean") || iiStrictEq(node.type, "null"))
    ) {
        valueStart = node.offset
        valueEnd = iiAdd(node.offset, node.length)
        value = iiSubstring(ps, valueStart, valueEnd)
        if (iiStrictEq(node.type, "string") && iiGe(iiLength(value), 2) &&
            iiStrictEq(iiCharAt(value, 0), "\"") &&
            iiStrictEq(iiCharAt(value, iiSub(iiLength(value), 1)), "\"")
        ) {
            value = iiSubstring(value, 1, iiSub(iiLength(value), 1))
        }
    } else {
        valueStart = cursorOffset
        valueEnd = cursorOffset
        value = ""
    }

    val result = iiArray()
    if (iiStrictEq(parserType, "selector")) {
        val selResult = api.procSelector(iiObject(), value)
        if (iiTruthy(selResult) && iiTruthy(selResult.recommend)) {
            val selKeys = iiForInKeys(selResult.recommend)
            var si = 0
            while (si < iiLength(selKeys)) {
                val selKey = selKeys[si]
                if (!iiHasOwn(selResult.recommend, selKey)) {
                    si++
                    continue
                }
                val selVal = selResult.recommend[selKey]
                val escapedVal = iiEscapeSelectorValueJs(selVal)
                val newText = iiAdd(iiAdd("\"", escapedVal), "\"")
                var selCursor = iiAdd(iiAdd(valueStart, 1), iiLength(escapedVal))
                val eqPos = iiIndexOf(escapedVal, "=")
                if (iiGe(eqPos, 0)) {
                    selCursor = iiAdd(iiAdd(iiAdd(valueStart, 1), eqPos), 1)
                }
                val item = iiObject()
                item.label = selKey
                item.insertText = newText
                val range = iiObject()
                range.start = iiObject()
                range.start.line = 0
                range.start.character = valueStart
                range.end = iiObject()
                range.end.line = 0
                range.end.character = valueEnd
                item.textEdit = iiObject()
                item.textEdit.range = range
                item.textEdit.newText = newText
                item._selectorCursor = selCursor
                result.push(item)
                si++
            }
        }
    } else if (iiStrictEq(iiIndexOf(parserType, "enum:"), 0)) {
        iiAddEnumItems(api, iiSubstringFrom(parserType, 5), valueStart, valueEnd, result)
    } else if (iiTruthy(api.library.enums[parserType])) {
        iiAddEnumItems(api, parserType, valueStart, valueEnd, result)
    }
    return result
}

// ---------------- isSelectorComplete / parseSelectorPath ----------------

private fun iiIsSelectorComplete(inputStr: dynamic): dynamic {
    val stack = iiArray() // 用于跟踪未闭合的括号
    var inQuote = false // 标记是否在引号内
    var leftBrace = 0
    var rightBrace = 0 // 统计大括号数量
    var leftBracket = 0
    var rightBracket = 0 // 统计中括号数量
    var selectorEnd = -1 // 完整选择器的结束位置

    // 遍历输入字符串的每个字符
    var i = 0
    while (i < iiLength(inputStr)) {
        val c = iiCharAt(inputStr, i)

        // 处理引号（字符串内的内容忽略括号匹配）
        if (iiStrictEq(c, "\"")) inQuote = !inQuote
        if (inQuote) {
            i++
            continue
        }

        // 处理开括号
        if (iiStrictEq(c, "{")) {
            stack.push(c)
            leftBrace++
        }
        if (iiStrictEq(c, "[")) {
            stack.push(c)
            leftBracket++
        }

        // 处理闭括号
        if (iiStrictEq(c, "}")) {
            rightBrace++
            // 如果栈顶是匹配的开括号，则弹出
            if (iiGt(iiLength(stack), 0) &&
                iiStrictEq(stack[iiSub(iiLength(stack), 1)], "{")
            ) {
                stack.pop()
            }
        }
        if (iiStrictEq(c, "]")) {
            rightBracket++
            if (iiGt(iiLength(stack), 0) &&
                iiStrictEq(stack[iiSub(iiLength(stack), 1)], "[")
            ) {
                stack.pop()
            }
            // 如果栈已清空且不在引号内，记录选择器结束位置
            if (iiStrictEq(iiLength(stack), 0) && !inQuote) {
                selectorEnd = i + 1
                break
            }
        }
        i++
    }

    val debugInfo = iiObject()
    debugInfo.leftBrace = leftBrace
    debugInfo.rightBrace = rightBrace
    debugInfo.leftBracket = leftBracket
    debugInfo.rightBracket = rightBracket
    debugInfo.remainingStack = stack.slice() // 未闭合的括号栈
    debugInfo.inQuote = inQuote // 是否在引号内
    debugInfo.selectorEnd = selectorEnd // 选择器结束位置

    val result = iiObject()
    // 有效的选择器：栈清空、引号关闭、括号匹配
    result.isValid = iiStrictEq(iiLength(stack), 0) && !inQuote &&
        leftBrace == rightBrace && leftBracket == rightBracket
    result.debugInfo = debugInfo
    return result
}

/**
 * 按逗号分割字符串，但忽略嵌套结构内的逗号。
 */
private fun iiSplitByComma(str: dynamic): dynamic {
    val segments = iiArray()
    var braceCount = 0
    var bracketCount = 0 // 跟踪括号嵌套深度
    var inQuote = false // 是否在引号内
    var lastSplit = 0 // 上次分割的位置

    var i = 0
    while (i < iiLength(str)) {
        val char = iiCharAt(str, i)

        // 处理引号
        if (iiStrictEq(char, "\"")) inQuote = !inQuote
        if (inQuote) {
            i++
            continue
        }

        // 更新括号计数
        if (iiStrictEq(char, "{")) braceCount++
        else if (iiStrictEq(char, "}")) braceCount--
        if (iiStrictEq(char, "[")) bracketCount++
        else if (iiStrictEq(char, "]")) bracketCount--

        // 在顶层（不在嵌套结构内）遇到逗号时分割
        if (iiStrictEq(char, ",") && braceCount == 0 && bracketCount == 0) {
            segments.push(iiSubstring(str, lastSplit, i))
            lastSplit = i + 1 // 更新分割位置
        }
        i++
    }

    // 添加最后一段
    segments.push(iiSubstring(str, lastSplit, iiLength(str)))
    return segments
}

/**
 * 查找顶层的等号（忽略嵌套结构内的等号），未找到返回 -1。
 */
private fun iiFindTopLevelEqual(str: dynamic): Int {
    var braceCount = 0
    var bracketCount = 0 // 括号嵌套深度
    var inQuote = false // 是否在引号内

    var j = 0
    while (j < iiLength(str)) {
        val c = iiCharAt(str, j)

        // 处理引号
        if (iiStrictEq(c, "\"")) inQuote = !inQuote
        if (inQuote) {
            j++
            continue
        }

        // 更新括号计数
        if (iiStrictEq(c, "{")) braceCount++
        else if (iiStrictEq(c, "}")) braceCount--
        if (iiStrictEq(c, "[")) bracketCount++
        else if (iiStrictEq(c, "]")) bracketCount--

        // 在顶层找到等号
        if (iiStrictEq(c, "=") && braceCount == 0 && bracketCount == 0) {
            return j
        }
        j++
    }
    return -1 // 未找到
}

private fun iiSelectorPathResult(
    stack: dynamic,
    state: dynamic,
    currentInput: dynamic,
    keys: dynamic
): dynamic {
    val o = iiObject()
    o.stack = stack
    o.state = state
    o.currentInput = currentInput
    o.keys = keys
    return o
}

/**
 * 递归解析选择器字符串的核心函数。
 */
private fun iiRecursiveParse(
    currentStr: dynamic,
    parentStack: dynamic,
    keys: dynamic
): dynamic {
    var keyStore = keys
    if (iiLooseEq(keyStore, js("undefined"))) keyStore = iiArray()
    val str = iiTrim(currentStr)
    val stack = parentStack.slice() // 复制父级栈

    // === 处理数组开头 '[' ===
    if (iiStartsWith(str, "[")) {
        // 判断是否是顶层数组
        val isTopLevel = iiStrictEq(iiLength(parentStack), 0)
        // 推入对应的占位符（顶层为{...}，嵌套为[...]）
        stack.push(if (isTopLevel) "{...}" else "[...]")

        // 提取数组内容（去掉开头的'['）
        val innerContent = iiSliceFrom(str, 1)
        // 按逗号分割数组元素
        val items = iiSplitByComma(innerContent)
        var itemIndex = 0
        while (itemIndex < iiLength(items)) {
            val item = items[itemIndex]
            keyStore.push(iiTrim(iiSubstring(item, 0, iiFindTopLevelEqual(item))))
            itemIndex++
        }

        // 获取最后一个元素（当前活跃部分）
        val activeItem = iiTrim(items[iiSub(iiLength(items), 1)])

        // 如果最后一个元素为空
        if (iiStrictEq(activeItem, "")) {
            return if (iiStrictEq(stack[iiSub(iiLength(stack), 1)], "{...}")) {
                // 对象上下文：等待键
                iiSelectorPathResult(stack, "wait_key", "", keyStore)
            } else {
                // 数组上下文：等待数组元素
                iiSelectorPathResult(stack, "wait_value_array", "", keyStore)
            }
        }

        // 递归解析活跃元素
        return iiRecursiveParse(activeItem, stack, keyStore)
    }

    // === 处理对象开头 '{' ===
    if (iiStartsWith(str, "{")) {
        // 推入对象占位符
        stack.push("{...}")

        // 提取对象内容（去掉开头的'{'）
        val innerContent = iiSliceFrom(str, 1)
        // 按逗号分割键值对
        val pairs = iiSplitByComma(innerContent)
        // 获取最后一个键值对
        val activeItem = iiTrim(pairs[iiSub(iiLength(pairs), 1)])

        // 如果最后一个键值对为空
        if (iiStrictEq(activeItem, "")) {
            // 等待键
            return iiSelectorPathResult(stack, "wait_key", "", keyStore)
        }

        // 递归解析活跃元素
        return iiRecursiveParse(activeItem, stack, keyStore)
    }

    // === 处理键值对 ===
    // 查找顶层的等号（键值对分隔符）
    val equalIndex = iiFindTopLevelEqual(str)

    // 如果找到等号
    if (iiStrictEq(equalIndex, -1)) {
        // === 处理没有等号的字符串 ===
        // 如果是空字符串
        if (iiStrictEq(str, "")) {
            return if (iiGt(iiLength(stack), 0) &&
                iiStrictEq(stack[iiSub(iiLength(stack), 1)], "[...]")
            ) {
                // 在数组中等待元素
                iiSelectorPathResult(stack, "wait_value_array", "", keyStore)
            } else {
                // 等待键
                iiSelectorPathResult(stack, "wait_key", "", keyStore)
            }
        }

        // 如果在对象上下文中
        if (iiGt(iiLength(stack), 0) &&
            iiStrictEq(stack[iiSub(iiLength(stack), 1)], "{...}")
        ) {
            // 等待键（用户正在输入键名）
            return iiSelectorPathResult(stack, "wait_key", str, keyStore)
        }

        // 默认情况：等待值
        return iiSelectorPathResult(stack, "wait_value", str, keyStore)
    } else {
        // 分割键和值
        val key = iiTrim(iiSubstring(str, 0, equalIndex))
        val value = iiTrim(iiSubstring(str, iiAdd(equalIndex, 1), iiLength(str)))

        // 如果栈顶是对象占位符，替换为实际键名
        if (iiGt(iiLength(stack), 0) &&
            iiStrictEq(stack[iiSub(iiLength(stack), 1)], "{...}")
        ) {
            stack.pop()
        }
        stack.push(key)

        // 如果值是嵌套结构（数组或对象）
        if (iiStartsWith(value, "[") || iiStartsWith(value, "{")) {
            // 递归解析嵌套值
            return iiRecursiveParse(value, stack, keyStore)
        } else {
            // 等待值输入
            stack.push("...")
            return iiSelectorPathResult(stack, "wait_value", value, keyStore)
        }
    }
}

private fun iiParseSelectorPath(api: dynamic, inputStr: dynamic): dynamic {
    // 首先检查选择器是否完整
    val selectorCompleteResult = api.isSelectorComplete(inputStr)

    // 如果选择器完整，直接返回完成状态
    if (iiTruthy(selectorCompleteResult.isValid)) {
        val complete = iiObject()
        complete.stack = iiArray()
        complete.state = "complete"
        complete.debug = selectorCompleteResult.debugInfo
        complete.currentInput = ""
        complete.keys = iiArray()
        return complete
    }

    // 开始递归解析
    val result = iiRecursiveParse(iiTrim(inputStr), iiArray(), js("undefined"))
    // 添加调试信息
    result.debug = selectorCompleteResult.debugInfo
    return result
}

// ---------------- getSelectorParamCompletions / getSchemaByContext / removeKeysFromSchema ----------------

private fun iiGetSelectorParamCompletions(
    input: dynamic,
    base: dynamic,
    selectors: dynamic,
    addtext: dynamic,
    sort: dynamic
): dynamic {
    // Common.toast(`getSelectorParamCompletions(...)`)
    val completions = iiObject()
    val sortedKeys = iiKeys(selectors)
    val add = iiOr(addtext, "") // addtext 默认为空字符串
    var i = 0
    while (i < iiLength(sortedKeys)) {
        val key = sortedKeys[i]
        var displayText: dynamic
        val value = selectors[key]
        displayText = if (iiStrictEq(iiTypeof(value), "object") && iiTruthy(value.name)) {
            // 如果值是一个对象并且有 name 属性
            iiAdd(iiAdd(key, " - "), value.name)
        } else {
            // 如果值是一个字符串
            iiAdd(iiAdd(key, " - "), value)
        }
        if (iiTruthy(input) && iiLt(iiIndexOf(displayText, input), 0)) {
            i++
            continue
        }
        var newBase = base
        if (iiTruthy(input) && iiEndsWith(newBase, input)) {
            newBase = iiSlice(newBase, 0, iiNeg(iiLength(input)))
        }
        completions[displayText] = iiAdd(iiAdd(newBase, key), add)
        i++
    }

    // 如果需要排序，根据 displayText 排序
    if (iiTruthy(sort)) {
        val sortedCompletions = iiObject()
        val completionKeys = iiKeys(completions)
        completionKeys.sort()
        var si = 0
        while (si < iiLength(completionKeys)) {
            val key = completionKeys[si]
            sortedCompletions[key] = completions[key]
            si++
        }
        return sortedCompletions
    }

    return completions
}

private fun iiGetSchemaByContext(api: dynamic, contextValue: dynamic, type: dynamic): dynamic {
    val blockStates = iiStateList(api, type)

    var i = 0
    while (i < iiLength(blockStates)) {
        val item = blockStates[i]
        val ctx = item.context
        if (iiIsArray(ctx)) {
            var j = 0
            while (j < iiLength(ctx)) {
                if (iiStrictEq(ctx[j], contextValue)) {
                    return iiOr(item.schema, js("null"))
                }
                j++
            }
        }
        i++
    }
    return js("null")
}

private fun iiRemoveKeysFromSchema(schema: dynamic, keys: dynamic): dynamic {
    if (!iiTruthy(schema) || iiStrictNe(iiTypeof(schema), "object")) return iiObject()

    val result = iiObject() // 浅拷贝
    val schemaKeys = iiForInKeys(schema)
    var i = 0
    while (i < iiLength(schemaKeys)) {
        val k = schemaKeys[i]
        if (iiHasOwn(schema, k) && iiStrictEq(iiIndexOf(keys, k), -1)) {
            result[k] = schema[k]
        }
        i++
    }
    return result
}


// ---------------- 安装入口（ui 块） ----------------

fun installCaIntelliSenseUi(api: dynamic) {
    val old = api.IntelliSense
    val isApi = if (iiTruthy(old)) old else iiObject()

    isApi.showHelp = { iiShowHelp(isApi) }
    isApi.show = iiShowFactoryJs { self: dynamic -> iiShow(self, isApi) }
    isApi.hide = { iiHide(isApi) }
    isApi.showMoreUsage = { iiShowMoreUsage(isApi) }
    isApi.getParserCompletions =
        { parserType: dynamic, ps: dynamic, cursorOffset: dynamic, node: dynamic ->
            iiGetParserCompletions(isApi, parserType, ps, cursorOffset, node)
        }
    isApi.isSelectorComplete = { inputStr: dynamic -> iiIsSelectorComplete(inputStr) }
    isApi.parseSelectorPath = { inputStr: dynamic -> iiParseSelectorPath(isApi, inputStr) }
    isApi.getSelectorParamCompletions =
        { input: dynamic, base: dynamic, selectors: dynamic, addtext: dynamic, sort: dynamic ->
            iiGetSelectorParamCompletions(input, base, selectors, addtext, sort)
        }
    isApi.getSchemaByContext = { contextValue: dynamic, type: dynamic ->
        iiGetSchemaByContext(isApi, contextValue, type)
    }
    isApi.removeKeysFromSchema = { schema: dynamic, keys: dynamic ->
        iiRemoveKeysFromSchema(schema, keys)
    }

    api.IntelliSense = isApi
}
