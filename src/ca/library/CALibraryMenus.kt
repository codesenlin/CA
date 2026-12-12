@file:Suppress("LocalVariableName")

package ca.kotlin.ca

import ca.kotlin.core.*

/**
 * CA.Library lazy 块：管理拓展包的菜单与动作。
 *
 * 覆盖导入/打开/新建/更新/编辑/导出/快捷方式/复制/锁定/排序/安全级别/启用禁用等
 * 全部“点开菜单后”的逻辑。入口函数由 installCaLibraryMenus 写进
 * Library.__lazy.menus，library-man 打开管理界面时读取；因此 manifest 里
 * 本块要排在 library-man 之前。
 */

private fun caLibraryContextMenuImpl(self: dynamic, api: dynamic): dynamic {
    val importItem = clObject()
    importItem.text = "从文件中导入"
    importItem.description = "导入外置拓展包"
    importItem.onclick = { _v: dynamic, _tag: dynamic ->
        caLibraryImportFiles(self, api)
        js("undefined")
    }
    importItem.hidden = { clGe(api.settings.securityLevel, 4) }

    val openItem = clObject()
    openItem.text = "从外部存储加载"
    openItem.description = "从外部存储中加载外置拓展包"
    openItem.onclick = { _v: dynamic, _tag: dynamic ->
        caLibraryOpenFiles(self, api)
        js("undefined")
    }
    openItem.hidden = { clLooseNe(api.settings.securityLevel, 0) }

    val createItem = clObject()
    createItem.text = "新建拓展包"
    createItem.description = "新建一个不包含内容的空包"
    createItem.onclick = { _v: dynamic, _tag: dynamic ->
        caLibraryCreateFile(self, api)
        js("undefined")
    }
    createItem.hidden = { clLooseNe(api.settings.securityLevel, 0) }

    val refreshItem = clObject()
    refreshItem.text = "刷新"
    refreshItem.description = "刷新所有的拓展包"
    refreshItem.onclick = { _v: dynamic, _tag: dynamic ->
        api.Library.clearCache()
        self.postTask({ cb: dynamic ->
            cb(true) {
                js("Common").toast("刷新成功")
                js("undefined")
            }
            js("undefined")
        })
        js("undefined")
    }

    val updateItem = clObject()
    updateItem.text = "检测更新"
    updateItem.description = "连接网络检测所有拓展包是否有更新"
    updateItem.hidden = { clLooseNe(api.settings.libraryAutoUpdate, 0) }
    updateItem.onclick = { _v: dynamic, _tag: dynamic ->
        self.postTask({ cb: dynamic ->
            caLibraryUpdateLibraries(api, cb, 1)
            js("undefined")
        })
        js("undefined")
    }

    val updateDownloadItem = clObject()
    updateDownloadItem.text = "检测更新并下载"
    updateDownloadItem.description = "连接网络检测所有拓展包是否有更新，如果有就下载更新"
    updateDownloadItem.hidden = { clLooseNe(api.settings.libraryAutoUpdate, 1) }
    updateDownloadItem.onclick = { _v: dynamic, _tag: dynamic ->
        self.postTask({ cb: dynamic ->
            caLibraryUpdateLibraries(api, cb, 2)
            js("undefined")
        })
        js("undefined")
    }

    val securityItem = caSecurityMenuItem(self, api)

    val versionItem = clObject()
    versionItem.text = "切换版本"
    versionItem.description = "切换命令所属版本"
    versionItem.onclick = { _v: dynamic, _tag: dynamic ->
        js("NeteaseAdapter").switchVersion({
            api.checkFeatures()
            self.postTask({ cb: dynamic ->
                cb(true) {
                    js("Common").toast(clAdd("版本已切换为", clAdd(clGetMinecraftVersion(), "。")))
                    js("undefined")
                }
                js("undefined")
            })
            js("undefined")
        })
        js("undefined")
    }

    val ignoreItem = clObject()
    ignoreItem.text = "忽略版本"
    ignoreItem.description = "暂时忽略版本限制"
    ignoreItem.hidden = {
        clLooseNe(api.settings.securityLevel, 0) || clTruthy(api.Library.ignoreVersion)
    }
    ignoreItem.onclick = { _v: dynamic, _tag: dynamic ->
        self.postTask({ cb: dynamic ->
            api.Library.ignoreVersion = true
            api.checkFeatures()
            cb(true) {
                js("Common").toast("版本限制已关闭")
                js("undefined")
            }
            js("undefined")
        })
        js("undefined")
    }

    val restoreIgnoreItem = clObject()
    restoreIgnoreItem.text = "取消忽略版本"
    restoreIgnoreItem.description = "取消忽略版本限制"
    restoreIgnoreItem.hidden = {
        clLooseNe(api.settings.securityLevel, 0) || !clTruthy(api.Library.ignoreVersion)
    }
    restoreIgnoreItem.onclick = { _v: dynamic, _tag: dynamic ->
        self.postTask({ cb: dynamic ->
            api.Library.ignoreVersion = false
            api.checkFeatures()
            cb(true) {
                js("Common").toast("版本限制已开启")
                js("undefined")
            }
            js("undefined")
        })
        js("undefined")
    }

    val restoreItem = clObject()
    restoreItem.text = "恢复默认"
    restoreItem.description = "将拓展包列表恢复为默认"
    restoreItem.onclick = { _v: dynamic, _tag: dynamic ->
        self.postTask({ cb: dynamic ->
            api.settings.enabledLibrarys.concat(
                api.settings.disabledLibrarys,
                api.settings.coreLibrarys
            ).forEach({ e: dynamic ->
                api.Library.removeLibrary(e)
                js("undefined")
            })
            api.Library.recommended.forEach({ e: dynamic ->
                api.Library.enableLibrary(e)
                js("undefined")
            })
            api.Library.defaultDisabled.forEach({ e: dynamic ->
                api.Library.disableLibrary(e)
                js("undefined")
            })
            api.Library.clearCache()
            cb(true) {
                js("Common").toast("已恢复为默认拓展包列表")
                js("undefined")
            }
            js("undefined")
        })
        js("undefined")
    }

    return clArray(
        importItem, openItem, createItem, refreshItem, updateItem, updateDownloadItem,
        securityItem, versionItem, ignoreItem, restoreIgnoreItem, restoreItem
    )
}

