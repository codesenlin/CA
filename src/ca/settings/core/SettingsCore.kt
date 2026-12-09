@file:Suppress("LocalVariableName")

package ca.kotlin.ca.settings

/**
 * settings-core：门面块，必须最先加载。
 *
 * 内容：showSettings 入口、语言项、设置根页、resetGUI，以及 installCaSettingsCore
 * ——一次性挂满 15 个 API 成员：showSettings / resetGUI 是真实实现，其余 13 个先挂占位，
 * 由 userdata-io / fcs-custom / paste 三块加载后覆盖（方案 §4.1）。
 */

// ---------------- showSettings ----------------

private fun casShowSettings(api: dynamic, self: dynamic) {
    js("G").ui({
        try {
            if (!casTruthy(self.root)) casBuildSettingsRoot(api, self)
            js("Common").settingsRoot = self.root
            self.refreshed = false
            js("Common").showSettings("设置", self.root, {
                api.trySave()
                js("undefined")
            })
        } catch (e: dynamic) {
            js("erp")(e)
        }
        js("undefined")
    })
}

// ---------------- 语言项 ----------------

private fun casLanguageLabel(tag: dynamic): dynamic = when {
    casStartsWith(tag, "zh") -> js("Intl").get("common.language.zh")
    casStartsWith(tag, "en") -> js("Intl").get("common.language.en")
    else -> js("Intl").get("common.language.system")
}

// ---------------- 设置根页 ----------------

private fun casBuildSettingsRoot(api: dynamic, self: dynamic) {
    self.getsettingbool = casThis0Js { item: dynamic ->
        casBool(api.settings[item.id])
    }
    self.setsettingbool = casThis1Js { item: dynamic, v: dynamic ->
        api.settings[item.id] = casBool(v)
        js("undefined")
    }
    self.refresh = { f: dynamic ->
        js("Common").loadTheme(js("Common").theme.id)
        if (casTruthy(self.refreshed)) {
            js("undefined")
        } else {
            self.refreshed = true
            api.resetGUI()
            api.showMain(true)
            if (casTruthy(f)) api.showSettings()
            api.showIcon()
            js("undefined")
        }
    }

    val root = casArray()
    root.push(js("UserManager").getSettingItem())
    root.push(casSpaceItem(12))
    if (casTruthy(js("ScriptInterface").isPerAppLanguageSupported())) {
        val language = casObj()
        language.name = js("Intl").get("common.language.title")
        language.type = "custom"
        language.get = {
            casLanguageLabel(js("ScriptInterface").getApplicationLocales())
        }
        language.onclick = {
            val title = js("Intl").get("common.language.title")

            fun buildPage(forceTag: dynamic, hasForce: Boolean, restartPending: Boolean): dynamic {
                val page = casArray()
                val displayTag = if (hasForce) forceTag
                    else js("ScriptInterface").getApplicationLocales()

                val currentItem = casObj()
                currentItem.name = js("Intl").get("common.language.current")
                currentItem.type = "custom"
                currentItem.get = { casLanguageLabel(displayTag) }
                if (restartPending) {
                    currentItem.description = js("Intl").get("common.language.restart")
                }
                page.push(currentItem)
                page.push(casTagItem(js("Intl").get("common.language.choose")))

                fun addLanguage(name: String, description: dynamic, tag: String) {
                    val item = casObj()
                    item.name = name
                    item.description = description
                    item.type = "custom"
                    item.get = { if (casLooseEq(displayTag, tag)) "✓" else "" }
                    item.onclick = {
                        val selected = casLooseEq(displayTag, tag)
                        val target = if (selected) "" else tag
                        if (!casTruthy(js("ScriptInterface").setApplicationLocales(target))) {
                            js("Common").toast(js("Intl").get("common.language.failed"))
                        } else {
                            js("Common").toast(js("Intl").get("common.language.restart"))
                            self.languageRestartPending = true
                            // 直接重建并替换当前语言页，避免 reloadSettings 不刷新。
                            js("Common").showSettings(title, buildPage(target, true, true), js("undefined"), true)
                        }
                        js("undefined")
                    }
                    page.push(item)
                }

                addLanguage("简体中文", js("Intl").get("common.language.zhDesc"), "zh-CN")
                addLanguage("English", js("Intl").get("common.language.enDesc"), "en")
                return page
            }

            js("Common").showSettings(title, buildPage(js("null"), false, casTruthy(self.languageRestartPending)))
            js("undefined")
        }
        root.push(language)
    }
    root.push(casNavItem("外观", "主题、悬浮窗、背景图片", { _fset: dynamic ->
        js("Common").showSettings("外观", self.appearance)
        js("undefined")
    }))
    root.push(casNavItem("智能补全", "智能模式、拓展包管理、粘贴模式", { _fset: dynamic ->
        js("Common").showSettings("智能补全", self.intellisense)
        js("undefined")
    }))
    root.push(casNavItem("用户数据", "历史、收藏、自定义短语", { _fset: dynamic ->
        js("Common").showSettings("用户数据", self.userdata)
        js("undefined")
    }))
    val push = casNavItem("推送信息", "推送信息管理与历史信息查看", { _fset: dynamic ->
        js("PushService").showSettings("推送设置")
        js("undefined")
    })
    push.hidden = { !casLooseEq(js("MapScript").host, "Android") }
    root.push(push)
    val access = casNavItem("辅助功能", "无障碍服务、WebSocket服务器", { _fset: dynamic ->
        js("AndroidBridge").showSettings("辅助功能设置")
        js("undefined")
    })
    access.hidden = { !casLooseEq(js("MapScript").host, "Android") }
    root.push(access)
      val performance = casNavItem("性能与兼容性", "加速、缓存、侧载、扩展、广告与统计", { _fset: dynamic ->
        js("Common").showSettings("性能与兼容性", self.performance)
        js("undefined")
      })
      performance.hidden = { !casLooseEq(js("MapScript").host, "Android") }
      root.push(performance)
    root.push(casNavItem("关于命令助手", null, { _fset: dynamic ->
        js("Common").showSettings("关于", self.about)
        js("undefined")
    }))
    self.root = root

    // 页面 builder 由各自 chunk 注册到 CaSettings.pages；缺块时降级成空页（方案 §4.3）。
    self.performance = casSettingsPage("performance", api, self)
    self.about = casSettingsPage("about", api, self)
    self.appearance = casSettingsPage("appearance", api, self)
    self.intellisense = casSettingsPage("intellisense", api, self)
      self.intellisenseParser = casArray()
      val fullIntelli = self.intellisense
      val fullCount = fullIntelli.length as Int
      var beforeInput = true
      var ii = 0
      while (ii < fullCount) {
          val item = fullIntelli[ii]
          if (beforeInput && casLooseEq(item.type, "tag") && casLooseEq(item.name, "输入框")) {
              beforeInput = false
          }
          if (beforeInput) {
              self.intellisenseParser.push(item)
          }
          ii++
      }
      val parserDynamic = casObj()
      parserDynamic.type = "dynamic"
      parserDynamic.provider = { self.intellisenseParser }
      self.intellisense = casArray()
      self.intellisense.push(parserDynamic)
      var si = 0
      while (si < fullCount) {
          val item = fullIntelli[si]
          if (casLooseEq(item.type, "tag") && casLooseEq(item.name, "输入框")) {
              self.intellisense.push(item)
              si++
              while (si < fullCount) {
                  self.intellisense.push(fullIntelli[si])
                  si++
              }
              break
          }
          si++
      }
      self.userdata = casSettingsPage("userdata", api, self)
}

