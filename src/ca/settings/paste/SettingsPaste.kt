@file:Suppress("LocalVariableName")

package ca.kotlin.ca.settings

/**
 * settings-paste：粘贴栏 + 粘贴实现（方案 G 块，原 L2482–2862）。
 * 该块覆盖 isMinecraftTextbox / performPaste / showPaste / hidePaste / showPasteDelaySet。
 */

// ---------------- 粘贴 ----------------

private fun casIsMinecraftTextbox(packageName: dynamic): Boolean {
    return casLooseEq(packageName, "net.zhuoweizhang.mcpelauncher.pro") ||
        casLooseEq(packageName, "net.zhuoweizhang.mcpelauncher") ||
        casGe(js("NeteaseAdapter").packNames.indexOf(packageName), 0)
}

private fun casPerformPaste(api: dynamic, cmd: dynamic, warnSvcNotRun: dynamic) {
    js("Common").setClipboardText(cmd)
    if (casLooseEq(js("MapScript").host, "AutoJs") || casLooseEq(js("MapScript").host, "Android")) {
        try {
            if (casLooseEq(js("MapScript").host, "AutoJs")) {
                val widgets = js("editable")().find()
                var success = false
                if (casTruthy(widgets.empty())) casThrow("找不到文本框")
                widgets.each({ e: dynamic ->
                    if (casTruthy(api.settings.overwriteMCTextbox) &&
                        casIsMinecraftTextbox(casString(e.packageName()))
                    ) {
                        if (casTruthy(e.setText(cmd)) || success) success = true
                    } else {
                        if (casTruthy(e.paste()) || success) success = true
                    }
                    js("undefined")
                })
                if (!success) casThrow("粘贴失败")
            } else if (casLooseEq(js("MapScript").host, "Android")) {
                val svc = js("ScriptInterface").getAccessibilitySvc()
                if (!casTruthy(svc)) {
                    if (casTruthy(warnSvcNotRun)) {
                        casThrow("请打开无障碍服务")
                    } else {
                        return
                    }
                }
                var node = svc.getRootInActiveWindow()
                if (!casTruthy(node)) casThrow("无法获取窗口内容")
                node = node.findFocus(js("android.view.accessibility.AccessibilityNodeInfo").FOCUS_INPUT)
                if (!casTruthy(node)) casThrow("找不到焦点输入控件")
                if (!casTruthy(node.isEditable())) casThrow("当前焦点输入控件不可编辑")
                if (casTruthy(api.settings.overwriteMCTextbox) &&
                    casIsMinecraftTextbox(casString(node.getPackageName()))
                ) {
                    val bundle = casNewBundle()
                    bundle.putCharSequence(
                        js("android.view.accessibility.AccessibilityNodeInfo").ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                        cmd
                    )
                    if (!casTruthy(node.performAction(
                            js("android.view.accessibility.AccessibilityNodeInfo").ACTION_SET_TEXT,
                            bundle
                        ))
                    ) {
                        casThrow("设置文本失败")
                    }
                } else {
                    if (!casTruthy(node.performAction(
                            js("android.view.accessibility.AccessibilityNodeInfo").ACTION_PASTE
                        ))
                    ) {
                        casThrow("粘贴失败")
                    }
                }
            }
        } catch (e: dynamic) {
            js("Common").toast(e)
        }
    } else {
        try {
            if (casGt(api.settings.pasteDelay, 0)) {
                js("Common").toast(
                    casAdd(casAdd("请在", casDiv(api.settings.pasteDelay, 20)), "秒内点击需要粘贴的文本框")
                )
                js("gHandler").postDelayed({
                    try {
                        js("ctx").updateTextboxText(cmd)
                    } catch (e: dynamic) {
                        js("Common").toast(casAdd("当前版本暂不支持粘贴命令\n", e))
                    }
                    js("undefined")
                }, casMul(api.settings.pasteDelay, 50))
            } else if (casLooseEq(api.settings.pasteDelay, 0)) {
                js("ctx").updateTextboxText(cmd)
            } else {
                api.showPasteDelaySet({
                    api.performPaste(cmd, warnSvcNotRun)
                    js("undefined")
                })
            }
        } catch (e: dynamic) {
            js("Common").toast(casAdd("当前版本暂不支持粘贴命令\n", e))
        }
    }
}

