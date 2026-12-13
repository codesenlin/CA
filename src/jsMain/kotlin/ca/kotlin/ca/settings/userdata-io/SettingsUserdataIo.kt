@file:Suppress("LocalVariableName")

package ca.kotlin.ca.settings

/**
 * settings-userdata-io：「用户数据」页 + 导入/导出/错误记录（方案 E 块，原 L1760–2079）。
 * 该块同时覆盖 importSettings / exportSettings / manageErrors / listErrors。
 */

private fun casBuildUserdata(api: dynamic, self: dynamic): dynamic {
    val userdata = casArray()

    val history = casObj()
    history.name = "管理历史"
    history.type = "custom"
    history.get = { casAdd(casAdd("共有", casLength(api.his)), "条记录") }
    history.onclick = { fset: dynamic ->
        api.showHistoryEdit(js("null"), {
            fset()
            if (casTruthy(api.history)) api.showHistory()
            js("undefined")
        })
        js("undefined")
    }
    userdata.push(history)

    val favorite = casObj()
    favorite.name = "管理收藏"
    favorite.type = "custom"
    favorite.get = { casAdd(casAdd("共有", casLength(api.fav)), "条记录") }
    favorite.onclick = { fset: dynamic ->
        api.showFavoriteEdit(js("null"), {
            fset()
            if (casTruthy(api.history)) api.showHistory()
            js("undefined")
        })
        js("undefined")
    }
    userdata.push(favorite)

    val historyCap = casObj()
    historyCap.name = "历史记录容量"
    historyCap.type = "seekbar"
    historyCap.current = casThis1Js { it: dynamic, p: dynamic ->
        if (casLooseEq(p, 0)) "不保存历史" else casAdd(it.list[p], "条")
    }
    historyCap.list = casArray(0, 1, 3, 5, 8, 10, 20, 30, 50, 100, 200)
    historyCap.max = 10
    historyCap.get = casThis0Js { it: dynamic ->
        val k = it.list.indexOf(api.settings.histroyCount)
        if (casLt(k, 0)) 200 else it.list[k]
    }
    historyCap.set = casThis1Js { it: dynamic, v: dynamic ->
        api.settings.histroyCount = casParseInt(it.list[v])
        if (casTruthy(api.settings.histroyCount)) api.his.splice(api.settings.histroyCount)
        js("undefined")
    }
    userdata.push(historyCap)

    val customExp = casObj()
    customExp.name = "管理自定义短语"
    customExp.type = "custom"
    customExp.get = { casAdd(casAdd("共有", casLength(api.settings.customExpression)), "条短语") }
    customExp.onclick = { fset: dynamic ->
        api.showCustomExpEdit({
            fset()
            js("undefined")
        })
        js("undefined")
    }
    userdata.push(customExp)

    val tips = casObj()
    tips.name = "每日提示"
    tips.type = "custom"
    tips.get = { casAdd(casAdd("共", casLength(api.tips)), "条") }
    tips.onclick = { fset: dynamic ->
        val input = casObj()
        input.title = "每日提示"
        input.defaultValue = api.tips.join("\n")
        input.callback = { s: dynamic ->
            if (!casTruthy(s)) {
                api.tips = api.defalutTips
            } else {
                val parts = s.split("\n")
                api.settings.customTips = parts
                api.tips = parts
            }
            fset()
            js("undefined")
        }
        js("Common").showInputDialog(input)
        js("undefined")
    }
    userdata.push(tips)

    val importData = casObj()
    importData.name = "导入用户数据"
    importData.type = "custom"
    importData.onclick = {
        val opts = casObj()
        opts.mimeType = "*/*"
        opts.file = { f: dynamic ->
            try {
                api.importSettings(f)
            } catch (e: dynamic) {
                js("Common").toast(casAdd("导入用户数据失败\n", e))
            }
            js("ExternalStorage").tryReleaseImportFile(f)
            js("undefined")
        }
        js("ExternalStorage").showImportActions(opts)
        js("undefined")
    }
    userdata.push(importData)

    val exportData = casObj()
    exportData.name = "导出用户数据"
    exportData.type = "custom"
    exportData.onclick = {
        api.exportSettings()
        js("undefined")
    }
    userdata.push(exportData)

    val importRelease = casObj()
    importRelease.name = "导入正式版数据"
    importRelease.type = "custom"
    importRelease.hidden = { casLooseEq(js("BuildConfig").variants, "release") }
    importRelease.onclick = {
        val confirm = casObj()
        confirm.title = "确定导入正式版数据？"
        confirm.description = "*此操作无法撤销"
        confirm.callback = { id: dynamic ->
            if (casLooseEq(id, 0)) {
                js("G").ui({
                    try {
                        api.importSettings(casNewFile1(casAdd(js("MapScript").baseDir, "xero_commandassist.dat")))
                    } catch (e: dynamic) {
                        js("erp")(e)
                    }
                    js("undefined")
                })
            }
            js("undefined")
        }
        js("Common").showConfirmDialog(confirm)
        js("undefined")
    }
    userdata.push(importRelease)

    val restore = casObj()
    restore.name = "恢复默认数据"
    restore.type = "custom"
    restore.onclick = {
        val confirm = casObj()
        confirm.title = "确定恢复默认？"
        confirm.description = "*此操作无法撤销"
        confirm.callback = { id: dynamic ->
            if (casLooseEq(id, 0)) {
                js("G").ui({
                    try {
                        api.resetGUI()
                        js("SafeFileUtils").delete(casNewFile1(api.profilePath))
                        // 配置已删，readAgreement 归零。这里不能同步等协议：
                        // 设置页还在，弹窗出不来，主线程会卡在 awaitPromise 上。
                        // 先跳过协议完成初始化，再异步弹协议让用户重新同意。
                        try {
                            js("ScriptInterface").clearPrivacyConsent()
                        } catch (e: dynamic) {
                            js("erp")(e)
                        }
                        api.suppressAgreement = true
                        try {
                            api.initialize()
                        } finally {
                            api.suppressAgreement = false
                        }
                        api.showAgreement({
                            api.trySave()
                            js("undefined")
                        })
                        js("Common").toast("命令助手已重新启动")
                    } catch (e: dynamic) {
                        js("erp")(e)
                    }
                    js("undefined")
                })
            }
            js("undefined")
        }
        js("Common").showConfirmDialog(confirm)
        js("undefined")
    }
    userdata.push(restore)

    return userdata
}

