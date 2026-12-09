@file:Suppress("LocalVariableName")

package ca.kotlin.ca.settings

/**
 * settings-about：「关于命令助手」页（方案 B 块，原 L817–1200）。
 */

private fun casBuildSettingsAbout(api: dynamic): dynamic {
    val flavorData = casOr(js("BuildConfig").flavorData, casObj())
    val aboutTitle = casOr(flavorData.aboutTitle, "命令助手")
    val aboutText = casOr(flavorData.aboutText, "Developed by ProjectXero")
    val communityVersion = casOr(flavorData.communityVersion, "")
    val communityMaintainer = casOr(flavorData.communityMaintainer, "")
    val communityInfo = if (casIsArray(flavorData.communityInfo)) {
        flavorData.communityInfo
    } else {
        casArray()
    }
    val officialProjectUrl = "https://ca.projectxero.top/"
    val officialAboutUrl = "https://ca.projectxero.top/blog/about/"
    val officialLicenseUrl = "https://ca.projectxero.top/blog/about/license/"
    val officialPrivacyUrl = "https://ca.projectxero.top/blog/about/privacy/"

    val about = casArray()
    if (casLooseEq(js("MapScript").host, "Android")) {
        val item = casObj()
        item.type = "layout"
        item.maker = { _holder: dynamic ->
            casAboutPlatformMaker(aboutTitle, aboutText, api)
        }
        item.onclick = {
            js("Updater").showCurrentVersionInfo()
            js("undefined")
        }
        item.onExit = casThis0Js { it: dynamic ->
            it.view = js("null")
            js("undefined")
        }
        about.push(item)
    } else {
        val item = casObj()
        item.name = "版本信息"
        item.type = "custom"
        item.get = { api.versionName }
        item.onclick = {
            js("Updater").showCurrentVersionInfo()
            js("undefined")
        }
        about.push(item)
    }

    val check = casObj()
    check.name = "检查更新"
    check.type = "custom"
    check.get = { js("Updater").getVersionInfo() }
    check.onclick = { fset: dynamic ->
        if (casLooseEq(js("BuildConfig").variants, "release")) {
            if (casLe(js("Updater").updateFlag, 0)) {
                js("Common").toast("目前没有已公开的更新版本哦\n点击下面的“加入交流群”，加入官方交流群然后@作者催更吧")
            } else {
                js("Updater").checkUpdate({ _statusMsg: dynamic ->
                    fset()
                    js("undefined")
                })
            }
        } else {
            if (casLe(js("Updater").updateFlagBeta, 0)) {
                js("Common").toast("目前没有已公开的更新Beta版本哦\n点击下面的“加入交流群”，加入官方交流群然后@作者催更吧")
            } else {
                js("Updater").checkUpdateBeta({ _statusMsg: dynamic ->
                    fset()
                    js("undefined")
                })
            }
        }
        js("undefined")
    }
    about.push(check)

    val share = casObj()
    share.name = "分享软件"
    share.type = "custom"
    share.onclick = {
        try {
            js("AndroidBridge").shareText("Hi，我发现一款很棒的Minecraft辅助软件，命令助手。下载链接：$officialProjectUrl")
        } catch (e: dynamic) {
            js("Common").setClipboardText(officialProjectUrl)
            js("Common").toast("下载链接已复制到剪贴板")
        }
        js("undefined")
    }
    about.push(share)

    val feedback = casObj()
    feedback.name = "意见与反馈"
    feedback.type = "custom"
    feedback.onclick = {
        js("IssueService").showIssuesWithAgreement()
        js("undefined")
    }
    about.push(feedback)

    val site = casObj()
    site.name = "项目官网"
    site.type = "custom"
    site.onclick = {
        try {
            js("AndroidBridge").viewUri(officialProjectUrl)
        } catch (e: dynamic) {
            js("Common").toast("项目官网打开失败")
            js("Log").e(e)
        }
        js("undefined")
    }
    about.push(site)

    val afdian = casObj()
    afdian.name = "爱发电主页"
    afdian.type = "custom"
    afdian.onclick = {
        try {
            if (!casTruthy(js("AndroidBridge").viewUri(
                    "afd://app/openapp?params=%7B%22url%22:%22https://ifdian.net/a/projectxero%22,%22type%22:%221%22%7D"
                ))
            ) {
                js("AndroidBridge").viewUri("https://ifdian.net/a/projectxero")
            }
        } catch (e: dynamic) {
            js("Common").toast("爱发电打开失败")
            js("Log").e(e)
        }
        js("undefined")
    }
    about.push(afdian)

    val betaGroup = casObj()
    betaGroup.name = "加入内测群"
    betaGroup.type = "custom"
    betaGroup.onclick = {
        try {
            js("AndroidBridge").viewUri("https://projectxero.top/qqgroup/cabeta/")
        } catch (e: dynamic) {
            js("Log").e(e)
        }
        js("undefined")
    }
    about.push(betaGroup)

    val license = casObj()
    license.name = "许可协议"
    license.type = "custom"
    license.onclick = {
        js("Common").showWebViewDialog(casUrlObj(officialLicenseUrl))
        js("undefined")
    }
    about.push(license)

    val privacy = casObj()
    privacy.name = "隐私政策"
    privacy.type = "custom"
    privacy.onclick = {
        js("Common").showWebViewDialog(casUrlObj(officialPrivacyUrl))
        js("undefined")
    }
    about.push(privacy)

    val aboutEntry = casObj()
    aboutEntry.name = "关于命令助手"
    aboutEntry.type = "custom"
    aboutEntry.onclick = {
        try {
            js("AndroidBridge").viewUri(officialAboutUrl)
        } catch (e: dynamic) {
            js("Common").toast("关于页面打开失败")
            js("Log").e(e)
        }
        js("undefined")
    }
    about.push(aboutEntry)

    val autoUpdate = casObj()
    autoUpdate.name = "自动检查更新"
    autoUpdate.type = "boolean"
    autoUpdate.get = { !casTruthy(api.settings.skipCheckUpdate) }
    autoUpdate.set = { v: dynamic ->
        api.settings.skipCheckUpdate = !casTruthy(v)
        js("undefined")
    }
    about.push(autoUpdate)

    val diagnostics = casObj()
    diagnostics.name = "自动发送诊断信息"
    diagnostics.description = "信息将用来定位、分析命令助手中的问题，可能包含用户数据"
    diagnostics.type = "boolean"
    diagnostics.get = { !casTruthy(js("erp").notReport) }
    diagnostics.set = { vArg: dynamic ->
        var v = vArg
        if (casLooseEq(js("BuildConfig").variants, "snapshot") && !casTruthy(v)) {
            v = true
            js("Common").toast("快照版必须启用此选项")
        } else if (casLooseEq(js("BuildConfig").variants, "debug") && casTruthy(v)) {
            v = false
            js("Common").toast("调试版必须禁用此选项")
        }
        api.settings.notReportError = !casTruthy(v)
        js("erp").notReport = api.settings.notReportError
        js("undefined")
    }
    about.push(diagnostics)

    about.push(casTagItem("开发者工具"))

    val debugAction = casObj()
    debugAction.id = "enableDebugAction"
    debugAction.name = "启用自定义动作"
    debugAction.type = "boolean"
    debugAction.refresh = {
        js("DebugUtils").updateDebugAction()
        js("undefined")
    }
    // get/set 必须像旧实现一样在调用时读取 this.id。
    debugAction.get = casThis0Js { it: dynamic ->
        casBool(api.settings[it.id])
    }
    debugAction.set = casThis1Js { it: dynamic, v: dynamic ->
        api.settings[it.id] = casBool(v)
        js("undefined")
    }
    about.push(debugAction)

    val jsonEdit = casObj()
    jsonEdit.name = "JSON编辑器"
    jsonEdit.type = "custom"
    jsonEdit.onclick = {
        js("JSONEdit").main()
        js("undefined")
    }
    about.push(jsonEdit)

    val errors = casObj()
    errors.name = "错误记录"
    errors.type = "custom"
    errors.onclick = {
        api.manageErrors()
        js("undefined")
    }
    about.push(errors)

    val console = casObj()
    console.name = "控制台"
    console.type = "custom"
    console.onclick = { _fset: dynamic ->
        js("DebugUtils").showDebugDialog()
        js("undefined")
    }
    about.push(console)

    // 官方信息标签固定在最上方；社区风味在官方信息之后追加蓝色标签和条目。
    val officialLabel = casObj()
    officialLabel.type = "layout"
    officialLabel.maker = {
        val label = casNewTextView()
        label.setText("官方信息")
        label.setPadding(casDp(20), casDp(20), casDp(20), 0)
        js("Common").applyStyle(label, "textview_highlight", 2)
        label
    }
    about.splice(1, 0, officialLabel)

    if (casLength(communityInfo) > 0) {
        val communityRows = casArray()
        val communityLabel = casObj()
        communityLabel.type = "layout"
        communityLabel.maker = {
            val label = casNewTextView()
            label.setText("社区信息")
            label.setPadding(casDp(20), casDp(20), casDp(20), 0)
            // 跟随主题高亮色：白色主题下为蓝字，粉色主题下为粉字
            js("Common").applyStyle(label, "textview_highlight", 2)
            label
        }
        communityRows.push(communityLabel)
        if (casTruthy(communityVersion)) {
            val item = casObj()
            item.name = "社区版本"
            item.type = "custom"
            item.get = { communityVersion }
            communityRows.push(item)
        }
        if (casTruthy(communityMaintainer)) {
            val item = casObj()
            item.name = "维护者"
            item.type = "custom"
            item.get = { communityMaintainer }
            communityRows.push(item)
        }
        var ci = 0
        val communityCount = casLength(communityInfo)
        while (ci < communityCount) {
            communityRows.push(casCommunityRow(communityInfo[ci]))
            ci++
        }
        // 社区信息放在官方信息之后、通用设置之前。
        var insertAt = -1
        ci = 0
        val aboutCount = casLength(about)
        while (ci < aboutCount) {
            if (casLooseEq(about[ci].name, "自动检查更新")) {
                insertAt = ci
                break
            }
            ci++
        }
        if (insertAt < 0) insertAt = casLength(about)
        ci = casLength(communityRows) - 1
        while (ci >= 0) {
            about.splice(insertAt, 0, communityRows[ci])
            ci--
        }
    }

    // 自动检查更新/诊断信息放在社区信息下方，单独列「通用设置」
    val generalTag = casTagItem("通用设置")
    var generalAt = -1
    var gi = 0
    val generalCount = casLength(about)
    while (gi < generalCount) {
        if (casLooseEq(about[gi].name, "自动检查更新")) {
            generalAt = gi
            break
        }
        gi++
    }
    if (generalAt >= 0) about.splice(generalAt, 0, generalTag)

    return about
}