private fun casPasteUpdateWidth(self: dynamic, widthArg: dynamic) {
    var width = widthArg
    if (casGt(width, self.widthMax)) width = self.widthMax
    if (casLt(width, self.widthMin)) {
        self.inDrawer = true
        width = js("G").dp
    } else {
        self.inDrawer = false
    }
    self.lparam.width = width
    self.linear.setLayoutParams(self.lparam)
}

private fun casPasteAnimateShow(self: dynamic) {
    val t = casNewTranslate4(casNeg(casMul(self.dir, self.lparam.width)), 0, 0, 0)
    t.setInterpolator(casNewDecelerate(2.0))
    t.setDuration(100)
    self.linear.startAnimation(t)
}

private fun casPasteAnimateHide(api: dynamic, self: dynamic) {
    val t = casNewTranslate4(0, casNeg(casMul(self.dir, self.lparam.width)), 0, 0)
    t.setInterpolator(casNewAccelerate(2.0))
    t.setDuration(100)
    t.setAnimationListener(casNewAnimationListener({ _a: dynamic ->
        api.hidePaste()
        js("undefined")
    }))
    self.linear.startAnimation(t)
}

private fun casPasteCancelTail(api: dynamic, self: dynamic) {
    if (!casTruthy(self.inDrawer)) self.list.setVisibility(js("G.View").VISIBLE)
    api.paste.attributes.width = casAdd(self.lparam.width, casDp(16))
    api.paste.update()
}

private fun casPasteTouch(api: dynamic, self: dynamic, touch: dynamic, v: dynamic, e: dynamic): dynamic {
    try {
        val action = e.getAction()
        if (casLooseEq(action, e.ACTION_MOVE)) {
            if (!casTruthy(touch.verticalScroll)) {
                if (casTruthy(touch.stead)) {
                    val dx = casAbs(casSub(touch.lx, e.getRawX()))
                    if (casLt(dx, casDp(16))) {
                        // 原实现：水平位移不足 16dp 时什么都不做。
                    } else if (casLt(dx, casMul(casAbs(casSub(touch.ly, e.getRawY())), 2))) {
                        touch.verticalScroll = true
                    } else {
                        touch.stead = false
                        if (!casTruthy(self.inDrawer)) self.list.setVisibility(js("G.View").GONE)
                        api.paste.attributes.width = js("Common").getScreenWidth()
                        api.paste.update()
                    }
                } else {
                    self.updateWidth(casAdd(touch.slw, casMul(casSub(e.getRawX(), touch.lx), self.dir)))
                }
            }
        } else if (casLooseEq(action, e.ACTION_DOWN)) {
            touch.lx = e.getRawX()
            touch.ly = e.getRawY()
            touch.slw = self.lparam.width
            self.widthMin = casMul(0.1, js("Common").getScreenWidth())
            self.widthMax = casMul(9, self.widthMin)
            touch.stead = true
            touch.verticalScroll = false
        } else if (casLooseEq(action, e.ACTION_UP)) {
            if (!casTruthy(touch.verticalScroll) && !casTruthy(touch.stead)) {
                self.updateWidth(casAdd(touch.slw, casMul(casSub(e.getRawX(), touch.lx), self.dir)))
                // ACTION_UP 未 break，会继续执行 ACTION_CANCEL 的收尾逻辑。
                casPasteCancelTail(api, self)
            }
        } else if (casLooseEq(action, e.ACTION_CANCEL)) {
            casPasteCancelTail(api, self)
        }
        return casLooseEq(v, self.bar)
    } catch (err: dynamic) {
        js("erp")(err)
        return true
    }
}