// ---------------- 导入 / 导出 / 错误记录 / resetGUI ----------------

private fun casImportSettings(api: dynamic, f: dynamic) {
    var bytes: dynamic = js("undefined")
    try {
        bytes = js("SafeFileUtils").readUnsafe(f)
    } catch (e: dynamic) {
        js("Common").toast(casAdd("配置导入失败\n", e))
        return
    }
    api.resetGUI()
    js("SafeFileUtils").write(casNewFile1(api.profilePath), bytes)
    api.initialize()
    js("Common").toast("配置已导入")
}

private fun casExportSettings(api: dynamic) {
    api.trySave()

    val exportItem = casObj()
    exportItem.text = "导出"
    exportItem.onclick = {
        val opts = casObj()
        opts.mimeType = "application/octet-stream"
        opts.hint = "ca_settings.dat"
        opts.export = { uri: dynamic ->
            try {
                js("ExternalStorage").copy(js("ExternalStorage").toUri(api.profilePath), uri)
                js("Common").toast("配置已导出")
            } catch (e: dynamic) {
                js("erp")(e, true)
                js("Common").toast(casAdd("文件保存失败，无法导出\n", e))
            }
            js("undefined")
        }
        js("ExternalStorage").showExportActions(opts)
        js("undefined")
    }

    val sendItem = casObj()
    sendItem.text = "发送"
    sendItem.path = casNewFile2(js("ctx").getExternalCacheDir(), "ca_settings.dat")
    sendItem.onclick = casThis0Js { it: dynamic ->
        try {
            js("Common").fileCopy(casNewFile1(api.profilePath), it.path)
            js("AndroidBridge").sendFile(it.path)
        } catch (e: dynamic) {
            js("Log").e(e)
            js("Common").toast(casAdd("发送配置文件失败\n", e))
        }
        js("undefined")
    }

    js("Common").showOperateDialog(casArray(exportItem, sendItem))
}

private fun casManageErrors(api: dynamic) {
    val f = casNewFile2(js("MapScript").baseDir, "com.xero.ca.error.log")
    if (!casTruthy(f.isFile())) {
        js("Common").toast("无错误记录")
        return
    }

    var intent: dynamic = js("undefined")
    try {
        // 原实现把 Intent 的构造、setDataAndType、addFlags 全放在 try 里并 return；
        // 任何一步抛错时整个 intent 都是 undefined，这里同样只在全部成功后才赋值。
        val created = casNewViewIntent()
        created.setDataAndType(js("AndroidBridge").fileToUri(f), "text/plain")
        val flags = casBitOr(
            casBitOr(
                js("android.content.Intent").FLAG_GRANT_READ_URI_PERMISSION,
                js("android.content.Intent").FLAG_GRANT_WRITE_URI_PERMISSION
            ),
            js("android.content.Intent").FLAG_ACTIVITY_NEW_TASK
        )
        created.addFlags(flags)
        intent = created
    } catch (e: dynamic) {
        js("Log").e(e)
    }

    val open = casObj()
    open.text = "打开"
    open.intent = intent
    open.onclick = casThis0Js { it: dynamic ->
        js("AndroidBridge").startActivity(it.intent)
        js("undefined")
    }
    open.hidden = casThis0Js { it: dynamic ->
        !casTruthy(it.intent)
    }

    val view = casObj()
    view.text = "查看"
    view.onclick = {
        api.listErrors()
        js("undefined")
    }

    val send = casObj()
    send.text = "发送"
    send.onclick = {
        js("AndroidBridge").sendFile(f)
        js("undefined")
    }

    val clear = casObj()
    clear.text = "清空"
    clear.onclick = {
        f.delete()
        js("Common").toast("错误信息已清空")
        js("undefined")
    }

    js("Common").showOperateDialog(casArray(open, view, send, clear))
}

private fun casListErrors() {
    val f = js("Common").readFile(casAdd(js("MapScript").baseDir, "com.xero.ca.error.log"), "")
    if (casLength(f) == 0) return
    val a = f.slice(9).split("\n* ")
    a.reverse()
    js("Common").showListChooser(a, { id: dynamic ->
        js("Common").setClipboardText(a[id])
        js("Common").toast("错误信息已复制")
        js("undefined")
    })
}

// ---------------- 安装（页面注册 + API 覆盖） ----------------

fun installCaSettingsUserdataIo(api: dynamic) {
    casSettingsRegistry().pages.userdata = { a: dynamic, s: dynamic ->
        casBuildUserdata(a, s)
    }

    api.importSettings = casVoid1Js { f: dynamic ->
        casImportSettings(api, f)
    }
    api.exportSettings = casVoid0Js {
        casExportSettings(api)
    }
    api.manageErrors = casVoid0Js {
        casManageErrors(api)
    }
    api.listErrors = casVoid0Js {
        casListErrors()
    }
}
