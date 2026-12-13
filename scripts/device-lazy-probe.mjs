#!/usr/bin/env node
/**
 * device-lazy-probe.mjs —— CA lazy chunk 真机 UI API 探针
 *
 * 在 debug 覆盖层里追加一块 zz-lazy-ui-probe.js，让它排在 24 块 lazy chunk 之后
 * （manifest 顺序即加载顺序）。全部块加载完后，探针检查：
 *   - UI API 是 function（showSourceMan / showLibraryMan / showOnlineLib / ...）
 *   - CA.Library.__lazy = menus + donate，menus 五个入口，donate 是 function
 *   - CA.Library 的 manager（initLibrary / checkPackVer / ...）仍是 function
 *   - CA.Icon / CA.Features / CA.checkFeatures / CA.hasFeature 齐全
 *   - 设置子页注册表 CaSettings.pages
 * 结果用 android.util.Log.i("CA_UI_PROBE", ...) 打到 logcat，本脚本解析并断言。
 *
 * 用法：
 *   scripts/device-lazy-probe.mjs [选项]
 *
 * 选项：
 *   --serial <设备>     指定 adb 序列号；默认只接受一台在线设备
 *   --timeout <秒>      等待探针结果的超时，默认 180，最小 30
 *   --keep-assets       保留 debug 覆盖层（默认跑完清理并重建无探针 APK）
 *   --no-clean-build    清理 debug 文件后不重建/重装 APK（只清源码树）
 *   -h, --help          显示帮助
 *
 * 退出码：0 探针全部通过；1 本地/构建/APK 问题；2 无设备或安装失败；
 *         3 设备侧失败（启动崩溃 / 探针失败 / 超时）。
 *
 * 约束：不改 cadroid 的 gradle；不做 git 操作；日志写到 CA/build/logs/。
 *       探针文件只在 cadroid/app/src/debug/assets/ 下，退出时默认清理干净。
 */
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { LAZY_CHUNKS } from "../tools/lib/lazyAssets.mjs";
import shellconfig from "../tools/lib/shellconfig.mjs";
import {
	adbMerged,
	adbQuiet,
	adbStdout,
	currentEpochSeconds,
	defaultEnv,
	die,
	dieDevice,
	dieNoDevice,
	ensureDir,
	grepAfter,
	grepTail,
	headLines,
	indentLines,
	isDir,
	isFile,
	lastLineContaining,
	listZipEntries,
	ok,
	parseAdbDeviceSerials,
	readTextOrEmpty,
	readZipTextEntry,
	refreshLogcatSinceStart, startLogcatStream,
	resolveAdbLenient,
	runCli,
	runProcess,
	runShellBuildDebug,
	sleepSync,
	stampNow,
	info,
	warn,
} from "./lib/device-common.mjs";

const CA_DIR = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const PKG = "com.xero.ca.debug";
const ACTIVITY_CLASS = "com.xero.ca.MainActivity";
const APK_REL = "build/outputs/debugApk/app-debug.apk";
const PROBE_NAME = "zz-lazy-ui-probe";
const PROBE_ASSET = `split/${PROBE_NAME}.js`;
const MARKER = "CA_UI_PROBE";

const USAGE = `
device-lazy-probe.mjs —— CA lazy chunk 真机 UI API 探针

在 debug 覆盖层里追加一块 zz-lazy-ui-probe.js，让它排在 24 块 lazy chunk 之后
（manifest 顺序即加载顺序）。全部块加载完后，探针检查：
  - UI API 是 function（showSourceMan / showLibraryMan / showOnlineLib / ...）
  - CA.Library.__lazy = menus + donate，menus 五个入口，donate 是 function
  - CA.Library 的 manager（initLibrary / checkPackVer / ...）仍是 function
  - CA.Icon / CA.Features / CA.checkFeatures / CA.hasFeature 齐全
  - 设置子页注册表 CaSettings.pages
结果用 android.util.Log.i("CA_UI_PROBE", ...) 打到 logcat，本脚本解析并断言。

用法：
  scripts/device-lazy-probe.mjs [选项]

选项：
  --serial <设备>     指定 adb 序列号；默认只接受一台在线设备
  --timeout <秒>      等待探针结果的超时，默认 180，最小 30
  --keep-assets       保留 debug 覆盖层（默认跑完清理并重建无探针 APK）
  --no-clean-build    清理 debug 文件后不重建/重装 APK（只清源码树）
  -h, --help          显示帮助

退出码：0 探针全部通过；1 本地/构建/APK 问题；2 无设备或安装失败；
        3 设备侧失败（启动崩溃 / 探针失败 / 超时）。

约束：不改 cadroid 的 gradle；不做 git 操作；日志写到 CA/build/logs/。
      探针文件只在 cadroid/app/src/debug/assets/ 下，退出时默认清理干净。`;