private fun casShowPaste(api: dynamic, self: dynamic) {
    js("G").ui({
        try {
            if (!casTruthy(self.bar)) {
                self.vmaker = { _holder: dynamic ->
                    val view = casNewTextView()
                    view.setLayoutParams(casNewAbsParams(-1, -2))
                    view.setPadding(casDp(5), casDp(5), casDp(5), casDp(5))
                    js("Common").applyStyle(view, "textview_default", 2)
                    view
                }
                self.vbinder = { holder: dynamic, s: dynamic, _i: dynamic, _a: dynamic ->
                    holder.self.setText(s)
                    js("undefined")
                }
                self.adapter = casSimpleGetController(
                    casNewSimpleListAdapter(api.his, self.vmaker, self.vbinder)
                )
                self.refresh = {
                    self.adapter.notifyChange()
                    js("undefined")
                }
                self.updateWidth = { width: dynamic -> casPasteUpdateWidth(self, width) }
                self.animateShow = { casPasteAnimateShow(self); js("undefined") }
                self.animateHide = { casPasteAnimateHide(api, self); js("undefined") }
                self.touchListener = casNewTouchListener(
                    casTouchFactoryJs { touch: dynamic, v: dynamic, e: dynamic ->
                        casPasteTouch(api, self, touch, v, e)
                    }
                )

                self.inDrawer = false
                self.bar = casNewFrameLayout()
                self.bar.setOnTouchListener(self.touchListener)
                self.linear = casNewLinearLayout()
                self.linear.setOrientation(js("G.LinearLayout").VERTICAL)
                val lparam = casNewFrameParams3(
                    casMul(0.4, js("Common").getScreenWidth()),
                    -1,
                    js("G.Gravity").LEFT
                )
                self.lparam = lparam
                self.linear.setLayoutParams(lparam)
                js("Common").applyStyle(self.linear, "bar_float")
                self.header = casNewLinearLayout()
                self.header.setOrientation(js("G.LinearLayout").HORIZONTAL)
                self.header.setLayoutParams(casNewLinearParams2(-1, -2))
                self.title = casNewTextView()
                self.title.setLayoutParams(casNewLinearParams3(0, -2, 1))
                self.title.setPadding(casDp(5), casDp(5), casDp(5), casDp(5))
                self.title.setText("粘贴栏")
                self.title.setSingleLine(true)
                js("Common").applyStyle(self.title, "textview_prompt", 1)
                self.header.addView(self.title)
                self.exit = casNewTextView()
                self.exit.setLayoutParams(casNewLinearParams2(-2, -2))
                self.exit.setPadding(casDp(5), casDp(5), casDp(5), casDp(5))
                self.exit.setText("x")
                self.exit.setOnClickListener(casNewClickListener({ _view: dynamic ->
                    try {
                        if (casTruthy(api.settings.noAnimation)) {
                            api.hidePaste()
                        } else {
                            self.animateHide()
                        }
                    } catch (e: dynamic) {
                        js("erp")(e)
                    }
                    js("undefined")
                }))
                js("Common").applyStyle(self.exit, "button_critical", 1)
                self.header.addView(self.exit)
                self.linear.addView(self.header)
                self.list = casNewListView()
                self.list.setLayoutParams(casNewLinearParams2(-1, -1))
                self.list.setAdapter(self.adapter.self)
                self.list.setOnTouchListener(self.touchListener)
                self.list.setOnItemClickListener(casNewItemClickListener({ _parent: dynamic, _view: dynamic, pos: dynamic, _id: dynamic ->
                    try {
                        api.performPaste(self.adapter.array[pos], false)
                    } catch (e: dynamic) {
                        js("erp")(e)
                    }
                    js("undefined")
                }))
                if (casLooseEq(js("MapScript").host, "Android")) {
                    self.list.setOnItemLongClickListener(casNewItemLongClickListener({ _parent: dynamic, _view: dynamic, pos: dynamic, _id: dynamic ->
                        try {
                            if (casTruthy(js("WSServer").isConnected())) {
                                js("WSServer").sendCommand(self.adapter.array[pos], { json: dynamic ->
                                    js("Common").toast(
                                        casAdd(
                                            casAdd("已执行！状态代码：", json.statusCode),
                                            casAdd("\n", json.statusMessage)
                                        )
                                    )
                                    js("undefined")
                                })
                            } else {
                                if (!casTruthy(js("WSServer").isAvailable())) {
                                    js("Common").toast("请先在设置中打开WebSocket服务器")
                                } else {
                                    js("Common").toast(
                                        casAdd(
                                            "请在客户端输入以下指令之一来连接到服务器。\n",
                                            js("WSServer").getConnectCommands().join("\n")
                                        )
                                    )
                                }
                            }
                            true
                        } catch (e: dynamic) {
                            js("erp")(e)
                            true
                        }
                    }))
                }
                self.linear.addView(self.list)
                self.bar.addView(self.linear)
                js("PWM").registerResetFlag(self, "bar")
                js("PWM").registerResetFlag(api, "paste")
            }
            self.widthMin = casMul(0.1, js("Common").getScreenWidth())
            self.widthMax = casMul(9, self.widthMin)
            if (casTruthy(self.inDrawer)) {
                self.updateWidth(casMul(4, self.widthMin))
                self.list.setVisibility(js("G.View").VISIBLE)
                if (casTruthy(api.paste)) {
                    val updateOpts = casObj()
                    updateOpts.width = casAdd(self.lparam.width, casDp(16))
                    api.paste.update(updateOpts)
                    if (!casTruthy(api.settings.noAnimation)) self.animateShow()
                }
            }
            self.refresh()
            // 原实现 if (CA.paste) return; 返回的是 G.ui 回调，这里用 else 分支保持语义。
            if (!casTruthy(api.paste)) {
                if (casLooseEq(api.settings.pasteBarGravity, 1)) {
                    self.lparam.gravity = js("G.Gravity").RIGHT
                    self.gravity = js("G.Gravity").RIGHT
                    self.lparam.setMargins(casDp(16), 0, 0, 0)
                    self.dir = -1
                } else {
                    self.lparam.gravity = js("G.Gravity").LEFT
                    self.gravity = js("G.Gravity").LEFT
                    self.lparam.setMargins(0, 0, casDp(16), 0)
                    self.dir = 1
                }
                val popup = casNewPopupWindow(self.bar, "CA.PasteBar")
                api.paste = popup
                val showOpts = casObj()
                showOpts.width = casAdd(self.lparam.width, casDp(16))
                showOpts.height = -1
                showOpts.gravity = self.gravity
                showOpts.x = 0
                showOpts.y = 0
                showOpts.focusable = false
                showOpts.touchable = true
                popup.show(showOpts)
                if (!casTruthy(api.settings.noAnimation)) self.animateShow()
                js("PWM").addPopup(api.paste)
            }
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun casHidePaste(api: dynamic) {
    js("G").ui({
        try {
            if (casTruthy(api.paste)) api.paste.hide()
            api.paste = js("null")
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

private fun casShowPasteDelaySet(api: dynamic, callback: dynamic) {
    val o = casObj()
    o.max = 100
    o.progress = if (casIsNaN(api.settings.pasteDelay)) 40 else api.settings.pasteDelay
    o.prompt = { progress: dynamic ->
        if (casGt(progress, 0)) {
            casAdd(
                casAdd("延迟", casDiv(progress, 20).toFixed(2)),
                "秒后粘贴（仅适用于启动器）\n\n点击“粘贴”时将不会立即粘贴，你需要在这段延迟时间中点击需要粘贴的文本框。\n您可以在设置中修改该设置。"
            )
        } else {
            "立即粘贴\n\n点击“粘贴”时将会立即粘贴，但你只能粘贴到聊天框中。\n您可以在设置中修改该设置。"
        }
    }
    o.callback = { progress: dynamic ->
        api.settings.pasteDelay = casParseInt(progress)
        js("undefined")
    }
    o.onDismiss = callback
    js("Common").showSlider(o)
}

// ---------------- 安装（API 覆盖） ----------------

fun installCaSettingsPaste(api: dynamic) {
    api.isMinecraftTextbox = { packageName: dynamic ->
        casIsMinecraftTextbox(packageName)
    }
    api.performPaste = { cmd: dynamic, warnSvcNotRun: dynamic ->
        casPerformPaste(api, cmd, warnSvcNotRun)
        js("undefined")
    }
    api.showPaste = casSelf0Js { self: dynamic ->
        casShowPaste(api, self)
    }
    api.hidePaste = casVoid0Js {
        casHidePaste(api)
    }
    api.showPasteDelaySet = casVoid1Js { callback: dynamic ->
        casShowPasteDelaySet(api, callback)
    }
}
