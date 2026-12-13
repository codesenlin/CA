#!/usr/bin/env node
/**
 * device-lazy-test.mjs — CA 真机 lazy chunk 冒烟测试
 *
 * 把任意一个已编译好的 lazy chunk 塞进 cadroid 的 debug 资源覆盖层，重新打一个
 * debug APK，装到真机上冷启动，再抓 logcat 确认「shared stdlib / lazy chunk」这两步。
 * 设备离线、Activity 起不来、chunk 报错都会明确失败，不会无限等待。
 *
 * 用法：
 *   scripts/device-lazy-test.mjs <lazy.js | lazy 名称> [选项]
 *
 *   例子：
 *     node scripts/device-lazy-test.mjs /tmp/lazy-idlist/build/js/packages/lazy-idlist/kotlin/lazy-idlist.js
 *     node scripts/device-lazy-test.mjs idlist --no-build
 *     node scripts/device-lazy-test.mjs --list          # 看看有哪些现成的 chunk
 *     node scripts/device-lazy-test.mjs --list idlist
 *
 * 选项：
 *   --no-build         跳过 shellBuildDebug，直接用现有 APK（会校验 APK 里确实有这个 chunk）
 *   --serial <设备>    指定 adb 序列号（多设备时必需；也可用 ANDROID_SERIAL 环境变量）
 *   --timeout <秒>     等 lazy chunk 日志的超时，默认 90，最小 10
 *   --search-dir <目录> 额外搜索目录（可重复；递归找 <name>.js / lazy-<name>.js / *-<name>.js）
 *   --list             只列出候选 chunk，不做任何改动
 *   -h, --help         显示帮助
 *
 * 环境变量（都有本机默认值）：
 *   JAVA_HOME     默认 /usr/lib/jvm/java-25-openjdk-amd64
 *   ANDROID_HOME  默认 /home/forest/Android/Sdk
 *   CADROID_DIR   默认从 CA/build/generated/shellConfig.json 的 shellPath 读，再退到同级 cadroid
 *   ADB           adb 可执行文件（默认 $ANDROID_HOME/platform-tools/adb 或 PATH 里的 adb）
 *   LOG_DIR       构建日志 / logcat 输出目录，默认 CA/build/logs
 *
 * 流程：
 *   1. 解析 lazy 参数（显式路径 > CA/split > build/dist > 搜索目录）
 *   2. 检查 adb 设备（早失败，免得白构建）
 *   3. 复制到 <cadroid>/app/src/debug/assets/split/<name>.js
 *   4. 写 debug 覆盖层的 assets/script.manifest.json
 *      {"core":"script.cjs","stdlib":"script-stdlib.js","lazy":["split/<name>.js"]}
 *   5. cd CA && node ./tools/main.mjs shellBuildDebug
 *   6. 校验 APK 里真的有 assets/split/<name>.js 和对应 manifest（防 --no-build 用旧包）
 *   7. adb install -r -d → force-stop → 冷启动 com.xero.ca.debug/com.xero.ca.MainActivity
 *   8. 轮询 logcat，抓 shared stdlib / lazy chunk / 脚本错误 / 崩溃
 *
 * 退出码：
 *   0  lazy chunk 加载成功
 *   1  本地问题（参数、lazy 文件、注入、构建、APK 校验）
 *   2  没有可用 adb 设备（离线/未授权/多设备没指定 --serial）
 *   3  设备侧失败（安装、启动、等待超时、lazy chunk failed、崩溃）
 *
 * 约束：不修改 cadroid 的 gradle 文件，也不做任何 git 操作。debug 覆盖层会保留，
 *       方便你重复测试；换 chunk 再跑一次即可，不会污染 main 资源。
 */
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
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
	humanSize,
	indentLines,
	isDir,
	isExecutable,
	isFile,
	javaExecutableName,
	listZipEntries,
	ok,
	parseAdbDevicesTab,
	readTextOrEmpty,
	readZipTextEntry,
	realpathOrNull,
	refreshLogcatSinceStart, startLogcatStream,
	resolveAdbStrict,
	runCli,
	runShellBuildDebug,
	sleepSync,
	splitLines,
	stampNow,
	info,
	warn,
} from "./lib/device-common.mjs";

const CA_DIR = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const SELF = "scripts/device-lazy-test.mjs";
const PKG = "com.xero.ca.debug";
const ACTIVITY_CLASS = "com.xero.ca.MainActivity";
const APK_REL = "build/outputs/debugApk/app-debug.apk";

