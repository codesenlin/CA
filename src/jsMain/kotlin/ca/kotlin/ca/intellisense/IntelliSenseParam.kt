@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

/**
 * intellisense param 块：matchParam（含 jsonPro / status / enum / command）。
 *
 * 依赖 core 块安装在 `CA.IntelliSense` 上的 proc / procCmd / procParams /
 * procPosition / matchString / assistJSON 等方法，以及 ui 块的
 * getParserCompletions / parseSelectorPath / getSchemaByContext 等；这些都在
 * 运行期按 `api.xxx` 取用，manifest 顺序是 core → param → ui。
 */

// ---------------- matchParam ----------------

private fun iiMatchParam(api: dynamic, cp: dynamic, ps: dynamic, parsedParams: dynamic): dynamic {
    var r: dynamic
    var t: dynamic
    var t2: dynamic
    var t3: dynamic
    val type = cp.type

    if (iiStrictEq(type, "text") || iiStrictEq(type, "rawjson")) {
        r = iiObject()
        r.length = iiLength(ps)
        r.canFinish = true
    } else if (iiStrictEq(type, "nbt") || iiStrictEq(type, "json")) {
        r = iiObject()
        r.input = iiArrayOf("插入JSON")
        val menu = iiObject()
        menu["插入JSON"] = {
            js("CA").IntelliSense.assistJSON(cp)
            js("undefined")
        }
        r.menu = menu
        r.length = iiLength(ps)
        r.canFinish = true
    } else if (iiStrictEq(type, "jsonPro")) {
        r = iiMatchParamJsonPro(api, cp, ps)
    } else if (iiStrictEq(type, "status")) {
        // 方块状态补全（param 形如 {"type":"status","subject":"block"}）
        r = iiMatchParamStatus(api, cp, ps, parsedParams)
    } else if (iiStrictEq(type, "plain")) {
        t = cp.name
        if (iiTruthy(cp.prompt)) t = iiAdd(iiAdd(t, " - "), cp.prompt)
        r = iiObject()
        r.input = iiArrayOf(t)
        r.output = iiObject()
        r.output[t] = cp.name
        if (iiStartsWith(ps, iiAdd(cp.name, " ")) || iiLooseEq(ps, cp.name)) {
            r.length = iiLength(cp.name)
            r.canFinish = true
        } else if (iiGe(iiIndexOf(cp.name, ps), 0) ||
            (iiTruthy(cp.prompt) && iiGe(iiIndexOf(cp.prompt, ps), 0))
        ) {
            r.length = iiLength(ps)
            r.canFinish = false
        } else {
            return iiDescription(iiAdd("不可为", ps))
        }
    } else if (iiStrictEq(type, "selector")) {
        r = api.procSelector(cp, ps)
        if (!iiTruthy(r) || !iiGe(r.length, 0)) return r
    } else if (iiStrictEq(type, "uint")) {
        t = iiFirstToken(ps)
        if (!iiTestUintJs(t)) return iiDescription(iiAdd(t, "不是自然数"))
        r = iiObject()
        r.length = iiLength(t)
        r.canFinish = iiGt(iiLength(t), 0)
    } else if (iiStrictEq(type, "int")) {
        t = iiFirstToken(ps)
        if (!iiTestIntJs(t)) return iiDescription(iiAdd(t, "不是整数"))
        r = iiObject()
        r.length = iiLength(t)
        // 原实现是 `t.length && !isNaN(t)`，0 会原样成为 0 而不是 false。
        r.canFinish = iiAnd(iiLength(t), iiNot(iiIsNaN(t)))
    } else if (iiStrictEq(type, "float")) {
        t = iiFirstToken(ps)
        t2 = iiExecFloatJs(t)
        if (!iiTruthy(t2)) return iiDescription(iiAdd(t, "不是数值"))
        r = iiObject()
        r.length = iiLength(t)
        // 原实现是 `t.length && t2[3]`，值可能是字符串。
        r.canFinish = iiAnd(iiLength(t), t2[3])
    } else if (iiStrictEq(type, "relative")) {
        t = iiFirstToken(ps)
        t2 = iiExecRelativeJs(t)
        if (!iiTruthy(t2)) return iiDescription(iiAdd(t, "不是数值"))
        r = iiObject()
        r.length = iiLength(t)
        r.input = iiArrayOf("~ - 相对标识符")
        r.assist = iiObject()
        r.assist["~ - 相对标识符"] = "~"
        // 原实现是 `t2[5] || t2[1] && !t2[2].length`。
        r.canFinish = iiOr(t2[5], iiAnd(t2[1], iiNot(iiLength(t2[2]))))
    } else if (iiStrictEq(type, "position")) {
        r = api.procPosition(cp, ps)
        if (!iiTruthy(r) || !iiGe(r.length, 0)) return r
    } else if (iiStrictEq(type, "custom")) {
        t = iiNewRegExpExec(cp.input, ps)
        if (!iiTruthy(t)) return iiDescription(iiAdd(t, "不满足指定的条件"))
        r = iiObject()
        r.length = iiLength(t[0])
        r.canFinish = iiRegExpTest(cp.finish, ps)
    } else if (iiStrictEq(type, "enum")) {
        r = iiMatchParamEnum(api, cp, ps)
    } else if (iiStrictEq(type, "command")) {
        r = iiMatchParamCommand(api, ps)
    } else if (iiStrictEq(type, "subcommand")) {
        r = iiMatchParamSubcommand(api, cp, ps)
    } else if (iiStrictEq(type, "string")) {
        t = iiFirstToken(ps)
        r = iiObject()
        r.length = iiLength(t)
        r.canFinish = iiGt(iiLength(t), 0)
    } else {
        t = iiFirstToken(ps)
        r = iiObject()
        r.length = iiLength(t)
        r.canFinish = true
    }

    if (!iiTruthy(cp.suggestion)) return r
    t = if (iiInstanceOf(cp.suggestion, js("Object"))) {
        cp.suggestion
    } else {
        api.library.enums[cp.suggestion]
    }
    t2 = iiSlice(ps, 0, r.length)
    api.matchString(t2, t, r)
    return r
}