private fun caSecurityMenuItem(self: dynamic, api: dynamic): dynamic {
    val details = clObject()
    val level0 = clObject()
    level0.text = "禁用"
    level0.summary = "完全加载，不使用安全机制"
    level0.confirm = "切到这一档会关闭所有来源检查：任何文件（包括没打包、没签名的 .js/.json）都会被当作拓展包执行。\n恶意文件可以借此运行任意代码，确定要切换吗？"
    details["0"] = level0

    val level1 = clObject()
    level1.text = "低"
    level1.summary = "只放行打包过的拓展包"
    level1.confirm = "这一档会额外允许加载未签名的锁定包（LIBRARY），这类包没有来源保证。\n如果手上的包都已经签名，建议留在「中」。是否继续？"
    details["1"] = level1

    val level2 = clObject()
    level2.text = "中"
    level2.summary = "(推荐) 只加载签名包：官方 + 社区"
    level2.confirm = "「中」会加载社区签名的拓展包，它们的来源由各自拓展包源保证，没有官方背书。是否继续？"
    details["2"] = level2

    val level3 = clObject()
    level3.text = "高"
    level3.summary = "只加载官方签名"
    level3.confirm = "「高」会拒绝社区签名的拓展包（已安装的也不再加载），只保留官方签名和内置包。是否继续？"
    details["3"] = level3

    val level4 = clObject()
    level4.text = "严格"
    level4.summary = "只加载内置命令库"
    level4.confirm = "「严格」下只加载内置命令库，所有外部拓展包（包括已安装的）都不会生效。是否继续？"
    details["4"] = level4

    val item = clObject()
    item.text = "设置安全级别"
    item.secLevels = clArray(0, 1, 2, 3, 4)
    item.secLevelDetails = details
    item.onclick = clThis2Js { thisObj: dynamic, _v: dynamic, _tag: dynamic ->
        caSecurityLevelClick(self, api, thisObj)
        js("undefined")
    }
    item.hidden = clThis1Js { thisObj: dynamic, _tag: dynamic ->
        caSecurityLevelHidden(api, thisObj)
    }
    return item
}