/** 注入到设备里的探针脚本（与迁移前逐字一致，只改了来源注释里的文件名）。 */
const PROBE_JS = `/* CA lazy chunk UI API probe —— 由 scripts/device-lazy-probe.mjs 临时注入，不要提交。 */
(function () {
	var global = (typeof MapScript !== 'undefined' ? MapScript.global : globalThis);
	var CA = global.CA || {};
	var failures = [];
	function wantFn(name, value) {
		if (typeof value !== 'function') failures.push(name + ' expected function, got ' + (value === null ? 'null' : typeof value));
	}
	var uiApis = [
		'showSourceMan', 'showLibraryMan', 'showOnlineLib', 'showModeChooser',
		'showManageBgImage', 'showIconChooser', 'customIcon', 'drawQRCode',
		'showDonateDialog', 'showSettings', 'showFavoriteEdit', 'showIDList',
		'showBatchBuilder', 'showAgreement'
	];
	for (var i = 0; i < uiApis.length; i++) wantFn('CA.' + uiApis[i], CA[uiApis[i]]);

	var lib = CA.Library || {};
	['initLibrary', 'loadBuiltinLibraries', 'addLibrary', 'loadLibrary', 'checkPackVer']
		.forEach(function (k) { wantFn('CA.Library.' + k, lib[k]); });
	if (!CA.Library || typeof CA.Library !== 'object') failures.push('CA.Library expected object');
	var lazy = lib.__lazy || null;
	if (!lazy) failures.push('CA.Library.__lazy missing');
	if (lazy && !lazy.menus) failures.push('CA.Library.__lazy.menus missing');
	if (lazy && typeof lazy.donate !== 'function') failures.push('CA.Library.__lazy.donate expected function');
	var menuKeys = lazy && lazy.menus ? Object.keys(lazy.menus).sort() : [];
	var wantMenus = ['contextMenu', 'disabledMenu', 'enabledMenu', 'errMenu', 'itemMenu'];
	wantMenus.forEach(function (k) {
		if (menuKeys.indexOf(k) < 0 || typeof lazy.menus[k] !== 'function') failures.push('CA.Library.__lazy.menus.' + k);
	});

	if (!CA.Assist || typeof CA.Assist !== 'object') failures.push('CA.Assist missing');
	wantFn('CA.Assist.editParamDialog', CA.Assist && CA.Assist.editParamDialog);
	wantFn('CA.Assist.chooseCommand', CA.Assist && CA.Assist.chooseCommand);
	if (CA.Assist && typeof CA.Assist.active !== 'boolean') failures.push('CA.Assist.active expected boolean');

	wantFn('CA.IntelliSense.show', CA.IntelliSense && CA.IntelliSense.show);
	wantFn('CA.IntelliSense.proc', CA.IntelliSense && CA.IntelliSense.proc);
	wantFn('CA.IntelliSense.matchParam', CA.IntelliSense && CA.IntelliSense.matchParam);

	var icon = CA.Icon || {};
	wantFn('CA.Icon.default', icon.default);
	wantFn('CA.Icon.default_old', icon.default_old);
	var features = CA.Features && typeof CA.Features === 'object' ? Object.keys(CA.Features).sort() : [];
	['enableCommand', 'enableCommandBlock', 'enableLocalCoord', 'version_1_1'].forEach(function (k) {
		if (features.indexOf(k) < 0) failures.push('CA.Features.' + k);
	});
	wantFn('CA.checkFeatures', CA.checkFeatures);
	wantFn('CA.hasFeature', CA.hasFeature);

	var pages = (global.CaSettings && global.CaSettings.pages) || {};
	var pageKeys = Object.keys(pages).sort();
	['about', 'appearance', 'intellisense', 'performance', 'userdata'].forEach(function (p) {
		if (typeof pages[p] !== 'function') failures.push('CaSettings.pages.' + p);
	});

	var out = {
		marker: 'CA_UI_PROBE',
		ok: failures.length === 0,
		failures: failures,
		lazy: lazy ? Object.keys(lazy).sort().join(',') : '',
		menuKeys: menuKeys.join(','),
		donate: lazy ? typeof lazy.donate : 'missing',
		features: features.join(','),
		pages: pageKeys.join(','),
		uiApiCount: uiApis.length
	};
	var line = 'CA_UI_PROBE ' + JSON.stringify(out);
	try {
		android.util.Log.i('CA_UI_PROBE', line);
	} catch (e1) {
		try { Log.d(line); } catch (e2) { print(line); }
	}
})();
`;