// ---------------- matchParam: jsonPro ----------------

private fun iiMatchParamJsonPro(api: dynamic, cp: dynamic, ps: dynamic): dynamic {
    val schema = api.library.jsonSchema[cp.schema]
    if (!iiTruthy(schema)) {
        val r = iiObject()
        r.length = iiLength(ps)
        r.canFinish = false
        r.description = iiAdd("找不到Schema: ", cp.schema)
        return r
    }

    // 获取或创建缓存的 Language Service
    var ls = api.jsonLanguageServices[cp.schema]
    if (!iiTruthy(ls)) {
        val options = iiObject()
        options.schemaRequestService = { _uri: dynamic -> js("null") }
        ls = iiJsonLanguageService(options)
        val schemaEntry = iiObject()
        schemaEntry.uri = iiAdd(iiAdd("ca://", cp.schema), ".json")
        schemaEntry.fileMatch = iiArrayOf("ca://json.json")
        schemaEntry.schema = schema
        val config = iiObject()
        config.schemas = iiArrayOf(schemaEntry)
        ls.configure(config)
        api.jsonLanguageServices[cp.schema] = ls
    }

    // 计算光标位置
    var cursorOffset: dynamic =
        if (!iiIsUndefined(cp._cursorOffset)) cp._cursorOffset else iiLength(ps)
    if (iiLt(cursorOffset, 0)) cursorOffset = 0
    if (iiGt(cursorOffset, iiLength(ps))) cursorOffset = iiLength(ps)

    // 创建 TextDocument 并获取补全
    val doc = iiTextDocumentCreate("ca://json.json", "json", 1, ps)
    val jsonDoc = ls.parseJSONDocument(doc)
    var completions: dynamic = js("null")
    try {
        val position = iiObject()
        position.line = 0
        position.character = cursorOffset
        val completionResult = ls.doComplete(doc, position, jsonDoc)
        completions = if (iiTruthy(completionResult) && iiTruthy(completionResult.value)) {
            completionResult.value
        } else {
            completionResult
        }
    } catch (e: dynamic) {
        iiLogE(iiAdd("doComplete 错误: ", e))
    }

    // 如果光标在 score.name 字段，添加选择器补全
    var selectorNode: dynamic = js("null")
    if (iiTruthy(jsonDoc.root) && iiGe(cursorOffset, 0) && iiLe(cursorOffset, iiLength(ps))) {
        selectorNode = iiFindNodeAtOffset(jsonDoc.root, cursorOffset, true)
    }
    if (iiTruthy(selectorNode) && iiTruthy(selectorNode.parent) &&
        iiStrictEq(selectorNode.parent.type, "property") &&
        iiTruthy(selectorNode.parent.keyNode) &&
        iiStrictEq(selectorNode.parent.keyNode.value, "name")
    ) {
        val prop = selectorNode.parent
        val scoreObj = prop.parent
        if (iiTruthy(scoreObj) && iiStrictEq(scoreObj.type, "object") &&
            iiTruthy(scoreObj.parent) && iiStrictEq(scoreObj.parent.type, "property") &&
            iiTruthy(scoreObj.parent.keyNode) &&
            iiStrictEq(scoreObj.parent.keyNode.value, "score")
        ) {
            val valueNode = iiOr(prop.valueNode, selectorNode)
            val valueStart = valueNode.offset
            val valueEnd = iiAdd(valueNode.offset, valueNode.length)
            var nameValue = iiSubstring(ps, valueStart, valueEnd)
            if (iiGe(iiLength(nameValue), 2) &&
                iiStrictEq(iiCharAt(nameValue, 0), "\"") &&
                iiStrictEq(iiCharAt(nameValue, iiSub(iiLength(nameValue), 1)), "\"")
            ) {
                nameValue = iiSubstring(nameValue, 1, iiSub(iiLength(nameValue), 1))
            }
            val selResult = api.procSelector(iiObject(), nameValue)
            if (iiTruthy(selResult) && iiTruthy(selResult.recommend)) {
                if (!iiTruthy(completions)) {
                    completions = iiObject()
                    completions.items = iiArray()
                }
                if (!iiTruthy(completions.items)) completions.items = iiArray()
                val selKeys = iiForInKeys(selResult.recommend)
                var si = 0
                while (si < iiLength(selKeys)) {
                    val selKey = selKeys[si]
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
                    completions.items.push(item)
                    si++
                }
            }
        }
    }

    // 通用 ca:parser 处理：根据 Schema 自定义属性调用项目解析器
    try {
        val matchingSchemas = jsonDoc.getMatchingSchemas(schema, cursorOffset)
        var parserType: dynamic = js("null")
        var parserNode: dynamic = js("null")
        var mi = 0
        while (mi < iiLength(matchingSchemas)) {
            val ms = matchingSchemas[mi]
            if (iiTruthy(ms.schema) && iiTruthy(ms.schema["ca:parser"])) {
                parserType = ms.schema["ca:parser"]
                parserNode = ms.node
                break
            }
            mi++
        }
        if (iiTruthy(parserType)) {
            val parserItems = api.getParserCompletions(parserType, ps, cursorOffset, parserNode)
            if (iiTruthy(parserItems) && iiGt(iiLength(parserItems), 0)) {
                if (!iiTruthy(completions)) {
                    completions = iiObject()
                    completions.items = iiArray()
                }
                if (!iiTruthy(completions.items)) completions.items = iiArray()
                var pi = 0
                while (pi < iiLength(parserItems)) {
                    completions.items.push(parserItems[pi])
                    pi++
                }
            }
        }
    } catch (e: dynamic) {
        // 解析器补全失败不影响主流程
    }

    // 转换结果
    val r = iiObject()
    r.length = iiLength(ps)
    r.canFinish = false
    r.input = iiArray()
    r.output = iiObject()
    r.prompt = iiArray()
    val completionLabels = iiArray()

    if (iiTruthy(completions) && iiTruthy(completions.items)) {
        val items = completions.items
        var itemIndex = 0
        while (itemIndex < iiLength(items)) {
            val item = items[itemIndex]
            val label = item.label
            var newText = iiOr(item.insertText, label)
            var start: dynamic = cursorOffset
            var end: dynamic = cursorOffset

            if (iiTruthy(item.textEdit)) {
                newText = item.textEdit.newText
                start = item.textEdit.range.start.character
                end = item.textEdit.range.end.character
            }

            // 计算光标位置（基于 Snippet 占位符 $1）
            val snippetText = if (iiTruthy(item.textEdit)) {
                item.textEdit.newText
            } else {
                item.insertText
            }
            var cursorInParam: dynamic = start
            cursorInParam = if (!iiIsUndefined(item._selectorCursor)) {
                item._selectorCursor
            } else {
                val snippetPos = if (iiTruthy(snippetText)) iiIndexOf(snippetText, "$1") else -1
                if (iiTruthy(snippetText) && iiGe(snippetPos, 0)) {
                    iiAdd(start, snippetPos)
                } else {
                    iiAdd(start, iiLength(newText))
                }
            }

            // 去掉 Snippet 占位符
            newText = iiRemoveSnippetJs(newText)

            // 记录是否是对象/数组插入（必须在逗号补全之前记录）
            val isObjectOrArray = iiGt(iiLength(newText), 0) &&
                (iiStrictEq(iiCharAt(newText, 0), "{") || iiStrictEq(iiCharAt(newText, 0), "["))

            // 自动补全逗号（当插入对象/数组且前面是 } 或 ] 时）
            if (isObjectOrArray && iiGt(start, 0)) {
                val prevChar = iiCharAt(ps, iiSub(start, 1))
                if (iiStrictEq(prevChar, "}") || iiStrictEq(prevChar, "]")) {
                    newText = iiAdd(",", newText)
                    cursorInParam = iiAdd(cursorInParam, 1)
                }
            }

            val replacedParam = iiAdd(
                iiAdd(iiSubstring(ps, 0, start), newText),
                iiSubstringFrom(ps, end)
            )

            // 获取字段说明（来自 Schema 的 description）
            var displayLabel: dynamic = label
            var desc: dynamic = item.detail

            // 补全项 detail 中文映射（detail 才是 "New object"/"New array"）
            if (iiStrictEq(desc, "New object")) desc = "新建对象"
            else if (iiStrictEq(desc, "New array")) desc = "新建数组"
            if (!iiTruthy(desc) && iiTruthy(item.documentation)) {
                if (iiStrictEq(iiTypeof(item.documentation), "string")) {
                    desc = item.documentation
                } else if (iiTruthy(item.documentation.value)) {
                    desc = item.documentation.value
                }
            }
            if (iiTruthy(desc)) {
                displayLabel = iiAdd(iiAdd(label, " - "), iiSplit(desc, "\n")[0])
            }

            // 模拟检测：插入后在光标位置是否还有补全选项
            // 如果插入的是对象/数组，但光标位置不合法，则过滤掉
            var isValidCompletion = true
            if (isObjectOrArray) {
                val simDoc = iiTextDocumentCreate("ca://json.json", "json", 1, replacedParam)
                val simJsonDoc = ls.parseJSONDocument(simDoc)
                // 如果光标在根节点范围外部，说明这个位置不合法
                if (iiTruthy(simJsonDoc.root) &&
                    iiGt(cursorInParam, iiAdd(simJsonDoc.root.offset, simJsonDoc.root.length))
                ) {
                    isValidCompletion = false
                } else {
                    val simPos = iiObject()
                    simPos.line = 0
                    simPos.character = cursorInParam
                    val simResult = ls.doComplete(simDoc, simPos, simJsonDoc)
                    val simCompletions = if (iiTruthy(simResult) && iiTruthy(simResult.value)) {
                        simResult.value
                    } else {
                        simResult
                    }
                    if (!iiTruthy(simCompletions) || !iiTruthy(simCompletions.items) ||
                        iiStrictEq(iiLength(simCompletions.items), 0)
                    ) {
                        isValidCompletion = false
                    }
                }
            }

            if (isValidCompletion) {
                completionLabels.push(displayLabel)
                val output = iiObject()
                output.text = replacedParam
                output.cursor = cursorInParam
                r.output[displayLabel] = output
            }
            itemIndex++
        }
    }

    // 引号/括号扫描 + 闭合检测 + 字段导航（合并为一次扫描）
    val unclosed = iiArray()
    val stringPositions = iiArray()
    val navLabels = iiArray()
    var inQuote = false
    var escapeNext = false
    var idx = 0
    while (idx < iiLength(ps)) {
        val ch = iiCharAt(ps, idx)
        if (escapeNext) {
            escapeNext = false
            idx++
            continue
        }
        if (iiStrictEq(ch, "\\")) {
            escapeNext = true
            idx++
            continue
        }
        if (iiStrictEq(ch, "\"")) {
            if (!inQuote) {
                inQuote = true
                unclosed.push("quote")
                stringPositions.push(idx + 1) // 字符串内容起始位置（引号后）
            } else {
                inQuote = false
                unclosed.pop()
            }
            idx++
            continue
        }
        if (!inQuote) {
            if (iiStrictEq(ch, "{")) {
                unclosed.push("brace")
            } else if (iiStrictEq(ch, "}")) {
                var j = iiLength(unclosed) - 1
                while (j >= 0) {
                    if (iiStrictEq(unclosed[j], "brace")) {
                        unclosed.splice(j, 1)
                        break
                    }
                    j--
                }
            } else if (iiStrictEq(ch, "[")) {
                unclosed.push("bracket")
            } else if (iiStrictEq(ch, "]")) {
                var j2 = iiLength(unclosed) - 1
                while (j2 >= 0) {
                    if (iiStrictEq(unclosed[j2], "bracket")) {
                        unclosed.splice(j2, 1)
                        break
                    }
                    j2--
                }
            }
        }
        idx++
    }

    // 闭合提示（一次只闭合最内层的一个）
    val closeLabels = iiArray()
    val lastUnclosed: dynamic =
        if (iiGt(iiLength(unclosed), 0)) unclosed[iiSub(iiLength(unclosed), 1)] else js("null")
    if (iiStrictEq(lastUnclosed, "quote")) {
        closeLabels.push("\" - 闭合引号")
        r.output["\" - 闭合引号"] = iiObject()
        r.output["\" - 闭合引号"].text = iiAdd(ps, "\"")
        r.output["\" - 闭合引号"].cursor = iiAdd(iiLength(ps), 1)
    } else if (iiStrictEq(lastUnclosed, "brace")) {
        closeLabels.push("} - 闭合对象")
        r.output["} - 闭合对象"] = iiObject()
        r.output["} - 闭合对象"].text = iiAdd(ps, "}")
        r.output["} - 闭合对象"].cursor = iiAdd(iiLength(ps), 1)
    } else if (iiStrictEq(lastUnclosed, "bracket")) {
        closeLabels.push("] - 闭合数组")
        r.output["] - 闭合数组"] = iiObject()
        r.output["] - 闭合数组"].text = iiAdd(ps, "]")
        r.output["] - 闭合数组"].cursor = iiAdd(iiLength(ps), 1)
    }
    if (iiGt(iiLength(stringPositions), 0)) {
        var prevPos: dynamic = -1
        var nextPos: dynamic = -1
        var si = 0
        while (si < iiLength(stringPositions)) {
            if (iiLt(stringPositions[si], cursorOffset)) prevPos = stringPositions[si]
            if (iiGt(stringPositions[si], cursorOffset) && iiLt(nextPos, 0)) {
                nextPos = stringPositions[si]
            }
            si++
        }
        // 边界回退（循环）
        if (iiLt(prevPos, 0)) {
            prevPos = stringPositions[iiSub(iiLength(stringPositions), 1)]
        }
        if (iiLt(nextPos, 0)) nextPos = stringPositions[0]

        navLabels.push("◀ 上一个字段")
        r.output["◀ 上一个字段"] = iiObject()
        r.output["◀ 上一个字段"].text = ps
        r.output["◀ 上一个字段"].cursor = prevPos
        navLabels.push("▶ 下一个字段")
        r.output["▶ 下一个字段"] = iiObject()
        r.output["▶ 下一个字段"].text = ps
        r.output["▶ 下一个字段"].cursor = nextPos
    }

    // JSON 报错检测
    val allErrors = iiArray()
    // 语法错误（jsonc-parser）
    if (iiTruthy(jsonDoc.errors) && iiGt(iiLength(jsonDoc.errors), 0)) {
        val errors = jsonDoc.errors
        var ei = 0
        while (ei < iiLength(errors)) {
            val err = errors[ei]
            var errMsg: dynamic = "JSON语法错误"
            val code = err.error
            if (iiStrictEq(code, 1)) errMsg = "非法符号"
            else if (iiStrictEq(code, 3)) errMsg = "缺少属性名"
            else if (iiStrictEq(code, 4)) errMsg = "缺少值"
            else if (iiStrictEq(code, 5)) errMsg = "缺少冒号"
            else if (iiStrictEq(code, 6)) errMsg = "缺少逗号"
            else if (iiStrictEq(code, 7)) errMsg = "缺少右大括号"
            else if (iiStrictEq(code, 8)) errMsg = "缺少右中括号"
            else if (iiStrictEq(code, 12)) errMsg = "字符串未闭合"
            val allError = iiObject()
            allError.offset = err.offset
            allError.message = errMsg
            allErrors.push(allError)
            ei++
        }
    }
    // Schema 验证错误
    val validationResult = ls.doValidation(doc, jsonDoc)
    val diagnostics = if (iiTruthy(validationResult) && iiTruthy(validationResult.value)) {
        validationResult.value
    } else {
        validationResult
    }
    if (iiTruthy(diagnostics) && iiGt(iiLength(diagnostics), 0)) {
        var di = 0
        while (di < iiLength(diagnostics)) {
            val d = diagnostics[di]
            if (iiStrictEq(d.severity, 1)) { // Error
                var errMsg: dynamic = d.message
                // 这里的错误信息比较长且不友好，做个映射转换一下
                if (iiStrictEq(errMsg, "Expected a JSON object, array or literal.")) errMsg = "需要 对象、数组、字面量"
                else if (iiStrictEq(errMsg, "End of file expected.")) errMsg = "需要文件结束符"
                else if (iiStrictEq(errMsg, "Value expected")) errMsg = "需要值"
                else if (iiStrictEq(errMsg, "Property expected")) errMsg = "需要属性名"
                else if (iiStrictEq(errMsg, "Expected comma")) errMsg = "需要 ,"
                else if (iiStrictEq(errMsg, "Expected comma or closing bracket")) errMsg = "需要 , 或 ]"
                else if (iiStrictEq(errMsg, "Expected comma or closing brace")) errMsg = "需要 , 或 }"
                else if (iiStrictEq(errMsg, "Colon expected")) errMsg = "需要 :"
                else if (iiStrictEq(errMsg, "Trailing comma")) errMsg = "多余的 ,"
                else if (iiStrictEq(errMsg, "Property keys must be doublequoted")) errMsg = "属性名必须用\" \"包裹"
                else if (iiStrictEq(errMsg, "Invalid number format.")) errMsg = "数字格式无效"
                else if (iiStrictEq(errMsg, "Invalid unicode sequence in string.")) errMsg = "字符串中的 Unicode 序列无效"
                else if (iiStrictEq(errMsg, "Invalid escape character in string.")) errMsg = "字符串中的转义字符无效"
                else if (iiStrictEq(errMsg, "Unexpected end of string.")) errMsg = "字符串未闭合"
                else if (iiStrictEq(errMsg, "Unexpected end of comment.")) errMsg = "注释未闭合"
                else if (iiStrictEq(errMsg, "Unexpected end of number.")) errMsg = "数字未结束"
                else if (iiStrictEq(errMsg, "Invalid characters in string. Control characters must be escaped.")) errMsg = "字符串中包含非法字符"
                else if (iiStrictEq(errMsg, "Duplicate object key")) errMsg = "重复的对象键"
                val allError = iiObject()
                allError.offset = d.range.start.character
                allError.message = errMsg
                allErrors.push(allError)
            }
            di++
        }
    }
    var errorNavLabel: dynamic = js("null")
    if (iiGt(iiLength(allErrors), 0)) {
        allErrors.sort(iiSortOffsetAscJs)
        val firstError = allErrors[0]
        val pp = iiNewSpannableStringBuilderJs()
        js("appendSSB")(
            pp,
            iiAdd(
                iiAdd(
                    iiAdd("JSON错误：", firstError.message),
                    iiAdd(" (位置: ", firstError.offset)
                ),
                ")"
            ),
            iiNewForegroundColorSpanJs(js("Common").theme.criticalcolor)
        )
        r.prompt.push(pp)
        errorNavLabel = "跳到报错位置"
        r.output[errorNavLabel] = iiObject()
        r.output[errorNavLabel].text = ps
        r.output[errorNavLabel].cursor = firstError.offset
    }

    // 组装列表顺序：导航 → 补全 → 闭合 → 报错跳转
    r.input = iiConcat3(navLabels, completionLabels, closeLabels)
    if (iiTruthy(errorNavLabel)) r.input.push(errorNavLabel)

    // CA 的 output 约定是「字符串」：proc 里会做 u + output[k]。
    // 社区版这里给的是 { text, cursor } 对象，直接拼会变成 "[object Object]"，
    // 所以统一降级成字符串（光标只能落在末尾，暂时放弃精确跳转）。
    val outputKeys = iiKeys(r.output)
    var oi = 0
    while (oi < iiLength(outputKeys)) {
        val k = outputKeys[oi]
        val v = r.output[k]
        if (iiTruthy(v) && iiStrictEq(iiTypeof(v), "object") &&
            iiStrictEq(iiTypeof(v.text), "string")
        ) {
            r.output[k] = v.text
        }
        oi++
    }
    return r
}

