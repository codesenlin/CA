//noinspection JSCheckFunctionSignatures
import fs from "node:fs";
import { createRequire } from "node:module";
import path from "node:path";
const require = createRequire(import.meta.url);
import { pathToFileURL } from "node:url";
import process from "node:process";
import crypto from "node:crypto";
import loader from "./loader-ast.mjs";
import js2lib from "./js2lib.mjs";
import js2signlib from "./js2signlib.mjs";

function readJson(file) {
	return JSON.parse(fs.readFileSync(file, "utf-8"));
}

/** 读 clib 的 config：config.json 优先，兼容旧的 config.js */
function readConfig(dir) {
	const json = path.resolve(dir, "config.json");
	if (fs.existsSync(json)) return readJson(json);
	return require(path.resolve(dir, "config.js"));
}

/** 读库元数据：library.json 优先，兼容旧的 library.js */
function readLibMeta(dir) {
	const json = path.resolve(dir, "library.json");
	if (fs.existsSync(json)) return readJson(json);
	return require(path.resolve(dir, "library.js"));
}

function main() {
	const indexFile = JSON.parse(fs.readFileSync("./index.json", "utf-8"));
	const config = readConfig(".");
	let lockFile;
	try {
		lockFile = JSON.parse(fs.readFileSync("./index.lock.json", "utf-8"));
	} catch (e) {
		lockFile = { clib: {} };
	}
	const map = {};
	const index = indexFile.map(e => {
		const info = resolveLib(e, config);
		console.log("Indexing " + info.name);
		if (info.source) compileLibIfNeeded(info, config, lockFile.clib);
		fs.writeFileSync(info.updatePath, JSON.stringify(toUpdate(info, config)));
		map[info.uuid] = info.updateUrl;
		if (info.private) {
			return null;
		} else {
			return toIndex(info, config);
		}
	}).filter(e => e != null);
	writeIndex(index, config);
	writeMap(map, config);
	writeVerifyKey(config);
	writeInfo(config);
	fs.writeFileSync("./index.lock.json", JSON.stringify(lockFile));
}

/*
如何生成所需的signKey(私钥)和verifyKey(公钥)：
1) 打开openssl
2) genrsa -out 输出私钥文件.pem 密钥位数(e.g. 2048)
3) rsa -in 输出私钥文件.pem -out 输出公钥文件.pub -pubout
*/

function digestSHA1(data) {
	const digest = crypto.createHash("sha1");
	digest.update(data);
	return digest.digest("base64");
}

function resolveLib(info, config) {
	let lib;
	if (info.path) {
		lib = readLibMeta(info.path);
	} else {
		throw new Error("not supported");
	}
	if (lib.source) {
		lib.sourcePath = path.resolve(info.path, lib.source);
		lib.outputPath = path.resolve(config.outputPath, lib.id + ".lib");
		lib.outputUrl = config.outputUrl + lib.id + ".lib";
	} else if (lib.downloadUrl) {
		lib.outputUrl = lib.downloadUrl;
	}
	if (!lib.updateUrl) {
		lib.updatePath = path.resolve(config.outputPath, lib.id + ".json");
		lib.updateUrl = config.outputUrl + lib.id + ".json";
	}
	return lib;
}

/** clib 的 .json 源是纯数据文件，旧 loader 直接读原文；AST loader 只处理 JS/JSONC 模块 */
function loadClibSource(sourcePath) {
	if (/\.json$/i.test(sourcePath)) return fs.readFileSync(sourcePath, "utf-8");
	return loader.load(sourcePath);
}

function compileLibIfNeeded(info, config, lockfile) {
	let source;
	if (!lockfile[info.id] || lockfile[info.id].version !== info.version) { // 文件改变了
		console.log("Compiling " + info.name);
		source = Buffer.from(loadClibSource(info.sourcePath));
		if (config.signKey) {
			js2signlib(source, config.signKey, info.outputPath);
		} else {
			js2lib(source, info.outputPath);
		}
		lockfile[info.id] = {
			version: info.version
		};
	}
	info.sha1 = digestSHA1(fs.readFileSync(info.outputPath));
}

function toIndex(o, config) {
	return {
		"name": o.name,
		"author": o.author,
		"description": o.description,
		"uuid": o.uuid,
		"version": o.versionCode,
		"requirement": o.requirement,
		"downloadurl": o.outputUrl,
		"updateurl": o.updateUrl,
		"sha1": o.sha1
	};
}

function toUpdate(o, config) {
	return {
		"uuid": o.uuid,
		"version": o.versionCode,
		"url": o.outputUrl,
		"message": o.updateMessage,
		"source": config.outputUrl,
		"sha1": o.sha1
	};
}

function writeIndex(index, config) {
	let i, pageNo, r;
	const perPage = config.perPage;
	let indexFile;
	console.log("Wrinting Index");
	for (i = 0, pageNo = 0; i < index.length; i += perPage, pageNo++) {
		indexFile = path.resolve(config.outputPath, "index" + (pageNo > 0 ? "-" + pageNo : "") + ".json");
		r = {
			sourceId: config.sourceId,
			pageNo: pageNo,
			content: index.slice(i, i + perPage)
		};
		if (i + perPage < index.length) {
			r.nextPage = config.outputUrl + "index-" + (pageNo + 1) + ".json";
		}
		fs.writeFileSync(indexFile, JSON.stringify(r));
	}
	config.outputIndexUrl = config.outputUrl + "index.json";
	config.outputIndexPageCount = pageNo;
	config.outputIndexLibCount = index.length;
}

function writeMap(map, config) {
	const mapFile = path.resolve(config.outputPath, "map.json");
	config.outputMapUrl = config.outputUrl + "map.json";
	fs.writeFileSync(mapFile, JSON.stringify({
		sourceId: config.sourceId,
		content: map
	}));
}


function writeVerifyKey(config) {
	let data, verifyPath;
	if (config.verifyKey) {
		console.log("Wrinting Verify Key");
		data = fs.readFileSync(config.verifyKey, "utf-8").split(/\r?\n/);
		verifyPath = path.resolve(config.outputPath, "verify.key");
		fs.writeFileSync(verifyPath, Buffer.from(data.slice(1, -2).join(""), "base64"));
		config.outputVerifyKeyUrl = config.outputUrl + "verify.key";
	}
}

function writeInfo(config) {
	const infoPath = path.resolve(config.outputPath, "info.json");
	console.log("Writing Info");
	fs.writeFileSync(infoPath, JSON.stringify({
		sourceId: config.sourceId,
		map: config.outputMapUrl,
		index: config.outputIndexUrl,
		indexPages: config.outputIndexPageCount,
		indexLibs: config.outputIndexLibCount,
		pubkey: config.outputVerifyKeyUrl,
		authorities: config.outputAuthoritiesUrl,
		lastUpdate: Date.now(),
		maintainer: config.maintainer || config.outputUrl,
		details: config.details
	}));
}

if (import.meta.url === pathToFileURL(process.argv[1]).href) main();
export default main;