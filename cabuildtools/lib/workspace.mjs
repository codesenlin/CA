// @ts-nocheck
/**
 * cabuildtools 的全局路径配置。
 *
 * 命令启动时先读当前目录下的 config/workspace.json；如果 ca 可用，就切到
 * 配置的 CA 根目录，这样任务里既有的 ./config、./build、./src 相对路径
 * 仍然成立，而仓库本身可以放在任意位置。
 *
 * 条目格式：
 *   { "path": "相对当前目录的路径", "status": true | false | null }
 * 没有条目、显式 null、status 为 null 都表示不存在/不可用；
 * status 为 false 表示存在但不使用。
 */
import fs from "node:fs";
import path from "node:path";

const CONFIG_FILE = path.join("config", "workspace.json");
const KEYS = ["ca", "cadroid", "caclib"];

function readJson(file) {
	return JSON.parse(fs.readFileSync(file, "utf-8"));
}

function resolveOne(key, value, base) {
	if (value === undefined || value === null) return { status: null, path: null };
	if (value === false) return { status: false, path: null };
	if (value === true) {
		return { status: true, path: key === "ca" ? base : path.join(base, key) };
	}
	if (typeof value === "string") {
		return { status: true, path: path.resolve(base, value) };
	}
	if (typeof value !== "object" || Array.isArray(value)) {
		return { status: null, path: null };
	}
	const status = value.status === undefined ? true : value.status;
	if (status === null || status === false) return { status: status, path: null };
	const rawPath = value.path === undefined || value.path === null
		? (key === "ca" ? "." : key)
		: String(value.path);
	return { status: true, path: path.resolve(base, rawPath) };
}

function existingOrNull(entry) {
	if (!entry || entry.status !== true || !entry.path) return null;
	try {
		return fs.statSync(entry.path).isDirectory() ? entry.path : null;
	} catch (e) {
		return null;
	}
}

export function load(file) {
	const base = process.cwd();
	const configFile = path.resolve(file || CONFIG_FILE);
	if (!fs.existsSync(configFile)) return null;
	const raw = readJson(configFile);
	const baseDir = path.dirname(path.dirname(configFile));
	const entries = {};
	KEYS.forEach(function (key) {
		entries[key] = resolveOne(key, raw[key], baseDir);
	});
	return { file: configFile, root: baseDir, entries: entries };
}

/**
 * 读取配置并把运行时路径写进环境变量 / 当前工作目录。
 * 必须在任务模块加载前调用。
 */
export function apply(file) {
	const config = load(file);
	if (!config) {
		delete process.env.CA_WORKSPACE_CONFIGURED;
		return null;
	}
	process.env.CA_WORKSPACE_CONFIGURED = "1";

	const ca = existingOrNull(config.entries.ca);
	if (ca && ca !== process.cwd()) process.chdir(ca);
	process.env.CA_ROOT = ca || process.cwd();

	const cadroid = existingOrNull(config.entries.cadroid);
	if (cadroid) {
		process.env.CA_CADROID = cadroid;
		delete process.env.CA_CADROID_DISABLED;
	} else if (config.entries.cadroid.status === false) {
		delete process.env.CA_CADROID;
		process.env.CA_CADROID_DISABLED = "1";
	} else {
		delete process.env.CA_CADROID;
	}

	const caclib = existingOrNull(config.entries.caclib);
	if (caclib) {
		process.env.CA_CACLIB = caclib;
	} else {
		delete process.env.CA_CACLIB;
	}
	return config;
}

export function pathOf(key) {
	const value = process.env["CA_" + key.toUpperCase()];
	return value || null;
}

export default { load, apply, pathOf };