// ---------------- matchParam: status ----------------

private fun iiMatchParamStatus(
    api: dynamic,
    cp: dynamic,
    ps: dynamic,
    parsedParams: dynamic
): dynamic {
    var stateSchema: dynamic
    var subParam: dynamic
    var subRec: dynamic
    var prefix: dynamic

    val recommend = iiObject()
    var recommendEnums: dynamic = iiObject()

    val r = iiObject()
    r.length = iiLength(ps)
    r.canFinish = false
    r.recommend = iiObject()
    r.input = iiArray()

    if (!iiStrictEq(iiCharAt(ps, 0), "[")) {
        // 没在写方块状态
        r.length = 0
        r.canFinish = true
        return r
    }

    val selResult: dynamic = api.parseSelectorPath(ps)
    if (iiLooseEq(selResult.state, "complete")) {
        r.length = selResult.debug.selectorEnd
        r.canFinish = true
        return r
    }

    // 上下文取上一个参数的原始值（比如 setblock 的方块 id）
    val contextValue: dynamic = if (iiTruthy(parsedParams) && iiGt(iiLength(parsedParams), 0)) {
        parsedParams[iiSub(iiLength(parsedParams), 1)]
    } else {
        ""
    }
    val curInput: dynamic = iiOr(selResult.currentInput, "")
    stateSchema = api.getSchemaByContext(contextValue, cp.subject)
    if (!iiTruthy(stateSchema)) {
        stateSchema = iiObject()
        r.description = "无法找到该命令的状态参数信息"
    }
    val pathArr: dynamic = if (iiTruthy(selResult.stack)) selResult.stack.slice() else iiArray()
    val selKeys: dynamic = selResult.keys

    if (iiLooseEq(selResult.state, "wait_key")) {
        recommendEnums = api.getSelectorParamCompletions(
            curInput,
            ps,
            api.removeKeysFromSchema(stateSchema, selKeys),
            "="
        )
    } else if (iiLooseEq(selResult.state, "wait_value")) {
        if (iiGe(iiLength(curInput), 1)) {
            recommend[", - 下一个参数"] = iiAdd(ps, ",")
            recommend["] - 结束参数"] = iiAdd(ps, "] ")
        }
        val stateKey = pathArr[iiSub(iiLength(pathArr), 2)]
        if (iiTruthy(stateKey) && iiTruthy(stateSchema[stateKey])) {
            subParam = api.matchParam(stateSchema[stateKey], curInput, iiArray())
            subRec = iiOr(
                if (iiTruthy(subParam)) iiOr(subParam.output, subParam.recommend) else js("null"),
                iiObject()
            )
            prefix = iiSlice(ps, 0, iiAdd(iiLastIndexOf(ps, "="), 1))
            val recKeys = iiForInKeys(subRec)
            var ri = 0
            while (ri < iiLength(recKeys)) {
                val rk = recKeys[ri]
                if (iiHasOwn(subRec, rk)) recommendEnums[rk] = iiAdd(prefix, subRec[rk])
                ri++
            }
        }
    }

    val enumKeys = iiForInKeys(recommendEnums)
    var ei = 0
    while (ei < iiLength(enumKeys)) {
        val ek = enumKeys[ei]
        if (iiHasOwn(recommendEnums, ek)) recommend[ek] = recommendEnums[ek]
        ei++
    }
    r.recommend = recommend
    r.input = iiKeys(recommend)
    return r
}