// ---------------- resetGUI ----------------

private fun casResetGUI() {
    try {
        js("PWM").dismissFloat()
        js("PWM").dismissPopup()
        js("PWM").reset()
        js("PWM").resetUICache()
    } catch (e: dynamic) {
        js("erp")(e)
    }
}

// ---------------- 安装（core facade） ----------------

/**
 * 安装 settings 的 15 个 API 成员。前两个是真实实现；后 13 个是占位，等对应块加载后覆盖。
 * 覆盖是幂等的：重复执行只是把同一个属性重新指向新 wrapper。
 */
fun installCaSettingsCore(api: dynamic) {
    api.showSettings = casSelf0Js { self: dynamic ->
        casShowSettings(api, self)
    }
    api.resetGUI = casVoid0Js {
        casResetGUI()
    }

    // ---- settings-userdata-io 覆盖 ----
    api.importSettings = casVoid1Js { _f: dynamic ->
        casSettingsMissing("importSettings")
    }
    api.exportSettings = casVoid0Js {
        casSettingsMissing("exportSettings")
    }
    api.manageErrors = casVoid0Js {
        casSettingsMissing("manageErrors")
    }
    api.listErrors = casVoid0Js {
        casSettingsMissing("listErrors")
    }

    // ---- settings-fcs-custom 覆盖 ----
    api.showFCS = casSelf1Js { _self: dynamic, _v: dynamic ->
        casSettingsMissing("showFCS")
    }
    api.hideFCS = casVoid0Js {
        casSettingsMissing("hideFCS")
    }
    api.showCustomExpression = casVoid0Js {
        casSettingsMissing("showCustomExpression")
    }
    api.showCustomExpEdit = casSelf1Js { _self: dynamic, _callback: dynamic ->
        casSettingsMissing("showCustomExpEdit")
    }

    // ---- settings-paste 覆盖 ----
    api.isMinecraftTextbox = { _packageName: dynamic -> false }
    api.performPaste = { _cmd: dynamic, _warnSvcNotRun: dynamic ->
        casSettingsMissing("performPaste")
        js("undefined")
    }
    api.showPaste = casSelf0Js { _self: dynamic ->
        casSettingsMissing("showPaste")
    }
    api.hidePaste = casVoid0Js {
        casSettingsMissing("hidePaste")
    }
    api.showPasteDelaySet = casVoid1Js { _callback: dynamic ->
        casSettingsMissing("showPasteDelaySet")
    }
}
