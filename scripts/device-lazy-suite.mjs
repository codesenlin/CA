#!/usr/bin/env node
/**
 * device-lazy-suite.mjs —— CA lazy chunk 真机冷启动冒烟
 *
 * 与 device-lazy-test.mjs（单 chunk）互补：本脚本直接验证主资源里的
 * assets/script.manifest.json 与 assets/split/<全部块>.js，不会注入 debug 覆盖层；
 * 如果发现上次测试留下的 debug manifest，会先改名备份，避免它盖住主 manifest。
 *
 * 用法：
 *   scripts/device-lazy-suite.mjs [选项]
 *
 * 选项：
 *   --no-build        跳过 shellBuildDebug，直接用现有 APK（仍会校验 APK 内容）
 *   --serial <设备>   指定 adb 序列号；默认只接受一台在线设备
 *   --timeout <秒>    等待全部块加载完成的超时，默认 180，最小 30
 *   --keep-debug      不处理 cadroid/app/src/debug/assets/script.manifest.json
 *   -h, --help        显示帮助
 *
 * 退出码：0 全部块加载成功且无崩溃；1 本地/构建/APK 校验问题；2 无设备或安装失败；
 *         3 设备侧 lazy 失败/超时/崩溃。
 *
 * 约束：不改 cadroid 的 gradle 文件；不做 git 操作；日志写到 CA/build/logs/。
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
	listZipEntries,
	lsLine,
	ok,
	parseAdbDeviceSerials,
	readTextOrEmpty,
	readZipTextEntry,
	refreshLogcatSinceStart, startLogcatStream,
	resolveAdbLenient,
	runCli,
	runShellBuildDebug,
	runProcess,
	sleepSync,
	stampNow,
	info,
	warn,
} from "./lib/device-common.mjs";

const CA_DIR = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const PKG = "com.xero.ca.debug";
const ACTIVITY_CLASS = "com.xero.ca.MainActivity";
const APK_REL = "build/outputs/debugApk/app-debug.apk";

const USAGE = `
device-lazy-suite.mjs —— CA lazy chunk 真机冷启动冒烟

与 device-lazy-test.mjs（单 chunk）互补：本脚本直接验证主资源里的
assets/script.manifest.json 与 assets/split/<全部块>.js，不会注入 debug 覆盖层；
如果发现上次测试留下的 debug manifest，会先改名备份，避免它盖住主 manifest。

用法：
  scripts/device-lazy-suite.mjs [选项]

选项：
  --no-build        跳过 shellBuildDebug，直接用现有 APK（仍会校验 APK 内容）
  --serial <设备>   指定 adb 序列号；默认只接受一台在线设备
  --timeout <秒>    等待全部块加载完成的超时，默认 180，最小 30
  --keep-debug      不处理 cadroid/app/src/debug/assets/script.manifest.json
  -h, --help        显示帮助

退出码：0 全部块加载成功且无崩溃；1 本地/构建/APK 校验问题；2 无设备或安装失败；
        3 设备侧 lazy 失败/超时/崩溃。

约束：不改 cadroid 的 gradle 文件；不做 git 操作；日志写到 CA/build/logs/。`;

function parseArgs(argv) {
	let skipBuild = false;
	let keepDebug = false;
	let serial = process.env.ANDROID_SERIAL || "";
	let waitTimeout = 180;
	let index = 0;
	while (index < argv.length) {
		const arg = argv[index];
		if (arg === "-h" || arg === "--help") return { help: true };
		if (arg === "--no-build") {
			skipBuild = true;
			index += 1;
			continue;
		}
		if (arg === "--keep-debug") {
			keepDebug = true;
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
	return { help: false, skipBuild, keepDebug, serial, waitTimeout: timeoutSeconds };
}

/** 与迁移前一致：CADROID_DIR 环境变量优先，否则用 shellconfig 解析（不打印它的提示）。 */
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

