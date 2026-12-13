/**
 * device-lazy-*.mjs 共用的 Node 助手。
 *
 * 这些脚本原先写成 POSIX sh，依赖 adb / unzip / grep / awk / sed / timeout / du /
 * find / date 等外部命令；现在统一用 Node 内置能力实现，只为跨平台（Linux / macOS /
 * Windows）行为一致：
 *   - adb            → child_process.spawnSync（参数数组，不经过 shell）
 *   - unzip -p/-Z1   → fs 读 zip 中央目录 + zlib.inflateRawSync
 *   - grep/awk/sed   → 内存里的行过滤
 *   - timeout        → spawnSync 的 timeout 选项
 *   - du -h/date     → 本文件的小工具
 *
 * 约定：所有失败都抛 CliError，由各脚本的 runCli 统一打印 "[FAIL] …" 并设置退出码；
 * 1 = 本地问题，2 = 无设备，3 = 设备侧失败（与迁移前的退出码语义一致）。
 */
import { spawn, spawnSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import zlib from "node:zlib";

/** 与迁移前脚本里的默认值保持一致（可用同名环境变量覆盖）。 */
export const DEFAULT_JAVA_HOME = "/usr/lib/jvm/java-25-openjdk-amd64";
export const DEFAULT_ANDROID_HOME = "/home/forest/Android/Sdk";

/** adb / 构建的输出上限：Gradle 日志可能很大，留足余量。 */
const MAX_CAPTURE_BYTES = 256 * 1024 * 1024;

/** 本地问题 / 参数错误。 */
export class CliError extends Error {
	constructor(message, exitCode = 1) {
		super(message);
		this.name = "CliError";
		this.exitCode = exitCode;
	}
}

// ---------- 输出与退出码 ----------

export function info(message) {
	console.log(`[INFO] ${message}`);
}

export function ok(message) {
	console.log(`[ OK ] ${message}`);
}

export function warn(message) {
	console.warn(`[WARN] ${message}`);
}

/** 本地问题（参数、文件、构建、APK 校验），退出码 1。 */
export function die(message) {
	throw new CliError(message, 1);
}

/** 没有可用 adb 设备，退出码 2。 */
export function dieNoDevice(message) {
	throw new CliError(message, 2);
}

/** 设备侧失败（安装、启动、超时、chunk 失败、崩溃），退出码 3。 */
export function dieDevice(message) {
	throw new CliError(message, 3);
}

function formatError(error) {
	if (error instanceof CliError) return error.message;
	if (error && error.stack) return error.stack;
	return String(error);
}

/**
 * 统一的 CLI 包装：main() 返回退出码，抛 CliError 时打印 [FAIL] 并用它的退出码。
 * hooks.finally 在设置 process.exitCode 之前调用（probe 用它在任何失败后清理覆盖层）。
 */
export function runCli(main, hooks = {}) {
	let exitCode = 0;
	try {
		const code = main();
		exitCode = typeof code === "number" ? code : 0;
	} catch (error) {
		if (error instanceof CliError) {
			console.error(`[FAIL] ${error.message}`);
			exitCode = error.exitCode;
		} else {
			console.error(`[FAIL] ${formatError(error)}`);
			exitCode = 1;
		}
	}
	if (typeof hooks.finally === "function") {
		try {
			hooks.finally(exitCode);
		} catch (error) {
			warn(`收尾失败: ${formatError(error)}`);
		}
	}
	process.exitCode = exitCode;
	return exitCode;
}

// ---------- 环境与可执行文件 ----------

/** 与 `${VAR:-默认值}` 一致：未设置或空字符串都算未设置。 */
export function defaultEnv() {
	if (!process.env.JAVA_HOME) process.env.JAVA_HOME = DEFAULT_JAVA_HOME;
	if (!process.env.ANDROID_HOME) process.env.ANDROID_HOME = DEFAULT_ANDROID_HOME;
	return { javaHome: process.env.JAVA_HOME, androidHome: process.env.ANDROID_HOME };
}

export function isFile(target) {
	try {
		return fs.statSync(target).isFile();
	} catch (error) {
		return false;
	}
}

export function isDir(target) {
	try {
		return fs.statSync(target).isDirectory();
	} catch (error) {
		return false;
	}
}

export function pathExists(target) {
	try {
		fs.statSync(target);
		return true;
	} catch (error) {
		return false;
	}
}

export function realpathOrNull(target) {
	try {
		return fs.realpathSync(target);
	} catch (error) {
		return null;
	}
}

export function isExecutable(target) {
	try {
		if (!target) return false;
		const stat = fs.statSync(target);
		if (!stat.isFile()) return false;
		if (process.platform === "win32") return true;
		fs.accessSync(target, fs.constants.X_OK);
		return true;
	} catch (error) {
		return false;
	}
}

export const ADB_BASENAME = process.platform === "win32" ? "adb.exe" : "adb";

export function javaExecutableName() {
	return process.platform === "win32" ? "java.exe" : "java";
}

/** 等价于 `command -v <name>`（Windows 下按 PATHEXT 补 .exe/.bat/.cmd）。 */
export function whichOnPath(name) {
	if (!name) return "";
	if (name.includes("/") || name.includes("\\")) {
		return isExecutable(name) ? path.resolve(name) : "";
	}
	const dirs = (process.env.PATH || "").split(path.delimiter).filter(Boolean);
	const exts = process.platform === "win32"
		? (process.env.PATHEXT || ".EXE;.BAT;.CMD;.COM").split(";").filter(Boolean)
		: [""];
	for (const dir of dirs) {
		for (const ext of exts) {
			const candidate = path.join(dir, name + ext);
			if (isExecutable(candidate)) return candidate;
		}
	}
	return "";
}

/**
 * device-lazy-test 的语义：ADB 显式给出时必须是可执行文件（或能在 PATH 里找到），
 * 否则回退到 $ANDROID_HOME/platform-tools/adb，再回退到 PATH 里的 adb。
 */
export function resolveAdbStrict(androidHome, adbEnv) {
	if (adbEnv) {
		if (isExecutable(adbEnv)) return adbEnv;
		const found = whichOnPath(adbEnv);
		if (found) return found;
		die(`ADB 不可执行: ${adbEnv}`);
	}
	const sdkAdb = path.join(androidHome, "platform-tools", ADB_BASENAME);
	if (isExecutable(sdkAdb)) return sdkAdb;
	const found = whichOnPath("adb");
	if (found) return found;
	die(`找不到 adb（检查 ${path.join(androidHome, "platform-tools")}）`);
}

/**
 * device-lazy-suite/probe 的语义：ADB 或 SDK 路径取一个，不可执行就退回 PATH；
 * 仍然找不到才报错（与迁移前 `[[ -x "$ADB" ]] || command -v adb` 一致）。
 */
export function resolveAdbLenient(androidHome, adbEnv) {
	let adb = adbEnv || path.join(androidHome, "platform-tools", ADB_BASENAME);
	if (!isExecutable(adb)) adb = whichOnPath("adb");
	if (!adb) die("找不到 adb（设 ANDROID_HOME 或 ADB）");
	return adb;
}

// ---------- 进程执行 ----------

/**
 * spawnSync 包装：默认 utf8 文本；encoding=null 时返回 Buffer（截图用）。
 * 超时不会被当成异常，调用方看 timedOut / status 决定语义。
 */
export function runProcess(command, args, options = {}) {
	const { cwd, env, timeoutMs, encoding = "utf8" } = options;
	const result = spawnSync(command, args, {
		cwd,
		env: env || process.env,
		timeout: timeoutMs,
		encoding,
		maxBuffer: MAX_CAPTURE_BYTES,
		windowsHide: true,
	});
	const timedOut = !!(result.error && (result.error.code === "ETIMEDOUT" || result.signal === "SIGTERM"));
	return {
		status: typeof result.status === "number" ? result.status : null,
		stdout: result.stdout,
		stderr: result.stderr,
		error: result.error,
		signal: result.signal,
		timedOut,
	};
}

/**
 * 运行 `node ./tools/main.mjs shellBuildDebug`（cwd = CA 仓库）。
 * 输出先写日志文件（对应迁移前的 `| tee`），echo 为真时同时打印。
 * 返回 { code, result }：超时按 124、spawn 失败按 127，与 shell 的退出码习惯一致。
 */
export function runShellBuildDebug(options) {
	const { caDir, env, logFile, echo = true } = options;
	const result = runProcess(process.execPath, ["./tools/main.mjs", "shellBuildDebug"], {
		cwd: caDir,
		env,
	});
	const stdout = typeof result.stdout === "string" ? result.stdout : "";
	const stderr = typeof result.stderr === "string" ? result.stderr : "";
	const combined = stdout + stderr;
	if (logFile) {
		try {
			fs.writeFileSync(logFile, combined);
		} catch (error) {
			warn(`写构建日志失败: ${logFile}（${error.message}）`);
		}
	}
	if (echo) process.stdout.write(combined);
	const code = result.timedOut ? 124 : result.status === null ? 127 : result.status;
	return { code, result };
}

/** adb 调用的合并输出，等价于 shell 里的 `adb … 2>&1`。 */
export function adbMerged(adb, args, options = {}) {
	const result = runProcess(adb, args, options);
	const stdout = typeof result.stdout === "string" ? result.stdout : "";
	const stderr = typeof result.stderr === "string" ? result.stderr : "";
	return Object.assign(result, { output: stdout + stderr });
}

/** adb 调用只取 stdout（stderr 丢掉），等价于 `adb … 2>/dev/null`。 */
export function adbStdout(adb, args, options = {}) {
	const result = runProcess(adb, args, options);
	const stdout = typeof result.stdout === "string" ? result.stdout : "";
	return Object.assign(result, { output: stdout });
}

/** 不需要输出/返回码的 adb 调用，等价于 `adb … >/dev/null 2>&1 || true`。 */
export function adbQuiet(adb, args, options = {}) {
	const result = runProcess(adb, args, Object.assign({}, options, { encoding: "utf8" }));
	return result.status === 0;
}

// ---------- 设备列表 ----------

/**
 * 解析 `adb devices`：迁移前 test 用 tab 切分，只把 state 以 device 开头的算在线。
 * 返回 { ready: ["序列号"], others: ["序列号 (offline)"] }。
 */
export function parseAdbDevicesTab(output) {
	const ready = [];
	const others = [];
	const lines = String(output || "").split(/\r?\n/);
	for (let i = 1; i < lines.length; i++) {
		const line = lines[i];
		const tab = line.indexOf("\t");
		if (tab < 0) continue;
		const serial = line.slice(0, tab);
		const state = line.slice(tab + 1);
		if (!serial) continue;
		if (state.startsWith("device")) ready.push(serial);
		else others.push(`${serial} (${state})`);
	}
	return { ready, others };
}

/**
 * 解析 `adb devices`：迁移前 suite/probe 用 `awk 'NR>1 && $2=="device"'`，
 * 这里按空白切分、第二列等于 device。返回在线序列号数组。
 */
export function parseAdbDeviceSerials(output) {
	const serials = [];
	const lines = String(output || "").split(/\r?\n/);
	for (let i = 1; i < lines.length; i++) {
		const fields = lines[i].trim().split(/\s+/);
		if (fields.length >= 2 && fields[1] === "device" && fields[0]) serials.push(fields[0]);
	}
	return serials;
}

// ---------- 文件 / 时间 / 大小 ----------

export function ensureDir(dir) {
	fs.mkdirSync(dir, { recursive: true });
}

export function readTextOrEmpty(file) {
	try {
		return fs.readFileSync(file, "utf8");
	} catch (error) {
		return "";
	}
}

/** 与 `date +%Y%m%d-%H%M%S` 一致（本地时区）。 */
export function stampNow(date = new Date()) {
	const pad = (value) => String(value).padStart(2, "0");
	return `${date.getFullYear()}${pad(date.getMonth() + 1)}${pad(date.getDate())}` +
		`-${pad(date.getHours())}${pad(date.getMinutes())}${pad(date.getSeconds())}`;
}

/** 与 `date +%s` 同义：当前 epoch 秒。 */
export function currentEpochSeconds() {
	return Math.floor(Date.now() / 1000);
}

/** 同步 sleep（毫秒）：不依赖 `sleep` 命令，也不需要 async。 */
export function sleepSync(milliseconds) {
	const buffer = new Int32Array(new SharedArrayBuffer(4));
	Atomics.wait(buffer, 0, 0, milliseconds);
}

/** du -h 风格的近似值（按 1024 进制，最大一位小数）。 */
export function humanSize(bytes) {
	if (!Number.isFinite(bytes) || bytes < 0) return "?";
	if (bytes < 1024) return String(bytes);
	const units = ["K", "M", "G", "T"];
	let value = bytes / 1024;
	let index = 0;
	while (value >= 1024 && index < units.length - 1) {
		value /= 1024;
		index += 1;
	}
	const text = value < 10 ? value.toFixed(1) : String(Math.round(value));
	return text + units[index];
}

export function formatDate(date) {
	const pad = (value) => String(value).padStart(2, "0");
	return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ` +
		`${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}

const MODE_CHARS = ["---", "--x", "-w-", "-wx", "r--", "r-x", "rw-", "rwx"];

function modeString(mode) {
	let text = "";
	const blocks = [(mode >> 6) & 7, (mode >> 3) & 7, mode & 7];
	for (const block of blocks) text += MODE_CHARS[block];
	return text;
}

/** 近似 `ls -la` 的一行（类型/权限、大小、修改时间、路径）。 */
export function lsLine(file) {
	const stat = fs.statSync(file);
	const type = stat.isDirectory() ? "d" : "-";
	return `${type}${modeString(stat.mode)} ${String(stat.size).padStart(10)}  ` +
		`${formatDate(stat.mtime)}  ${file}`;
}

// ---------- 文本行过滤（grep / awk / sed 的替代） ----------

export function splitLines(text) {
	return String(text || "").split("\n");
}

export function indentLines(text, prefix = "  ") {
	return splitLines(text).map((line) => prefix + line).join("\n");
}

export function linesContain(text, needle) {
	return splitLines(text).some((line) => line.includes(needle));
}

export function countLinesContaining(text, needle) {
	return splitLines(text).filter((line) => line.includes(needle)).length;
}

/** grep -F：返回最后一条包含 needle 的行（没有则空串）。 */
export function lastLineContaining(text, needle) {
	const matches = splitLines(text).filter((line) => line.includes(needle));
	return matches.length ? matches[matches.length - 1] : "";
}

/** grep -E + tail：返回最后 tailCount 条匹配行；没有任何匹配时 matched=false。 */
export function grepTail(text, regex, tailCount) {
	const matches = splitLines(text).filter((line) => regex.test(line));
	if (!matches.length) return { matched: false, text: "" };
	return { matched: true, text: matches.slice(-tailCount).join("\n") };
}

/**
 * grep -A <after>：包含 needle 的行及其后 after 行；多段之间插 "--" 分隔。
 * 迁移前用 `grep -A 25 … | head -60`，这里由调用方再截断。
 */
export function grepAfter(text, needle, after) {
	const lines = splitLines(text);
	const output = [];
	let lastPrinted = -2;
	for (let index = 0; index < lines.length; index++) {
		if (!lines[index].includes(needle)) continue;
		const from = index;
		const to = Math.min(lines.length - 1, index + after);
		if (output.length && from > lastPrinted + 1) output.push("--");
		for (let cursor = from; cursor <= to; cursor++) {
			if (cursor <= lastPrinted) continue;
			output.push(lines[cursor]);
			lastPrinted = cursor;
		}
	}
	return output.join("\n");
}

export function headLines(text, count) {
	return splitLines(text).slice(0, count).join("\n");
}

// ---------- logcat stream ----------

/**
 * 启动常驻 `adb logcat -v brief`，stdout/stderr 直接写文件。
 * 用 fd 重定向而不是 JS pipe：脚本主体是同步轮询，不会阻塞子进程写盘。
 * 返回 { stop() }，必须在所有退出路径调用。
 */
export function startLogcatStream({ adb, serial, logFile }) {
	fs.writeFileSync(logFile, "");
	const fd = fs.openSync(logFile, "a");
	let child;
	try {
		child = spawn(adb, ["-s", serial, "logcat", "-v", "brief"], {
			stdio: ["ignore", fd, fd],
			windowsHide: true,
		});
	} finally {
		fs.closeSync(fd);
	}
	return {
		child,
		stop() {
			try { child.kill("SIGTERM"); } catch (_) { }
		},
	};
}

// ---------- logcat ----------

/**
 * `adb logcat -d -v epoch` → 只保留 LOG_START_EPOCH（-5s 容差）之后的行，写回日志文件。
 *
 * 参数 startEpoch：设备启动前记录的 epoch 秒；为 null/非法时不做时间过滤（保底）。
 * 返回本次保留下来的文本（没抓到任何内容时返回空串，且不改动原日志文件），
 * 与迁移前「tmp2 非空才覆盖 LOG」的行为一致。
 */
export function refreshLogcatSinceStart(options) {
	const { adb, serial, logFile, startEpoch, timeoutMs = 20000 } = options;
	const result = runProcess(adb, ["-s", serial, "logcat", "-d", "-v", "epoch"], {
		timeoutMs,
		encoding: "utf8",
	});
	// 超时被杀时 stdout 仍可能带部分内容，和 `timeout 20 adb … > tmp || true` 一致
	const raw = typeof result.stdout === "string" ? result.stdout : "";
	const floor = Number.isFinite(startEpoch) ? startEpoch - 5 : 0;
	const kept = [];
	for (const line of raw.split(/\r?\n/)) {
		if (!line) continue;
		const fields = line.trim().split(/\s+/);
		if (fields.length < 2) continue;
		const parsed = Number.parseFloat(fields[0]);
		const timestamp = Number.isFinite(parsed) ? parsed : 0;
		if (timestamp >= floor) kept.push(line);
	}
	if (!kept.length) return "";
	const text = kept.join("\n") + "\n";
	try {
		fs.writeFileSync(logFile, text);
	} catch (error) {
		warn(`写 logcat 日志失败: ${logFile}（${error.message}）`);
	}
	return text;
}

// ---------- zip（unzip -p / unzip -Z1 的替代） ----------

const ZIP_EOCD_SIGNATURE = 0x06054b50;
const ZIP_CENTRAL_SIGNATURE = 0x02014b50;
const ZIP_LOCAL_SIGNATURE = 0x04034b50;
const ZIP64_MARKER = 0xffffffff;

function findEndOfCentralDirectory(buffer) {
	const minOffset = Math.max(0, buffer.length - 65557 - 22);
	for (let offset = buffer.length - 22; offset >= minOffset; offset--) {
		if (buffer.readUInt32LE(offset) === ZIP_EOCD_SIGNATURE) return offset;
	}
	throw new Error("不是有效的 zip（找不到 EOCD 记录）");
}

/**
 * 读取 zip 的中央目录（APK 只是普通 zip，这里不需要外部 unzip）。
 * 返回 { buffer, entries: Map<name, {method, compressedSize, uncompressedSize, localOffset}> }。
 */
export function readZipDirectory(file) {
	const buffer = fs.readFileSync(file);
	const eocd = findEndOfCentralDirectory(buffer);
	const count = buffer.readUInt16LE(eocd + 10);
	const directorySize = buffer.readUInt32LE(eocd + 12);
	const directoryOffset = buffer.readUInt32LE(eocd + 16);
	if (count === 0xffff || directoryOffset === ZIP64_MARKER || directorySize === ZIP64_MARKER) {
		throw new Error("不支持 zip64 格式的 APK");
	}
	const entries = new Map();
	let cursor = directoryOffset;
	for (let index = 0; index < count; index++) {
		if (buffer.readUInt32LE(cursor) !== ZIP_CENTRAL_SIGNATURE) {
			throw new Error("zip 中央目录损坏");
		}
		const method = buffer.readUInt16LE(cursor + 10);
		const compressedSize = buffer.readUInt32LE(cursor + 20);
		const uncompressedSize = buffer.readUInt32LE(cursor + 24);
		const nameLength = buffer.readUInt16LE(cursor + 28);
		const extraLength = buffer.readUInt16LE(cursor + 30);
		const commentLength = buffer.readUInt16LE(cursor + 32);
		const localOffset = buffer.readUInt32LE(cursor + 42);
		const name = buffer.toString("utf8", cursor + 46, cursor + 46 + nameLength);
		entries.set(name, { method, compressedSize, uncompressedSize, localOffset });
		cursor += 46 + nameLength + extraLength + commentLength;
	}
	return { buffer, entries };
}

/** 列出 zip 内的条目名（对应 `unzip -Z1`）。 */
export function listZipEntries(file) {
	const { entries } = readZipDirectory(file);
	return Array.from(entries.keys());
}

/** 读取 zip 内一个文本条目（对应 `unzip -p`）；条目不存在时返回 null。 */
export function readZipTextEntry(file, entryName) {
	const { buffer, entries } = readZipDirectory(file);
	const entry = entries.get(entryName);
	if (!entry) return null;
	if (entry.compressedSize === ZIP64_MARKER || entry.localOffset === ZIP64_MARKER) {
		throw new Error(`不支持 zip64 条目: ${entryName}`);
	}
	if (buffer.readUInt32LE(entry.localOffset) !== ZIP_LOCAL_SIGNATURE) {
		throw new Error(`zip 本地文件头损坏: ${entryName}`);
	}
	const nameLength = buffer.readUInt16LE(entry.localOffset + 26);
	const extraLength = buffer.readUInt16LE(entry.localOffset + 28);
	const dataStart = entry.localOffset + 30 + nameLength + extraLength;
	const data = buffer.subarray(dataStart, dataStart + entry.compressedSize);
	if (entry.method === 0) return data.toString("utf8");
	if (entry.method === 8) return zlib.inflateRawSync(data).toString("utf8");
	throw new Error(`不支持的 zip 压缩方法 ${entry.method}: ${entryName}`);
}