// ---------------- matchParam: enum ----------------

private fun iiMatchParamEnum(api: dynamic, cp: dynamic, ps: dynamic): dynamic {
    val t: dynamic = if (iiInstanceOf(cp.list, js("Object"))) {
        cp.list
    } else {
        api.library.enums[cp.list]
    }
    if (!iiTruthy(t)) iiThrowNewError("无法找到指定枚举类型")

    val r = iiObject()
    r.output = iiObject()
    r.canFinish = false
    r.length = -1

    if (iiIsArray(t)) {
        val ac = iiAccelClassifyArray(t, ps)
        val flags = ac.flags
        r.length = ac.length
        r.canFinish = ac.canFinish
        r.input = iiArray()
        var i = 0
        while (i < iiLength(flags)) {
            if (!iiTruthy(flags[i])) {
                i++
                continue
            }
            val e = t[i]
            r.output[e] = e
            r.input.push(e)
            i++
        }
        r.input.sort()
    } else {
        val t2 = iiArray()
        r.input = iiArray()
        val cache = api.enumClassifyCache
        val keys: dynamic
        val descs: dynamic
        if (iiTruthy(cache) && iiStrictEq(cache.src, t)) {
            keys = cache.keys
            descs = cache.descs
        } else {
            keys = iiKeys(t)
            descs = iiArray()
            var i = 0
            while (i < iiLength(keys)) {
                descs.push(t[keys[i]])
                i++
            }
            val newCache = iiObject()
            newCache.src = t
            newCache.keys = keys
            newCache.descs = descs
            api.enumClassifyCache = newCache
        }
        val flags = iiAccelClassify(keys, descs, ps)
        var i = 0
        while (i < iiLength(keys)) {
            val f = flags[i]
            if (iiStrictEq(f, 0)) {
                i++
                continue
            }
            val e = keys[i]
            if (iiStrictEq(f, 1)) {
                r.length = iiMax(r.length, iiLength(e))
                r.canFinish = true
            } else {
                r.length = iiMax(r.length, iiLength(ps))
            }
            val d = t[e]
            if (iiTruthy(d)) {
                r.output[iiAdd(iiAdd(e, " - "), d)] = e
                r.input.push(iiAdd(iiAdd(e, " - "), d))
            } else {
                r.output[e] = e
                t2.push(e)
            }
            i++
        }
        r.input.sort()
        t2.sort()
        r.input = iiConcat2(r.input, t2)
    }
    if (iiLt(r.length, 0)) {
        r.description = iiAdd(ps, "不是有效的元素")
    }
    return r
}