private fun caSecurityLevelClick(self: dynamic, api: dynamic, item: dynamic) {
    val t = item.secLevels.indexOf(api.settings.securityLevel)
    val o = clObject()
    o.max = clSub(clLength(item.secLevels), 1)
    o.progress = if (clLt(t, 0)) 2 else t
    o.prompt = { progress: dynamic ->
        val d = item.secLevelDetails[item.secLevels[progress]]
        if (clTruthy(d)) clAdd(clAdd(d.text, "\n\n"), d.summary) else "未知安全级别"
    }
    o.callback = clThis1Js { thisObj: dynamic, progress: dynamic ->
        caSecurityLevelCallback(self, api, item, thisObj, progress)
        js("undefined")
    }
    o._refresh = clThis1Js { _thisObj: dynamic, progress: dynamic ->
        caSecurityLevelRefresh(self, api, item, progress)
        js("undefined")
    }
    js("Common").showSlider(o)
}

private fun caSecurityLevelCallback(
    self: dynamic, api: dynamic, item: dynamic, thisObj: dynamic, progress: dynamic
) {
    val target = item.secLevels[progress]
    val d = item.secLevelDetails[target]
    if (clLooseEq(target, api.settings.securityLevel)) return
    if (clTruthy(d.confirm) && clLt(target, api.settings.securityLevel)) {
        val o = clObject()
        o.title = "放宽安全级别"
        o.description = d.confirm
        o.callback = { id: dynamic ->
            if (clLooseEq(id, 0)) thisObj._refresh(progress)
            js("undefined")
        }
        js("Common").showConfirmDialog(o)
    } else {
        thisObj._refresh(progress)
    }
}

private fun caSecurityLevelRefresh(self: dynamic, api: dynamic, item: dynamic, progress: dynamic) {
    api.settings.securityLevel = item.secLevels[progress]
    api.Library.clearCache()
    self.postTask({ cb: dynamic ->
        cb(true) {
            val d = item.secLevelDetails[api.settings.securityLevel]
            js("Common").toast(
                clAdd(
                    clAdd("安全级别已切换为「", if (clTruthy(d)) d.text else "未知"),
                    "」"
                )
            )
            js("undefined")
        }
        js("undefined")
    })
}

private fun caSecurityLevelHidden(api: dynamic, item: dynamic): Boolean {
    val d = item.secLevelDetails[api.settings.securityLevel]
    item.description = if (clTruthy(d)) {
        clAdd("当前安全级别 ", d.text)
    } else {
        "当前安全级别未知"
    }
    return false
}

private fun caLibraryImportFiles(self: dynamic, api: dynamic) {
    val o = clObject()
    o.mimeType = "*/*"
    o.hint = "caclib/*/**"
    o.allowMultiple = true
    o.file = { files: dynamic ->
        self.postTask({ cb: dynamic ->
            val results = files.map({ f: dynamic ->
                api.Library.addLibrary(clString(js("ExternalStorage").toUri(f)))
            })
            val message = api.Library.summarizeAddResults(results)
            val done = {
                cb(true) {
                    js("Common").toast(message)
                    js("undefined")
                }
                js("undefined")
            }
            if (!clTruthy(api.Library.initLibrary(done))) done()
            js("undefined")
        })
        js("undefined")
    }
    js("ExternalStorage").showImportActions(o)
}

private fun caLibraryOpenFiles(self: dynamic, api: dynamic) {
    val o = clObject()
    o.mimeType = "*/*"
    o.allowMultiple = true
    o.callback = { uriList: dynamic ->
        uriList.forEach({ uri: dynamic ->
            js("ExternalStorage").tryTakeUriPermission(uri)
            js("undefined")
        })
        self.postTask({ cb: dynamic ->
            val results = uriList.map({ uri: dynamic ->
                api.Library.addLibrary(clString(uri))
            })
            val message = api.Library.summarizeAddResults(results)
            val done = {
                cb(true) {
                    js("Common").toast(message)
                    js("undefined")
                }
                js("undefined")
            }
            if (!clTruthy(api.Library.initLibrary(done))) done()
            js("undefined")
        })
        js("undefined")
    }
    js("ExternalStorage").showOpenActions(o)
}