function parseArgs(argv) {
	let keepAssets = false;
	let cleanBuild = true;
	let serial = process.env.ANDROID_SERIAL || "";
	let waitTimeout = 180;
	let index = 0;
	while (index < argv.length) {
		const arg = argv[index];
		if (arg === "-h" || arg === "--help") return { help: true };
		if (arg === "--keep-assets") {
			keepAssets = true;
			index += 1;
			continue;
		}
		if (arg === "--no-clean-build") {
			cleanBuild = false;
			index += 1;
			continue;
		}
		if (arg === "--serial") {
			if (index + 1 >= argv.length) die("--serial 缺少参数");
			serial = argv[index + 1];
			index += 2;
			continue;
		}
		if (arg === "--timeout") {
			if (index + 1 >= argv.length) die("--timeout 缺少参数");
			waitTimeout = argv[index + 1];
			index += 2;
			continue;
		}
		if (arg.startsWith("-")) die(`未知选项: ${arg}（--help 查看用法）`);
		die(`多余的参数: ${arg}`);
	}
	if (!/^[0-9]+$/.test(String(waitTimeout))) die("--timeout 需要整数秒");
	const timeoutSeconds = Number(waitTimeout);
	if (timeoutSeconds < 30) die("--timeout 最小 30 秒");
	return { help: false, keepAssets, cleanBuild, serial, waitTimeout: timeoutSeconds };
}

function resolveCadroidDir() {
	let cadroidDir = process.env.CADROID_DIR || "";
	if (!cadroidDir) {
		const savedLog = console.log;
		console.log = () => {};
		try {
			const config = shellconfig.shell(CA_DIR);
			cadroidDir = (config && config.shellPath) || "";
		} catch (error) {
			cadroidDir = "";
		} finally {
			console.log = savedLog;
		}
	}
	if (!cadroidDir || !isDir(cadroidDir)) die("解析不到 cadroid 目录（可设 CADROID_DIR）");
	return cadroidDir;
}

function resolveDevice(adb, requestedSerial) {
	const result = runProcess(adb, ["devices"]);
	if (result.stderr) process.stderr.write(result.stderr);
	const devices = parseAdbDeviceSerials(result.stdout || "");
	if (devices.length === 0) {
		const detailed = adbStdout(adb, ["devices", "-l"]);
		if (detailed.output) process.stdout.write(detailed.output.endsWith("\n") ? detailed.output : detailed.output + "\n");
		dieNoDevice("没有在线设备");
	}
	if (devices.length > 1 && !requestedSerial) {
		die(`检测到多台设备，用 --serial 指定：${devices.join(" ")}`);
	}
	return requestedSerial || devices[0];
}

function verifyApk(options) {
	const { apk, chunks, logDir, stamp } = options;
	let entries;
	try {
		// unzip -Z1 的替代：直接读 zip 中央目录
		const names = listZipEntries(apk);
		entries = new Set(names);
		fs.writeFileSync(path.join(logDir, `apk-listing-probe-${stamp}.txt`), names.join("\n") + "\n");
	} catch (error) {
		die(`APK 读取失败（不是有效的 zip）: ${error.message}`);
	}

	let manifestText = "";
	try {
		manifestText = readZipTextEntry(apk, "assets/script.manifest.json") || "";
	} catch (error) {
		die(`读取 APK 里的 manifest 失败: ${error.message}`);
	}
	if (!manifestText) die("APK 里没有 assets/script.manifest.json");
	if (!entries.has(`assets/${PROBE_ASSET}`)) {
		die(`APK 缺少 assets/${PROBE_ASSET}（debug 覆盖层没进包）`);
	}

	let manifest;
	try {
		manifest = JSON.parse(manifestText);
	} catch (error) {
		die(`APK manifest 不是合法 JSON: ${error.message}`);
	}
	const got = Array.isArray(manifest.lazy) ? manifest.lazy : [];
	const want = chunks.map((name) => `split/${name}.js`).concat([PROBE_ASSET]);
	if (JSON.stringify(got) !== JSON.stringify(want)) {
		console.error("manifest lazy 不匹配");
		console.error(`  期望 ${JSON.stringify(want)}`);
		console.error(`  实际 ${JSON.stringify(got)}`);
		die("APK manifest 顺序不对");
	}
	ok(`APK manifest 与 ${chunks.length} 块 + 探针校验通过`);
}