// ---------------- matchParam: command / subcommand ----------------

private fun iiMatchParamCommand(api: dynamic, ps: dynamic): dynamic {
    val t = api.procCmd(ps)
    if (!iiTruthy(t)) return iiDescription("不是合法的命令格式")
    val t2 = t.prompt[0]
    val t3 = iiIndexOf(iiString(t2), "\n")

    val r = iiObject()
    r.length = if (iiLt(t.mode, 0)) -1 else iiLength(t.source)
    r.input = t.input
    r.output = iiObject()
    r.menu = iiObject()
    r.canFinish = t.canFinish
    r.description = iiString(t2.subSequence(iiAdd(t3, 1), t2.length()))
    r.tag = t2.subSequence(0, t3)

    val keys = iiForInKeys(t.output)
    var i = 0
    while (i < iiLength(keys)) {
        val k = keys[i]
        if (iiInstanceOf(t.output[k], js("Function"))) {
            r.menu[k] = t.output[k]
        } else {
            r.output[k] = t.output[k]
        }
        i++
    }
    return r
}

private fun iiMatchParamSubcommand(api: dynamic, cp: dynamic, ps: dynamic): dynamic {
    val t = iiObject()
    t.source = iiAdd(iiAdd(cp.mainCommand, " "), ps)
    t.cmdname = cp.mainCommand
    t.hasSlash = false
    t.strParam = ps
    t.input = iiArray()
    t.output = iiObject()
    t.prompt = iiArray()
    t.patterns = iiArray()
    t.help = js("null")
    t.canFinish = false
    api.procParams(t)

    val t2 = t.prompt[0]
    val t3 = iiIndexOf(iiString(t2), "\n")
    val r = iiObject()
    r.length = if (iiLt(t.mode, 0)) -1 else iiLength(ps)
    r.input = t.input
    r.output = iiObject()
    r.menu = iiObject()
    r.canFinish = t.canFinish
    r.description = iiString(t2.subSequence(iiAdd(t3, 1), t2.length()))
    r.tag = t2.subSequence(iiAdd(iiLength(t.cmdname), 1), t3)

    val keys = iiForInKeys(t.output)
    var i = 0
    while (i < iiLength(keys)) {
        val k = keys[i]
        if (iiInstanceOf(t.output[k], js("Function"))) {
            r.menu[k] = t.output[k]
        } else {
            r.output[k] = iiSliceFrom(t.output[k], iiAdd(iiLength(t.cmdname), 1))
        }
        i++
    }
    return r
}


// ---------------- 安装入口（param 块） ----------------

fun installCaIntelliSenseParam(api: dynamic) {
    val old = api.IntelliSense
    val isApi = if (iiTruthy(old)) old else iiObject()
    // core 缺块时 matchParam 的 jsonPro 分支会读这个表；补一个空表避免读 undefined。
    if (!iiTruthy(isApi.jsonLanguageServices)) isApi.jsonLanguageServices = iiObject()

    isApi.matchParam = { cp: dynamic, ps: dynamic, parsedParams: dynamic ->
        iiMatchParam(isApi, cp, ps, parsedParams)
    }

    api.IntelliSense = isApi
}