/**
 * 从一次 logcat 抓取里收集已加载的 chunk 名。
 *
 * 设备的 main 日志缓冲区只有 256 KiB（logd 还按 UID 配额提前淘汰本进程的旧行），
 * 所以不能只用「最后一次抓取」断言全部块 —— 把每轮抓到的名字并起来才算数，
 * 否则 24 块加载完、最后再抓一次时前几块的行可能已经被挤掉，出现假失败。
 */
function collectLoadedChunks(text, into) {
	const prefix = "lazy chunk loaded: split/";
	for (const line of String(text || "").split("\n")) {
		const index = line.indexOf(prefix);
		if (index < 0) continue;
		let rest = line.slice(index + prefix.length).trim();
		const space = rest.indexOf(" ");
		if (space >= 0) rest = rest.slice(0, space);
		if (rest.endsWith(".js")) into.add(rest.slice(0, -".js".length));
	}
}

function verifyApk(options) {
	const { apk, chunks, logDir, stamp } = options;
	let entries;
	try {
		// unzip -Z1 的替代：直接读 zip 中央目录
		const names = listZipEntries(apk);
		entries = new Set(names);
		fs.writeFileSync(path.join(logDir, `apk-listing-${stamp}.txt`), names.join("\n") + "\n");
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

	let manifest;
	try {
		manifest = JSON.parse(manifestText);
	} catch (error) {
		die(`APK manifest 不是合法 JSON: ${error.message}`);
	}
	const want = chunks.map((name) => `split/${name}.js`);
	const got = Array.isArray(manifest.lazy) ? manifest.lazy : [];
	if (JSON.stringify(got) !== JSON.stringify(want)) {
		console.error("manifest lazy 不匹配：");
		console.error(`  期望 ${JSON.stringify(want)}`);
		console.error(`  实际 ${JSON.stringify(got)}`);
		die("APK manifest 的 lazy 顺序不对");
	}
	for (const name of chunks) {
		if (!entries.has(`assets/split/${name}.js`)) die(`APK 缺少 assets/split/${name}.js`);
	}
	ok(`APK manifest 与 ${chunks.length} 个 assets 校验通过`);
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
	const buildEnv = Object.assign({}, process.env, { JAVA_HOME: javaHome, ANDROID_HOME: androidHome });

	const apk = path.join(CA_DIR, APK_REL);
	const logDir = path.join(CA_DIR, "build/logs");
	ensureDir(logDir);
	const stamp = stampNow();
	const buildLog = path.join(logDir, `device-lazy-suite-build-${stamp}.log`);
	const logcatLog = path.join(logDir, `device-lazy-suite-${stamp}.log`);
	const shot = path.join(logDir, `device-lazy-suite-start-${stamp}.png`);

	const chunks = LAZY_CHUNKS;
	if (!chunks.length) die("chunk 清单为空");

	const selected = resolveDevice(adb, options.serial);
	info(`设备: ${selected}`);

	// debug 覆盖层：避免旧 manifest 盖住主 manifest
	if (!options.keepDebug) {
		const debugManifest = path.join(cadroidDir, "app/src/debug/assets/script.manifest.json");
		if (isFile(debugManifest)) {
			const backup = `${debugManifest}.bak-${stamp}`;
			fs.renameSync(debugManifest, backup);
			warn(`已移走 debug manifest（旧覆盖层）→ ${path.basename(backup)}`);
		}
	}

	if (options.skipBuild) {
		warn("跳过构建（--no-build），使用现有 APK");
	} else {
		info(`构建 debug APK（shellBuildDebug），日志: ${buildLog}`);
		const { code } = runShellBuildDebug({ caDir: CA_DIR, env: buildEnv, logFile: buildLog });
		if (code !== 0) die(`构建失败（exit=${code}），日志: ${buildLog}`);
		ok("构建完成");
	}
	if (!isFile(apk)) die(`APK 不存在: ${apk}`);

	verifyApk({ apk, chunks, logDir, stamp });

	// 安装 / 冷启动
	info(`安装 APK: ${apk}`);
	const install = adbMerged(adb, ["-s", selected, "install", "-r", "-d", apk]);
	const installOutput = install.output || "";
	const installCode = install.status === null ? 127 : install.status;
	if (installCode !== 0 || !installOutput.includes("Success")) {
		process.stderr.write(installOutput.endsWith("\n") ? installOutput : installOutput + "\n");
		die(`安装失败（exit=${installCode}）`);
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

	info(`等待 ${chunks.length} 块 lazy chunk（最多 ${options.waitTimeout}s）…`);
	let status = "timeout";
	const loadedChunks = new Set();
	let sawFatal = false;
	let sawFailed = false;
	for (let elapsed = 0; elapsed < options.waitTimeout; elapsed += 2) {
		sleepSync(2000);
		const text = readTextOrEmpty(logcatLog);
		if (text.includes("FATAL EXCEPTION")) sawFatal = true;
		if (text.includes("lazy chunk failed: split/")) sawFailed = true;
		collectLoadedChunks(text, loadedChunks);
		if (sawFatal) {
			status = "crash";
			break;
		}
		if (sawFailed) {
			status = "failed";
			break;
		}
		if (loadedChunks.size >= chunks.length) {
			status = "loaded";
			break;
		}
	}
	logStream.stop();
	if (!sawFatal && !sawFailed) {
		collectLoadedChunks(readTextOrEmpty(logcatLog), loadedChunks);
		if (status === "timeout" && loadedChunks.size >= chunks.length) status = "loaded";
	}

	// 截图 + 报告
	const shotResult = runProcess(adb, ["-s", selected, "exec-out", "screencap", "-p"], { encoding: null });
	if (shotResult.status === 0 && shotResult.stdout && shotResult.stdout.length) {
		fs.writeFileSync(shot, shotResult.stdout);
	} else {
		warn("截图失败");
	}

	const logText = readTextOrEmpty(logcatLog);
	console.log();
	console.log(`=== 关键日志（完整: ${logcatLog}）===`);
	const keyPattern = /script manifest|shared stdlib|Script Compiled|脚本执行|lazy chunk|FATAL EXCEPTION|AndroidRuntime|E\/Script|W\/Script|CaKotlin|脚本引擎/;
	const matched = grepTail(logText, keyPattern, 80);
	console.log(matched.matched ? matched.text : "（没有匹配到关键行）");
	console.log();
	console.log("主包:");
	for (const file of [
		path.join(CA_DIR, "build/outputs/kotlin-js/ca-kotlin.cjs"),
		path.join(cadroidDir, "app/src/main/assets/script.cjs"),
		apk,
	]) {
		if (isFile(file)) console.log(`  ${lsLine(file)}`);
	}
	console.log(`截图: ${shot}`);

	if (status === "loaded") {
		for (const name of chunks) {
			if (!loadedChunks.has(name)) {
				warn(`缺少 ${name} 的 loaded 日志`);
				status = "failed";
			}
		}
	} else if (status === "crash") {
		console.log();
		console.log(headLines(grepAfter(logText, "FATAL EXCEPTION", 30), 60));
		dieDevice("启动过程崩溃");
	} else if (status === "failed") {
		console.log();
		console.log(headLines(grepAfter(logText, "lazy chunk failed: split/", 12), 80));
		dieDevice("有 lazy chunk 加载失败");
	} else {
		warn(`等待 ${options.waitTimeout}s 未看到全部 lazy chunk loaded`);
		dieDevice("超时");
	}

	if (status === "loaded") {
		ok(`${chunks.length} 块 lazy chunk 全部加载：${chunks.map((name) => name + " ").join("")}`);
		ok(`日志: ${logcatLog}`);
		return 0;
	}
	dieDevice(`lazy chunk 状态异常: ${status}`);
}

runCli(main);