/** 清理状态放在模块级：runCli 的 finally 与信号处理都能安全地收尾一次。 */
let probeState = null;

/** 探针运行前不存在的空目录（assets/、assets/split/）在清理时一并删掉。 */
function removeCreatedEmptyDirs(state) {
	const splitDir = path.join(state.debugAssets, "split");
	if (!state.splitExisted) {
		try {
			fs.rmdirSync(splitDir);
		} catch (error) {
			/* 非空或已不存在：保留 */
		}
	}
	if (!state.debugAssetsExisted) {
		try {
			fs.rmdirSync(state.debugAssets);
		} catch (error) {
			/* 非空或已不存在：保留 */
		}
	}
}

function cleanupProbe(state) {
	if (!state || !state.cleanupArmed || state.cleaned) return;
	state.cleaned = true;
	if (state.options.keepAssets) {
		warn(`--keep-assets：保留 debug 覆盖层（${state.debugAssets}）`);
		return;
	}
	if (!state.injected) {
		// 还没有写探针就失败了：清掉可能残留的 debug manifest（迁移前是 `rm -f … || true`）
		try {
			fs.rmSync(state.debugManifest, { force: true });
		} catch (error) {
			/* 忽略 */
		}
		removeCreatedEmptyDirs(state);
		return;
	}
	try {
		fs.rmSync(state.probePath, { force: true });
	} catch (error) {
		/* 忽略 */
	}
	if (state.manifestBackup && isFile(state.manifestBackup)) {
		fs.renameSync(state.manifestBackup, state.debugManifest);
	} else {
		try {
			fs.rmSync(state.debugManifest, { force: true });
		} catch (error) {
			/* 忽略 */
		}
	}
	if (state.options.cleanBuild) {
		info("清理：重建无探针的 debug APK");
		const { code } = runShellBuildDebug({
			caDir: CA_DIR,
			env: state.buildEnv,
			logFile: path.join(state.logDir, `device-lazy-probe-clean-${state.stamp}.log`),
			echo: false,
		});
		if (code !== 0) {
			warn(`清理构建失败（看 device-lazy-probe-clean-${state.stamp}.log）；源码树已清理，APK 可能仍含探针`);
		} else if (adbQuiet(state.adb, ["-s", state.selected, "install", "-r", "-d", state.apk])) {
			ok("已重装无探针 APK");
		} else {
			warn("无探针 APK 重装失败（设备可能离线）");
		}
	}
	removeCreatedEmptyDirs(state);
	ok("debug 覆盖层已清理");
}

/** 迁移前是 bash 的 `trap cleanup EXIT`：Ctrl-C 也要把 debug 覆盖层收干净。 */
function armSignalCleanup() {
	for (const signal of ["SIGINT", "SIGTERM", "SIGHUP"]) {
		process.on(signal, () => {
			try {
				cleanupProbe(probeState);
			} catch (error) {
				/* 收尾失败也照常退出 */
			}
			process.exit(130);
		});
	}
}