private fun casAboutPlatformMaker(aboutTitle: dynamic, aboutText: dynamic, api: dynamic): dynamic {
    val linear: dynamic = casNewLinearLayout()
    linear.setOrientation(js("G.LinearLayout").VERTICAL)
    linear.setPadding(0, casDp(20), 0, casDp(20))
    linear.setGravity(js("G.Gravity").CENTER)
    val icon: dynamic = casNewImageView()
    icon.setImageResource(js("com.xero.ca.R.drawable.icon"))
    icon.setLayoutParams(casNewLinearParams2(casDp(80), casDp(80)))
    linear.addView(icon)
    val title: dynamic = casNewTextView()
    title.setPadding(0, casDp(15), 0, 0)
    title.setGravity(js("G.Gravity").CENTER)
    title.setText(casAdd(aboutTitle, casAdd("  ", api.getVersionLabel())))
    title.setLayoutParams(casNewLinearParams2(-1, -2))
    js("Common").applyStyle(title, "textview_default", 4)
    linear.addView(title)
    val desp: dynamic = casNewTextView()
    desp.setGravity(js("G.Gravity").CENTER)
    // 风味可以覆盖关于页副标题（例如社区版归属说明），默认保持作者署名
    desp.setText(aboutText)
    desp.setTypeface(casOr(js("G.Typeface").SERIF, js("G.Typeface").DEFAULT))
    desp.setLayoutParams(casNewLinearParams2(-1, -2))
    js("Common").applyStyle(desp, "textview_prompt", 2)
    linear.addView(desp)
    return linear
}

private fun casCommunityRow(item: dynamic): dynamic {
    val row = casObj()
    row.name = casString(casOr(item.name, "社区信息"))
    row.type = "custom"
    row.onclick = {
        try {
            if (casTruthy(item.copy)) {
                js("Common").setClipboardText(casString(item.copy))
                js("Common").toast("已复制到剪贴板")
            }
            if (casTruthy(item.url)) js("AndroidBridge").viewUri(casString(item.url))
        } catch (e: dynamic) {
            js("Log").e(e)
        }
        js("undefined")
    }
    if (casTruthy(item.value)) {
        row.get = { item.value }
    } else if (casTruthy(item.description)) {
        row.description = casString(item.description)
    }
    return row
}

// ---------------- 安装（页面注册） ----------------

/** 注册「关于」页 builder；API 成员由 settings-core 负责。 */
fun installCaSettingsAbout(api: dynamic) {
    casSettingsRegistry().pages.about = { a: dynamic, _self: dynamic ->
        casBuildSettingsAbout(a)
    }
}