const USAGE = `CA 真机 lazy chunk 测试

用法:
  ${SELF} <lazy.js | lazy 名称> [选项]
  ${SELF} --list [过滤词]

选项:
  --no-build          跳过 shellBuildDebug，直接用现有 APK（会校验 APK 里确实有这个 chunk）
  --serial <设备>     指定 adb 序列号（多设备时必需；也可用 ANDROID_SERIAL）
  --timeout <秒>      等 lazy chunk 日志的超时，默认 90，最小 10
  --search-dir <目录> 额外搜索目录（可重复）
  --list              只列出候选 chunk，不做任何改动
  -h, --help          显示本帮助

lazy 参数:
  1) 直接给 .js 路径: /tmp/lazy-idlist/build/js/packages/lazy-idlist/kotlin/lazy-idlist.js
  2) 给名字（自动在 CA/split、CA/build/dist、CA/build/outputs、CA/build/ca-kotlin/js/packages
     以及 --search-dir 里找 <name>.js / lazy-<name>.js / *-<name>.js）: idlist

流程:
  注入 debug assets → shellBuildDebug → 校验 APK → adb install → 冷启动 → 抓 logcat

退出码: 0 成功 / 1 本地问题 / 2 无设备 / 3 设备侧失败`;

/** 递归时跳过的目录，等价于迁移前 find 的 -prune 列表。 */
const PRUNE_DIRS = new Set(["node_modules", ".gradle", ".kotlin", "kotlin-js-store"]);

function usage(toStderr = false) {
	if (toStderr) console.error(USAGE);
	else console.log(USAGE);
}

/** 与 `basename "$1"` + `${n%.js}` 一致。 */
function normalizeName(value) {
	const base = path.basename(value);
	return base.endsWith(".js") ? base.slice(0, -".js".length) : base;
}

function validateName(name) {
	if (!/^[A-Za-z0-9][A-Za-z0-9._-]*$/.test(name)) {
		die(`lazy 名称不合法: '${name}'（只允许字母、数字、点、下划线、连字符，且不能以符号开头）`);
	}
}

/**
 * 遍历目录（深度 ≤ maxDepth），onFile 返回 true 时提前结束。
 * 跳过 PRUNE_DIRS；符号链接按 `find -type f` 的语义忽略。
 */
function walkFiles(root, onFile, maxDepth = 7) {
	if (!isDir(root)) return false;
	const visit = (dir, depth) => {
		let entries;
		try {
			entries = fs.readdirSync(dir, { withFileTypes: true });
		} catch (error) {
			return false;
		}
		entries.sort((left, right) => left.name.localeCompare(right.name));
		for (const entry of entries) {
			const full = path.join(dir, entry.name);
			const childDepth = depth + 1;
			if (entry.isDirectory()) {
				if (PRUNE_DIRS.has(entry.name)) continue;
				if (childDepth < maxDepth && visit(full, childDepth)) return true;
			} else if (entry.isFile()) {
				if (childDepth <= maxDepth && onFile(full)) return true;
			}
		}
		return false;
	};
	return visit(root, 0);
}

/** 按 `<name>.js` → `lazy-<name>.js` → `*-<name>.js` 的顺序在搜索目录里找第一个命中。 */
function findByName(name, searchDirs) {
	const patterns = [name + ".js", "lazy-" + name + ".js"];
	for (const pattern of patterns) {
		for (const dir of searchDirs) {
			let hit = "";
			walkFiles(dir, (file) => {
				if (path.basename(file) === pattern) {
					hit = file;
					return true;
				}
				return false;
			});
			if (hit) return hit;
		}
	}
	const suffix = "-" + name + ".js";
	for (const dir of searchDirs) {
		let hit = "";
		walkFiles(dir, (file) => {
			if (path.basename(file).endsWith(suffix)) {
				hit = file;
				return true;
			}
			return false;
		});
		if (hit) return hit;
	}
	return "";
}