function main() {
	const options = parseArgs(process.argv.slice(2));
	if (options.help) {
		console.log(USAGE);
		return 0;
	}

	const { javaHome, androidHome } = defaultEnv();
	const adb = resolveAdbLenient(androidHome, process.env.ADB || "");
	const cadroidDir = resolveCadroidDir();
	if (!isFile(path.join(cadroidDir, "app/src/main/AndroidManifest.xml"))) {
		die(`cadroid 目录不像 cadroid 工程: ${cadroidDir}`);
	}
	const buildEnv = Object.assign({}, process.env, { JAVA_HOME: javaHome, ANDROID_HOME: androidHome });

	const apk = path.join(CA_DIR, APK_REL);
	const logDir = path.join(CA_DIR, "build/logs");
	ensureDir(logDir);
	const stamp = stampNow();
	const buildLog = path.join(logDir, `device-lazy-probe-build-${stamp}.log`);
	const logcatLog = path.join(logDir, `device-lazy-probe-${stamp}.log`);
	const debugAssets = path.join(cadroidDir, "app/src/debug/assets");
	const debugManifest = path.join(debugAssets, "script.manifest.json");
	const probePath = path.join(debugAssets, PROBE_ASSET);

	const chunks = LAZY_CHUNKS;
	if (!chunks.length) die("chunk 清单为空");
	for (const name of chunks) {
		if (!isFile(path.join(CA_DIR, "build/split", name, `${name}.js`))) {
			die(`缺少 chunk 产物: split/${name}/${name}.js（先跑 node scripts/build-lazy-all.mjs）`);
		}
	}

	const selected = resolveDevice(adb, options.serial);
	info(`设备: ${selected}`);

	// 从这里开始（对应迁移前的 trap 注册点）失败/退出都要清理 debug 覆盖层
	probeState = {
		options, adb, selected, buildEnv, apk, logDir, stamp, buildLog, logcatLog,
		debugAssets, debugManifest, probePath, chunks,
		debugAssetsExisted: isDir(debugAssets),
		splitExisted: isDir(path.join(debugAssets, "split")),
		injected: false,
		manifestBackup: "",
		cleaned: false,
		cleanupArmed: true,
	};
	armSignalCleanup();
	return runProbe(probeState);
}