private fun caLibraryCreateFile(self: dynamic, api: dynamic) {
    val o = clObject()
    o.mimeType = "application/json"
    o.hint = "新建拓展包.json"
    o.callback = { uri: dynamic ->
        js("ExternalStorage").tryTakeUriPermission(uri)
        self.postTask({ cb: dynamic ->
            try {
                val lib = clObject()
                lib.name = "新建拓展包"
                lib.author = "作者名"
                lib.description = clAdd("此处填写介绍，可留空，新建于", clNewDateLocaleString())
                lib.uuid = clRandomUuid()
                lib.version = clArray(0, 0, 1)
                lib.require = clEmptyArray()
                js("ExternalStorage").writeFileContent(
                    uri, clJsonStringify(lib, js("null"), "\t")
                )
                api.Library.enableLibrary(clString(uri))
                cb(true) {
                    js("Common").toast("拓展包已新建")
                    js("undefined")
                }
            } catch (e: dynamic) {
                js("Common").toast(clAdd("文件保存失败，无法新建\n", e))
                cb(false)
            }
            js("undefined")
        })
        js("undefined")
    }
    js("ExternalStorage").showSaveActions(o)
}

private fun caLibraryUpdateLibraries(api: dynamic, cb: dynamic, mode: dynamic) {
    js("Threads").run({
        try {
            val count = api.Library.updateLibraries(mode)
            if (clGt(count, 0)) {
                js("Common").toast(clAdd("检测到", clAdd(count, "个拓展包有更新")))
            } else {
                js("Common").toast("所有拓展包都是最新的")
            }
            cb(false)
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun caLibraryItemMenuImpl(self: dynamic, api: dynamic): dynamic {
    val removeItem = clObject()
    removeItem.text = "移除"
    removeItem.description = "将该拓展包从列表中移除"
    removeItem.hidden = { tag: dynamic -> clLooseEq(tag.data.mode, 0) }
    removeItem.onclick = { _v: dynamic, tag: dynamic ->
        self.postTask({ cb: dynamic ->
            api.Library.removeLibrary(tag.data.src)
            cb(true) {
                js("Common").toast("该拓展包已从列表中移除")
                js("undefined")
            }
            js("undefined")
        })
        js("undefined")
    }

    val infoItem = clObject()
    infoItem.text = "查看信息"
    infoItem.description = "查看该拓展包的相关信息"
    infoItem.onclick = { _v: dynamic, tag: dynamic ->
        caLibraryShowInfo(api, tag)
        js("undefined")
    }

    return clArray(removeItem, infoItem)
}

private fun caLibraryShowInfo(api: dynamic, tag: dynamic) {
    val uri = js("ExternalStorage").toUri(tag.data.src)
    val s = clEmptyArray()
    s.push(clAdd("名称 : ", tag.data.name))
    if (clTruthy(js("ExternalStorage").isFile(uri))) {
        s.push(clAdd("位置 : ", js("ExternalStorage").uriToReadablePath(uri)))
        s.push(clAdd("大小 : ", js("ExternalStorage").getLengthString(uri)))
        s.push(clAdd("时间 : ", js("ExternalStorage").getLastModifiedString(uri)))
    }
    if (clTruthy(tag.data.updateState)) {
        val state = tag.data.updateState
        val stateStr = if (clLooseEq(state, "checking")) {
            "正在检测"
        } else if (clLooseEq(state, "latest")) {
            "已是最新版"
        } else if (clLooseEq(state, "unavailable")) {
            "更新源不可用"
        } else if (clLooseEq(state, "ready")) {
            "已准备更新"
        } else if (clLooseEq(state, "waitForUser")) {
            "等待用户手动更新"
        } else if (clLooseEq(state, "error")) {
            "下载更新出错"
        } else if (clLooseEq(state, "finished")) {
            "已下载更新"
        } else {
            "未知"
        }
        s.push(clAdd("更新状态 : ", stateStr))
    }
    if (!clTruthy(tag.data.disabled) && !clTruthy(tag.data.hasError) && clTruthy(tag.data.stat)) {
        s.push("", clString(tag.data.stat))
    }
    js("Common").showTextDialog(s.join("\n"))
}

private fun caLibraryEnabledMenuImpl(self: dynamic, api: dynamic): dynamic {
    val itemMenu = self.itemMenu

    val updateItem = clObject()
    updateItem.text = "检测更新"
    updateItem.description = "如果可行，连接服务器检测是否有更新"
    updateItem.hidden = { tag: dynamic ->
        clTruthy(tag.data.installer) || clLooseEq(tag.data.mode, 0)
    }
    updateItem.onclick = { _v: dynamic, tag: dynamic ->
        self.postTask({ cb: dynamic ->
            caLibraryCheckOneUpdate(api, tag, cb)
            js("undefined")
        })
        js("undefined")
    }

    val editItem = clObject()
    editItem.text = "编辑"
    editItem.description = "用JSON编辑器编辑该拓展包"
    editItem.hidden = { tag: dynamic ->
        clLooseNe(api.settings.securityLevel, 0) || clLooseNe(tag.data.mode, 1)
    }
    editItem.onclick = { _v: dynamic, tag: dynamic ->
        caLibraryEdit(api, self, tag)
        js("undefined")
    }

    val exportItem = clObject()
    exportItem.text = "导出"
    exportItem.description = "将该拓展包保存到一个新文件里"
    exportItem.hidden = { tag: dynamic -> clTruthy(tag.data.installer) }
    exportItem.onclick = { _v: dynamic, tag: dynamic ->
        caLibraryExport(api, tag)
    }

    val shortcutItem = clObject()
    shortcutItem.text = "重新创建快捷方式"
    shortcutItem.description = "向桌面重新请求为安装器创建快捷方式"
    shortcutItem.hidden = { tag: dynamic -> caLibraryShortcutHidden(api, tag) }
    shortcutItem.onclick = { _v: dynamic, tag: dynamic ->
        self.postTask({ cb: dynamic ->
            js("Threads").run({
                caLibraryCreateShortcut(api, tag, cb)
                js("undefined")
            })
            js("undefined")
        })
        js("undefined")
    }

    val copyItem = clObject()
    copyItem.text = "创建副本"
    copyItem.description = "创建该拓展包的副本（副本不会被认为与原拓展包相同）"
    copyItem.hidden = { tag: dynamic ->
        clTruthy(tag.data.installer) || clLooseNe(api.settings.securityLevel, 0) ||
            clTruthy(tag.data.hasError) || clGe(tag.data.mode, 2)
    }
    copyItem.onclick = { _v: dynamic, tag: dynamic ->
        caLibraryCreateCopy(api, self, tag)
        js("undefined")
    }

    val lockItem = clObject()
    lockItem.text = "锁定"
    lockItem.description = "锁定拓展包，使其不能被编辑"
    lockItem.hidden = { tag: dynamic ->
        clTruthy(tag.data.installer) || clLooseNe(api.settings.securityLevel, 0) ||
            clTruthy(tag.data.hasError) || clLooseNe(tag.data.mode, 1)
    }
    lockItem.onclick = { _v: dynamic, tag: dynamic ->
        caLibraryLock(api, self, tag)
        js("undefined")
    }

    val sortItem = clObject()
    sortItem.text = "排序"
    sortItem.description = "调整拓展包加载的顺序"
    sortItem.onclick = { _v: dynamic, tag: dynamic ->
        caLibrarySort(api, self, tag)
        js("undefined")
    }

    val disableItem = clObject()
    disableItem.text = "停用"
    disableItem.description = "停用该拓展包"
    disableItem.onclick = { _v: dynamic, tag: dynamic ->
        self.postTask({ cb: dynamic ->
            api.Library.clearCache(tag.data.src)
            api.Library.disableLibrary(tag.data.src)
            cb(true) {
                js("Common").toast("拓展包已停用")
                js("undefined")
            }
            js("undefined")
        })
        js("undefined")
    }

    return clArray(
        updateItem, editItem, exportItem, shortcutItem, copyItem, lockItem, sortItem, disableItem
    ).concat(itemMenu)
}

private fun caLibraryDisabledMenuImpl(self: dynamic, api: dynamic): dynamic {
    val enableItem = clObject()
    enableItem.text = "启用"
    enableItem.description = "启用该拓展包"
    enableItem.onclick = { _v: dynamic, tag: dynamic ->
        self.postTask({ cb: dynamic ->
            api.Library.enableLibrary(tag.data.src)
            cb(true) {
                js("Common").toast("拓展包已启用")
                js("undefined")
            }
            js("undefined")
        })
        js("undefined")
    }
    return clArray(enableItem).concat(self.itemMenu)
}

private fun caLibraryErrMenuImpl(self: dynamic, api: dynamic): dynamic {
    val stackItem = clObject()
    stackItem.text = "查看堆栈"
    stackItem.onclick = { _v: dynamic, tag: dynamic ->
        if (clInstanceOf(tag.data.error, js("Object")) && clTruthy(tag.data.error.stack)) {
            js("Common").showTextDialog(clString(tag.data.error.stack))
            js("undefined")
        } else {
            js("Common").toast("错误堆栈不存在")
            true
        }
    }
    return clArray(stackItem).concat(self.enabledMenu)
}

private fun caLibraryCheckOneUpdate(api: dynamic, tag: dynamic, cb: dynamic) {
    js("Threads").run({
        try {
            api.Library.requestUpdateInfo(tag.data, { statusCode: dynamic, arg1: dynamic, arg2: dynamic ->
                if (clLooseEq(statusCode, 1)) {
                    js("Common").toast(
                        clAdd(
                            clAdd("检测到更新：\n", api.Library.versionToString(arg2.version)),
                            clAdd(" -> ", api.Library.versionToString(arg1.version))
                        )
                    )
                    api.Library.clearCache(tag.data.src)
                    api.Library.doUpdate(arg1, arg2, { statusMessage: dynamic, arg_1: dynamic ->
                        caLibraryDoUpdateCallback(api, tag, cb, statusMessage, arg_1)
                        js("undefined")
                    })
                } else {
                    if (clLooseEq(statusCode, -2)) {
                        js("Common").toast(clAdd("检测更新失败\n", arg1))
                    } else if (clLooseEq(statusCode, 0)) {
                        js("Common").toast(
                            clAdd(
                                clAdd(clAdd("拓展包“", tag.data.name), "”已是最新版本："),
                                api.Library.versionToString(arg1.version)
                            )
                        )
                    } else {
                        js("Common").toast(clAdd(clAdd("拓展包“", tag.data.name), "”没有更新数据"))
                    }
                    cb(false)
                }
                js("undefined")
            })
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun caLibraryDoUpdateCallback(
    api: dynamic, tag: dynamic, cb: dynamic, statusMessage: dynamic, arg1: dynamic
) {
    if (clLooseEq(statusMessage, "downloadFromUri")) {
        cb(true)
        val o = clObject()
        o.title = clAdd(clAdd("拓展包“", tag.data.name), "”请求访问下方的链接，确定访问？")
        o.description = arg1
        o.callback = { id: dynamic ->
            if (clLooseNe(id, 0)) {
                js("undefined")
            } else {
                try {
                    js("AndroidBridge").startActivity(clNewViewIntent(arg1))
                    js("undefined")
                } catch (e: dynamic) {
                    js("Log").e(e)
                    js("Common").toast("打开链接失败")
                    js("undefined")
                }
            }
        }
        js("Common").showConfirmDialog(o)
    } else if (clLooseEq(statusMessage, "downloadError")) {
        js("Common").toast(clAdd("更新失败\n", arg1))
        cb(false)
    } else if (clLooseEq(statusMessage, "completeDownload")) {
        cb(true) {
            js("Common").toast(
                clAdd(
                    clAdd(clAdd("更新完成：拓展包“", tag.data.name), "”已是最新版本："),
                    api.Library.versionToString(arg1.version)
                )
            )
            js("undefined")
        }
    }
}

private fun caLibraryEdit(api: dynamic, self: dynamic, tag: dynamic) {
    val uri = js("ExternalStorage").toUri(tag.data.src)
    var content: dynamic
    try {
        content = js("ExternalStorage").readFileContent(uri, "UTF-8")
    } catch (e: dynamic) {
        js("Common").toast(clAdd("此拓展包无法使用JSON编辑器进行编辑\n", e))
        return
    }
    var source: dynamic
    try {
        source = js("JSON").parse(content)
    } catch (e: dynamic) {
        js("Common").toast(clAdd("此拓展包无法使用JSON编辑器进行编辑\n", e))
        return
    }
    if (!clInstanceOf(source, js("Object"))) source = clObject()
    val o = clObject()
    o.source = source
    o.rootname = "拓展包"
    o.update = {
        self.postTask({ cb: dynamic ->
            try {
                js("ExternalStorage").writeFileContent(
                    uri, clJsonStringify(source, js("null"), js("null"))
                )
                api.Library.clearCache(tag.data.src)
                cb(true) {
                    js("Common").toast("加载成功！")
                    js("undefined")
                }
            } catch (e: dynamic) {
                js("Common").toast(clAdd("文件保存失败\n", e))
                cb(false)
            }
            js("undefined")
        })
        js("undefined")
    }
    js("JSONEdit").show(o)
}

private fun caLibraryExport(api: dynamic, tag: dynamic): dynamic {
    if (clTruthy(tag.data.hasError)) {
        js("Common").toast(
            clAdd(clAdd("拓展包“", tag.data.name), "”有错误，请先解决错误再导出")
        )
        return true
    }
    val o = clObject()
    o.mimeType = "application/json"
    o.hint = clAdd(tag.data.name, ".json")
    if (clLooseEq(tag.data.mode, 0)) {
        o.export = { uri: dynamic ->
            js("ExternalStorage").writeFileContent(
                uri,
                clJsonStringify(api.Library.inner[tag.data.src], js("null"), js("null"))
            )
            js("undefined")
        }
    } else {
        o.export = tag.data.src
    }
    js("ExternalStorage").showExportActions(o)
    return js("undefined")
}

private fun caLibraryShortcutHidden(api: dynamic, tag: dynamic): Boolean {
    if (!clTruthy(tag.data.installer)) return true
    val rec = api.Library.getInstallerRecord(tag.data.src)
    return !(clTruthy(rec) && clTruthy(rec.shortcutName))
}

private fun caLibraryCreateShortcut(api: dynamic, tag: dynamic, cb: dynamic) {
    try {
        val rec = clOr(api.Library.getInstallerRecord(tag.data.src), clObject())
        val name = clOr(rec.shortcutName, clOr(tag.data.name, "命令助手"))
        val intent = clNewShortcutIntent()
        try {
            js("AndroidBridge").createShortcut(intent, name, js("com.xero.ca.R.mipmap.icon_small"))
        } catch (e: dynamic) {
            // 旧壳子或部分启动器上 createShortcut 会失败，退回系统快捷方式接口
            clCreatePinnedShortcut(name, intent)
        }
        cb(true) {
            js("Common").toast("已向桌面请求创建快捷方式\n如果没反应，可在桌面长按空白处手动添加")
            js("undefined")
        }
    } catch (e: dynamic) {
        js("erp")(e)
        cb(false)
    }
}

private fun caLibraryCreateCopy(api: dynamic, self: dynamic, tag: dynamic) {
    val o = clObject()
    o.mimeType = "application/json"
    o.hint = clAdd(tag.data.name, ".json")
    o.callback = { uri: dynamic ->
        self.postTask({ cb: dynamic ->
            caLibraryCreateCopyTask(api, tag, cb, uri)
            js("undefined")
        })
        js("undefined")
    }
    js("ExternalStorage").showSaveActions(o)
}

private fun caLibraryCreateCopyTask(api: dynamic, tag: dynamic, cb: dynamic, uri: dynamic) {
    val uriStr = clString(uri)
    var lib: dynamic
    if (clLooseEq(tag.data.mode, 0)) {
        lib = js("Object").copy(api.Library.inner[tag.data.src])
    } else {
        try {
            val origUri = js("ExternalStorage").toUri(tag.data.src)
            val content = js("ExternalStorage").readFileContent(origUri, "UTF-8")
            lib = js("JSON").parse(content)
            if (!clInstanceOf(lib, js("Object"))) clThrow("格式错误")
        } catch (e: dynamic) {
            js("Common").toast(clAdd("此拓展包无法创建副本\n", e))
            cb(false)
            return
        }
    }
    lib.name = clAdd(clString(lib.name), " 的副本")
    lib.uuid = clRandomUuid()
    try {
        js("ExternalStorage").writeFileContent(
            uri, clJsonStringify(lib, js("null"), js("null"))
        )
        api.Library.clearCache(uriStr)
        api.Library.enableLibrary(uriStr)
        cb(true) {
            js("Common").toast(clAdd(clAdd("拓展包“", tag.data.name), "”的副本已创建"))
            js("undefined")
        }
    } catch (e: dynamic) {
        js("Common").toast(clAdd("文件保存失败，无法创建副本\n", e))
        cb(false)
    }
}

private fun caLibraryLock(api: dynamic, self: dynamic, tag: dynamic) {
    val confirm = clObject()
    confirm.title = clAdd(clAdd("确定锁定拓展包“", tag.data.name), "”？")
    confirm.description = "*此操作无法撤销"
    confirm.callback = { id: dynamic ->
        if (clLooseEq(id, 0)) {
            self.postTask({ cb: dynamic ->
                try {
                    val uri = js("ExternalStorage").toUri(tag.data.src)
                    val content = js("ExternalStorage").readFileContent(uri, "UTF-8")
                    val obj = js("JSON").parse(content)
                    api.Library.savePrefixed(uri, obj)
                    api.Library.clearCache(tag.data.src)
                    cb(true) {
                        js("Common").toast(clAdd(clAdd("拓展包“", tag.data.name), "”已被锁定"))
                        js("undefined")
                    }
                } catch (e: dynamic) {
                    js("Common").toast(clAdd("文件保存失败\n", e))
                    cb(false)
                }
                js("undefined")
            })
        }
        js("undefined")
    }
    js("Common").showConfirmDialog(confirm)
}

private fun caLibrarySort(api: dynamic, self: dynamic, tag: dynamic) {
    val o = clObject()
    o.array = api.IntelliSense.library.info.slice()
    o.selectIndex = tag.pos
    o.getTitle = { e: dynamic -> e.name }
    o.getDescription = { e: dynamic -> e.description }
    o.canExchange = { array: dynamic, fromIndex: dynamic, toIndex: dynamic ->
        if (clLooseEq(array[fromIndex].core, array[toIndex].core)) {
            true
        } else {
            js("Common").toast("您不能交换优先加载拓展包和普通拓展包的顺序")
            false
        }
    }
    o.callback = { a: dynamic ->
        self.postTask({ cb: dynamic ->
            api.settings.coreLibrarys.length = 0
            api.settings.enabledLibrarys.length = 0
            var i = 0
            while (i < clLength(a)) {
                if (clTruthy(a[i].core)) {
                    api.settings.coreLibrarys.push(a[i].src)
                } else {
                    api.settings.enabledLibrarys.push(a[i].src)
                }
                i++
            }
            cb(true) { js("undefined") }
            js("undefined")
        })
        js("undefined")
    }
    js("Common").showSortDialog(o)
}

// ---------------- 安装（menus 块） ----------------

fun installCaLibraryMenus(api: dynamic) {
    val lib = api.Library
    if (!clTruthy(lib)) return
    var lazy = lib.__lazy
    if (!clTruthy(lazy)) {
        lazy = clObject()
        lib.__lazy = lazy
    }
    val menus = clObject()
    menus.contextMenu = { self: dynamic, a: dynamic -> caLibraryContextMenuImpl(self, a) }
    menus.itemMenu = { self: dynamic, a: dynamic -> caLibraryItemMenuImpl(self, a) }
    menus.enabledMenu = { self: dynamic, a: dynamic -> caLibraryEnabledMenuImpl(self, a) }
    menus.disabledMenu = { self: dynamic, a: dynamic -> caLibraryDisabledMenuImpl(self, a) }
    menus.errMenu = { self: dynamic, a: dynamic -> caLibraryErrMenuImpl(self, a) }
    lazy.menus = menus
}