function parseArgs(argv) {
	let lazyArg = "";
	let skipBuild = false;
	let listOnly = false;
	let serial = process.env.ANDROID_SERIAL || "";
	let waitTimeout = 90;
	const searchDirs = [
		path.join(CA_DIR, "build/split"),
		path.join(CA_DIR, "build/dist"),
		path.join(CA_DIR, "build/outputs"),
		path.join(CA_DIR, "build/ca-kotlin/js/packages"),
	];

	let index = 0;
	while (index < argv.length) {
		const arg = argv[index];
		if (arg === "-h" || arg === "--help") {
			usage();
			return { help: true };
		}
		if (arg === "--no-build") {
			skipBuild = true;
			index += 1;
			continue;
		}
		if (arg === "--list") {
			listOnly = true;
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
		if (arg === "--search-dir") {
			if (index + 1 >= argv.length) die("--search-dir 缺少参数");
			searchDirs.push(argv[index + 1]);
			index += 2;
			continue;
		}
		if (arg === "--") {
			index += 1;
			break;
		}
		if (arg.startsWith("-")) die(`未知选项: ${arg}（--help 查看用法）`);
		if (lazyArg) die(`只接受一个 lazy 参数（已有: ${lazyArg}）`);
		lazyArg = arg;
		index += 1;
	}
	const extraArgs = argv.slice(index);
	if (extraArgs.length) die(`多余的参数: ${extraArgs.join(" ")}`);
	if (!/^[0-9]+$/.test(String(waitTimeout))) die(`--timeout 需要整数秒: ${waitTimeout}`);
	const timeoutSeconds = Number(waitTimeout);
	if (timeoutSeconds < 10) die("--timeout 最小 10 秒");

	return { help: false, lazyArg, skipBuild, listOnly, serial, waitTimeout: timeoutSeconds, searchDirs };
}

function listCandidates(arg, searchDirs) {
	let filter = "";
	if (arg) filter = normalizeName(arg);

	console.log("搜索目录:");
	for (const dir of searchDirs) console.log(`  ${dir}`);
	console.log();

	const seen = new Set();
	const rows = [];
	for (const dir of searchDirs) {
		walkFiles(dir, (file) => {
			const resolved = realpathOrNull(file) || file;
			if (seen.has(resolved)) return false;
			seen.add(resolved);
			const base = path.basename(resolved);
			// 与迁移前的 `find … -name '*.js'` 一致：只要 .js 文件
			if (!base.endsWith(".js")) return false;
			if (base === "kotlin-kotlin-stdlib.js") return false;
			if (base === "kotlin_org_jetbrains_kotlin_kotlin_dom_api_compat.js") return false;
			if (base === "webpack.config.js") return false;
			if (base === "ca-kotlin.js") return false;
			if (filter && !base.includes(filter)) return false;
			rows.push(resolved);
			return false;
		});
	}

	if (!rows.length) {
		console.log(`没有找到候选 lazy chunk${filter ? `（过滤词: ${filter}）` : ""}。`);
		console.log("直接传 .js 路径也可以，例如:");
		console.log(`  ${SELF} /tmp/lazy-idlist/build/js/packages/lazy-idlist/kotlin/lazy-idlist.js`);
		return;
	}

	rows.sort();
	console.log(`${"SIZE".padEnd(6)}  PATH`);
	for (const file of rows) {
		let size = "?";
		try {
			size = humanSize(fs.statSync(file).size);
		} catch (error) {
			size = "?";
		}
		console.log(`${size.padEnd(6)}  ${file}`);
	}

	console.log();
	console.log(`用法: ${SELF} <上面的路径或名字> [--no-build]`);
}

/** 解析 lazy 参数；找不到时按迁移前的语义直接返回 exit 1（不打印 [FAIL]）。 */
function resolveLazy(arg, searchDirs) {
	let explicit = "";
	if (isFile(arg)) explicit = arg;
	else if (isFile(path.join(CA_DIR, arg))) explicit = path.join(CA_DIR, arg);

	if (explicit) {
		if (!explicit.endsWith(".js")) die(`lazy chunk 必须是 .js 文件: ${explicit}`);
		const absolute = path.resolve(explicit);
		const dirReal = realpathOrNull(path.dirname(absolute));
		return {
			name: normalizeName(absolute),
			src: path.join(dirReal || path.dirname(absolute), path.basename(absolute)),
		};
	}

	const name = normalizeName(arg);
	const found = findByName(name, searchDirs);
	if (!found) {
		console.error(`在下面这些目录里没找到 '${name}' 对应的 lazy chunk:`);
		for (const dir of searchDirs) console.error(`  ${dir}`);
		console.error("");
		console.error("可以直接传 .js 路径，或用 --search-dir 指定目录，例如:");
		console.error(`  ${SELF} /tmp/lazy-idlist/build/js/packages/lazy-idlist/kotlin/lazy-idlist.js`);
		return null;
	}
	return { name, src: found };
}

function resolveEnvironment() {
	let cadroidDir = process.env.CADROID_DIR || "";
	const generated = path.join(CA_DIR, "build/generated/shellConfig.json");
	if (!cadroidDir && isFile(generated)) {
		try {
			const config = JSON.parse(fs.readFileSync(generated, "utf8"));
			if (config && config.shellPath) cadroidDir = String(config.shellPath);
		} catch (error) {
			cadroidDir = "";
		}
	}
	if (!cadroidDir) cadroidDir = path.join(path.dirname(CA_DIR), "cadroid");
	if (!isFile(path.join(cadroidDir, "app/src/main/AndroidManifest.xml"))) {
		die(`cadroid 目录不像 cadroid 工程: ${cadroidDir}（用 CADROID_DIR 指定）`);
	}

	const { javaHome, androidHome } = defaultEnv();
	const javaBinary = path.join(javaHome, "bin", javaExecutableName());
	if (!isExecutable(javaBinary)) die(`JAVA_HOME 不对，找不到 ${javaBinary}`);
	const buildTools = path.join(androidHome, "build-tools");
	if (!isDir(buildTools)) die(`ANDROID_HOME 不对，找不到 ${buildTools}`);

	const adb = resolveAdbStrict(androidHome, process.env.ADB || "");
	return {
		cadroidDir,
		assetsDir: path.join(cadroidDir, "app/src/debug/assets"),
		apk: path.join(CA_DIR, APK_REL),
		javaHome,
		androidHome,
		adb,
		buildEnv: Object.assign({}, process.env, { JAVA_HOME: javaHome, ANDROID_HOME: androidHome }),
	};
}

function resolveDevice(adb, requestedSerial) {
	const result = adbMerged(adb, ["devices"]);
	if (result.status !== 0) {
		const output = result.output || "";
		process.stderr.write(output.endsWith("\n") ? output : output + "\n");
		dieNoDevice(`adb devices 执行失败（${adb}）。设备可能离线，或 adb server 没起来。`);
	}
	const { ready, others } = parseAdbDevicesTab(result.output);

	if (requestedSerial) {
		if (!ready.includes(requestedSerial)) {
			console.error("当前 adb 设备:");
			for (const serial of ready) console.error(`  可用: ${serial}`);
			for (const entry of others) console.error(`  不可用: ${entry}`);
			if (!ready.length && !others.length) console.error("  （一台都没有）");
			dieNoDevice(`指定设备 ${requestedSerial} 不在线（状态不是 device）。`);
		}
		return requestedSerial;
	}

	if (ready.length === 0) {
		console.error("当前 adb 设备:");
		for (const entry of others) console.error(`  不可用: ${entry}`);
		console.error("提示: USB 调试是否打开、无线调试的 adb connect 是否还连着；");
		console.error(`      也可以先跑 '${adb} devices -l' 看看，再确认设备解锁并授权本机。`);
		dieNoDevice("没有可用设备。");
	}
	if (ready.length === 1) return ready[0];
	for (const serial of ready) console.error(`  可用: ${serial}`);
	dieNoDevice("检测到多台设备，用 --serial <序列号> 指定。");
}

function injectAssets(assetsDir, src, lazyAsset) {
	ensureDir(path.join(assetsDir, "split"));
	const dest = path.join(assetsDir, lazyAsset);
	const srcReal = realpathOrNull(src);
	const destReal = realpathOrNull(dest);
	// 源和目的一致时（比如直接传已注入的文件再 --no-build 复测）跳过复制
	if (!srcReal || !destReal || srcReal !== destReal) fs.copyFileSync(src, dest);
	const manifestPath = path.join(assetsDir, "script.manifest.json");
	fs.writeFileSync(
		manifestPath,
		JSON.stringify({ core: "script.cjs", stdlib: "script-stdlib.js", lazy: [lazyAsset] }) + "\n",
	);
	ok(`已注入 ${lazyAsset}（${humanSize(fs.statSync(src).size)}）`);
	ok(`manifest: ${manifestPath} → ${lazyAsset}`);
}

function runBuild(options) {
	if (options.skipBuild) {
		warn("跳过构建（--no-build），将直接用现有 APK");
		return;
	}
	info(`构建 debug APK（shellBuildDebug），日志: ${options.buildLog}`);
	const { code } = runShellBuildDebug({ caDir: CA_DIR, env: options.buildEnv, logFile: options.buildLog });
	if (code !== 0) {
		console.error("");
		die(`构建失败（exit=${code}），完整日志: ${options.buildLog}`);
	}
	ok(`构建完成: ${options.apk}`);
}

function verifyApk(options) {
	const { apk, lazyAsset } = options;
	if (!isFile(apk)) die(`APK 不存在: ${apk}（去掉 --no-build 重新构建）`);

	let entries;
	try {
		entries = new Set(listZipEntries(apk));
	} catch (error) {
		die(`APK 不是有效的 zip: ${apk}（${error.message}）`);
	}
	let manifest = "";
	try {
		manifest = readZipTextEntry(apk, "assets/script.manifest.json") || "";
	} catch (error) {
		die(`读取 APK 里的 manifest 失败: ${error.message}`);
	}
	if (!manifest) {
		die("APK 里没有 assets/script.manifest.json，打包可能没把 debug 覆盖层带上（重跑构建，别用 --no-build）");
	}
	if (!manifest.includes(`"${lazyAsset}"`)) {
		console.error("APK 里的 manifest 是:");
		process.stderr.write(indentLines(manifest) + "\n");
		die(`APK 的 manifest 里没有 "${lazyAsset}"：debug 覆盖层没进包。请重跑构建（去掉 --no-build）。`);
	}
	if (!entries.has(`assets/${lazyAsset}`)) {
		die(`APK 里缺少 assets/${lazyAsset}。请重跑构建（去掉 --no-build）。`);
	}
	ok(`APK 已包含 assets/${lazyAsset}`);
}

function installApk(adb, serial, apk) {
	info(`安装 APK: ${apk}`);
	const result = adbMerged(adb, ["-s", serial, "install", "-r", "-d", apk], { timeoutMs: 300000 });
	const output = result.output || "";
	const code = result.timedOut ? 124 : result.status === null ? 127 : result.status;
	if (code !== 0 || !output.includes("Success")) {
		process.stderr.write(output.endsWith("\n") ? output : output + "\n");
		dieDevice(`安装失败（exit=${code}）。检查设备在线状态、存储空间、签名冲突。`);
	}
	ok("安装完成");
}

function launchApp(options) {
	const { adb, serial } = options;
	adbQuiet(adb, ["-s", serial, "shell", "am", "force-stop", PKG]);
	// 清 logcat，避免旧日志里的同名 chunk 造成误判；记录设备时间，后面只认这之后的日志
	if (!adbQuiet(adb, ["-s", serial, "logcat", "-c"])) {
		warn("logcat -c 失败（可能无日志权限），将按启动时间过滤旧日志");
	}
	const epoch = adbStdout(adb, ["-s", serial, "shell", "date", "+%s"]);
	let logStartEpoch = Number.parseInt(String(epoch.stdout || "").replace(/\r/g, "").trim(), 10);
	if (!Number.isFinite(logStartEpoch)) logStartEpoch = currentEpochSeconds();
	info(`冷启动 ${PKG}/${ACTIVITY_CLASS}（日志起点 ${logStartEpoch}）`);
	const logStream = startLogcatStream({ adb, serial, logFile: options.logcatLog });

	const result = adbMerged(adb, [
		"-s", serial, "shell", "am", "start", "-W",
		"-a", "android.intent.action.MAIN",
		"-c", "android.intent.category.LAUNCHER",
		"-n", `${PKG}/${ACTIVITY_CLASS}`,
	], { timeoutMs: 60000 });
	const output = result.output || "";
	if (output) process.stdout.write(indentLines(output) + "\n");
	const code = result.timedOut ? 124 : result.status === null ? 127 : result.status;
	if (code !== 0) { logStream.stop(); dieDevice(`am start 失败（exit=${code}）`); }
	const errorLines = splitLines(output).filter((line) => /^\s*(Error|Exception)/i.test(line));
	if (errorLines.length) {
		logStream.stop();
		process.stderr.write(headLines(errorLines.join("\n"), 3) + "\n");
		dieDevice("启动 Activity 失败（见上方），包可能没装上或 Activity 改名了。");
	}
	return { logStartEpoch, stream: logStream };
}

function waitForLazy(options) {
	const { logcatLog, lazyAsset, stream } = options;
	let status = "timeout";
	for (let elapsed = 0; elapsed < options.waitTimeout; elapsed += 2) {
		sleepSync(2000);
		const text = readTextOrEmpty(logcatLog);
		if (text.includes(`lazy chunk failed: ${lazyAsset}`)) {
			status = "failed";
			break;
		}
		if (text.includes(`lazy chunk loaded: ${lazyAsset}`)) {
			status = "loaded";
			break;
		}
	}
	if (stream) stream.stop();
	return status;
}

function report(options, status) {
	const { logcatLog, lazyAsset, waitTimeout } = options;
	console.log();
	console.log(`=== 关键日志（完整日志: ${logcatLog}）===`);
	const logText = readTextOrEmpty(logcatLog);
	const keyPattern = /script manifest|shared stdlib|Script Compiled|lazy chunk|脚本执行|脚本引擎|FATAL EXCEPTION|AndroidRuntime|E\/Script|W\/Script/;
	if (isFile(logcatLog)) {
		const matched = grepTail(logText, keyPattern, 40);
		console.log(matched.matched ? matched.text : "（没有匹配到关键行）");
	} else {
		console.log("（没有日志文件）");
	}

	if (isFile(logcatLog) && logText.includes("FATAL EXCEPTION")) {
		const crash = headLines(grepAfter(logText, "FATAL EXCEPTION", 25), 60);
		if (crash.includes("com.xero.ca")) {
			console.log();
			console.log("=== 崩溃片段 ===");
			console.log(crash);
			dieDevice("应用启动过程中崩溃，lazy chunk 没跑起来。");
		} else {
			warn("日志里有其他进程的 FATAL EXCEPTION，已忽略");
		}
	}

	if (status === "loaded") {
		console.log();
		ok(`lazy chunk loaded: ${lazyAsset}`);
		ok(`日志: ${logcatLog}`);
		return 0;
	}
	if (status === "failed") {
		console.log();
		console.log("=== lazy chunk 失败细节 ===");
		console.log(headLines(grepAfter(logText, `lazy chunk failed: ${lazyAsset}`, 10), 30));
		dieDevice(`lazy chunk failed: ${lazyAsset}（看上面的异常栈）`);
	}
	console.log();
	warn(`等待 ${waitTimeout}s 仍未看到 'lazy chunk loaded: ${lazyAsset}'`);
	console.log("可能原因: 主脚本还在编译（先看有没有 'Script Compiled'）、manifest 没生效、");
	console.log("          设备掉线/太慢，或应用根本没走到 onModulesReady。");
	dieDevice(`超时，未确认 lazy chunk 加载。日志: ${logcatLog}`);
}

function main() {
	const options = parseArgs(process.argv.slice(2));
	if (options.help) return 0;

	if (options.listOnly) {
		listCandidates(options.lazyArg, options.searchDirs);
		return 0;
	}
	if (!options.lazyArg) {
		usage(true);
		die("缺少 lazy 参数");
	}

	const env = resolveEnvironment();
	const resolved = resolveLazy(options.lazyArg, options.searchDirs);
	if (!resolved) return 1;
	validateName(resolved.name);
	const lazyName = resolved.name;
	const lazyAsset = `split/${lazyName}.js`;
	const src = resolved.src;

	const selected = resolveDevice(env.adb, options.serial);

	const runStamp = stampNow();
	const logDir = process.env.LOG_DIR || path.join(CA_DIR, "build/logs");
	const buildLog = path.join(logDir, `device-lazy-build-${runStamp}.log`);
	const logcatLog = path.join(logDir, `device-lazy-${lazyName}-${runStamp}.log`);
	ensureDir(logDir);

	console.log();
	info(`CA:      ${CA_DIR}`);
	info(`cadroid: ${env.cadroidDir}`);
	info(`设备:    ${selected}`);
	info(`lazy:    ${src}`);
	info(`资源:    ${env.assetsDir}/${lazyAsset}`);
	console.log();

	injectAssets(env.assetsDir, src, lazyAsset);
	runBuild({ skipBuild: options.skipBuild, buildEnv: env.buildEnv, buildLog, apk: env.apk });
	verifyApk({ apk: env.apk, lazyAsset });
	installApk(env.adb, selected, env.apk);
	const launch = launchApp({ adb: env.adb, serial: selected, logcatLog });
	const { logStartEpoch, stream: logStream } = launch;
	info(`等待 lazy chunk 日志（最多 ${options.waitTimeout}s）...`);
	const status = waitForLazy({
		adb: env.adb,
		serial: selected,
		logcatLog,
		logStartEpoch,
		lazyAsset,
		stream: logStream,
		waitTimeout: options.waitTimeout,
	});
	return report({ logcatLog, lazyAsset, waitTimeout: options.waitTimeout }, status);
}

runCli(main);