function runProbe(state) {
	const {
		options, adb, selected, buildEnv, apk, logDir, stamp, buildLog, logcatLog,
		debugAssets, debugManifest, probePath, chunks,
	} = state;

	// ---------- 注入 debug 覆盖层 ----------
	ensureDir(path.join(debugAssets, "split"));
	if (isFile(debugManifest)) {
		const backup = `${debugManifest}.probe-backup-${stamp}`;
		fs.renameSync(debugManifest, backup);
		state.manifestBackup = backup;
		warn(`已备份现有 debug manifest → ${path.basename(backup)}`);
	}

	fs.writeFileSync(probePath, PROBE_JS);
	state.injected = true;
	ok(`已注入探针 ${PROBE_ASSET}`);

	fs.writeFileSync(
		debugManifest,
		JSON.stringify({
			core: "script.cjs",
			stdlib: "script-stdlib.js",
			lazy: chunks.map((name) => `split/${name}.js`).concat([PROBE_ASSET]),
		}, null, 2) + "\n",
	);
	ok(`debug manifest: ${chunks.length} 块 + 探针`);

	// ---------- 构建 ----------
	info(`构建 debug APK（shellBuildDebug），日志: ${buildLog}`);
	const build = runShellBuildDebug({ caDir: CA_DIR, env: buildEnv, logFile: buildLog });
	if (build.code !== 0) die(`构建失败（exit=${build.code}），日志: ${buildLog}`);
	if (!isFile(apk)) die(`APK 不存在: ${apk}`);

	verifyApk({ apk, chunks, logDir, stamp });

	// ---------- 安装 / 启动 ----------
	info(`安装 APK: ${apk}`);
	const install = adbMerged(adb, ["-s", selected, "install", "-r", "-d", apk]);
	const installOutput = install.output || "";
	const installCode = install.status === null ? 127 : install.status;
	if (installCode !== 0 || !installOutput.includes("Success")) {
		process.stderr.write(installOutput.endsWith("\n") ? installOutput : installOutput + "\n");
		dieNoDevice(`安装失败（exit=${installCode}）`);
	}
	ok("安装完成");

	adbQuiet(adb, ["-s", selected, "shell", "am", "force-stop", PKG]);
	adbQuiet(adb, ["-s", selected, "logcat", "-c"]);
	const epoch = adbStdout(adb, ["-s", selected, "shell", "date", "+%s"]);
	let logStartEpoch = Number.parseInt(String(epoch.stdout || "").replace(/\r/g, "").trim(), 10);
	if (!Number.isFinite(logStartEpoch)) logStartEpoch = currentEpochSeconds();
	info(`冷启动 ${PKG}/${ACTIVITY_CLASS}（日志起点 ${logStartEpoch}）`);
	const logStream = startLogcatStream({ adb, serial: selected, logFile: logcatLog });
	const start = adbMerged(adb, [
		"-s", selected, "shell", "am", "start", "-W",
		"-a", "android.intent.action.MAIN",
		"-c", "android.intent.category.LAUNCHER",
		"-n", `${PKG}/${ACTIVITY_CLASS}`,
	]);
	if (start.output) process.stdout.write(indentLines(start.output) + "\n");
	const startCode = start.status === null ? 127 : start.status;
	if (startCode !== 0) { logStream.stop(); dieDevice(`am start 失败（exit=${startCode}）`); }

	info(`等待探针结果（最多 ${options.waitTimeout}s）…`);
	let status = "timeout";
	// 设备 main 日志只有 256 KiB，logd 还会按 UID 淘汰本进程的旧行；探针行可能
	// 在「看到」之后的下一次抓取里被挤掉，所以把看到的那一行记住，报告不再重读。
	let probeAnswer = "";
	let sawFailed = false;
	let sawFatal = false;
	for (let elapsed = 0; elapsed < options.waitTimeout; elapsed += 2) {
		sleepSync(2000);
		const text = readTextOrEmpty(logcatLog);
		if (!probeAnswer) probeAnswer = lastLineContaining(text, `${MARKER} {`);
		if (text.includes(`lazy chunk failed: ${PROBE_ASSET}`)) sawFailed = true;
		if (text.includes("FATAL EXCEPTION")) sawFatal = true;
		if (probeAnswer) {
			status = "done";
			break;
		}
		if (sawFailed) {
			status = "failed";
			break;
		}
		if (sawFatal) {
			status = "crash";
			break;
		}
	}
	logStream.stop();
	const logText = readTextOrEmpty(logcatLog);
	if (!probeAnswer) probeAnswer = lastLineContaining(logText, `${MARKER} {`);
	if (status === "timeout") {
		if (probeAnswer) status = "done";
		else if (sawFailed) status = "failed";
		else if (sawFatal) status = "crash";
	}
	console.log();
	console.log(`=== 关键日志（完整: ${logcatLog}）===`);
	const keyPattern = /script manifest|shared stdlib|lazy chunk|CA_UI_PROBE|FATAL EXCEPTION|AndroidRuntime|E\/Script|W\/Script/;
	const matched = grepTail(logText, keyPattern, 60);
	console.log(matched.matched ? matched.text : "（没有匹配到关键行）");

	if (status === "done") {
		const probeLine = probeAnswer || lastLineContaining(logText, `${MARKER} {`);
		const markerIndex = probeLine.indexOf(`${MARKER} `);
		const probeJson = (markerIndex >= 0 ? probeLine.slice(markerIndex + MARKER.length + 1) : "").split("\r")[0];
		let data;
		try {
			data = JSON.parse(probeJson);
		} catch (error) {
			console.error(`  probe: 无法解析结果: ${error.message}`);
			dieDevice("UI API 探针有失败项（见上）");
		}
		if (data.ok) {
			console.log(`  probe: ok=true lazy=${data.lazy} menus=${data.menuKeys} donate=${data.donate}`);
			console.log(`  probe: features=${data.features} pages=${data.pages} uiApi=${data.uiApiCount}`);
		} else {
			console.error("  probe: ok=false");
			for (const failure of data.failures || []) console.error(`  - ${failure}`);
			dieDevice("UI API 探针有失败项（见上）");
		}
		ok("UI API 探针通过：24 块加载后 Library/Icon/Features/manager/页面齐全");
		return 0;
	}
	if (status === "failed") {
		console.log();
		console.log(headLines(grepAfter(logText, `lazy chunk failed: ${PROBE_ASSET}`, 15), 40));
		dieDevice("探针 chunk 执行失败（看上面的异常栈）");
	}
	if (status === "crash") {
		console.log();
		console.log(headLines(grepAfter(logText, "FATAL EXCEPTION", 30), 60));
		dieDevice("启动过程崩溃");
	}
	console.log();
	warn(`等待 ${options.waitTimeout}s 仍未看到 ${MARKER}`);
	dieDevice("超时：探针没执行（可能主脚本还在编译，或 lazy 加载中断）");
}

runCli(main, {
	finally: () => {
		cleanupProbe(probeState);
	},
});
