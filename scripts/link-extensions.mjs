#!/usr/bin/env node

/**
 * 根据 extensions/extensions.json 在项目根目录 build/ 下创建源码链接。
 * 链接名使用扩展文件夹名，例如 build/CAAccel -> ../extensions/CAAccel。
 */

import fs from "node:fs";
import path from "node:path";
import process from "node:process";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, "..");
const MANIFEST = path.join(ROOT, "extensions", "extensions.json");
const EXT_ROOT = path.join(ROOT, "extensions");
const LINKS_ROOT = path.join(ROOT, "build");

function readManifest() {
	try {
		const data = JSON.parse(fs.readFileSync(MANIFEST, "utf8"));
		return data && typeof data === "object" ? data : {};
	} catch (e) {
		console.warn("[extensions] 无法读取 extensions.json：" + e.message);
		return {};
	}
}

function isInside(parent, child) {
	const rel = path.relative(parent, child);
	return rel === "" || (!rel.startsWith("..") && !path.isAbsolute(rel));
}

function removeOldLink(linkPath) {
	try {
		const st = fs.lstatSync(linkPath);
		if (st.isSymbolicLink()) {
			fs.unlinkSync(linkPath);
			return true;
		}
		if (st.isDirectory()) {
			if (fs.readdirSync(linkPath).length === 0) {
				fs.rmdirSync(linkPath);
				return true;
			}
			console.warn("[extensions] 跳过非空真实目录：" + linkPath);
			return false;
		}
		console.warn("[extensions] 跳过真实文件：" + linkPath);
	} catch (e) {
		if (e.code === "ENOENT") return true;
		console.warn("[extensions] 检查链接失败：" + linkPath + "：" + e.message);
	}
	return false;
}

function createLink(target, linkPath) {
	const type = process.platform === "win32" ? "junction" : "dir";
	// Unix 用相对目标，仓库整体移动后链接仍然有效；Windows junction 需要绝对目标。
	const linkTarget = process.platform === "win32" ? target : path.relative(path.dirname(linkPath), target);
	try {
		fs.symlinkSync(linkTarget, linkPath, type);
		return true;
	} catch (e) {
		console.warn("[extensions] 创建链接失败：" + linkPath + "：" + e.message);
		return false;
	}
}

function main() {
	const manifest = readManifest();
	fs.mkdirSync(LINKS_ROOT, { recursive: true });

	const wanted = new Set();
	for (const [key, entry] of Object.entries(manifest)) {
		if (!entry || typeof entry.path !== "string" || !entry.path.trim()) continue;
		const target = path.resolve(ROOT, entry.path);
		if (!isInside(EXT_ROOT, target)) {
			console.warn("[extensions] 忽略越界路径：" + key + " -> " + entry.path);
			continue;
		}
		if (!fs.existsSync(target)) {
			console.warn("[extensions] 目标不存在：" + key + " -> " + entry.path);
			continue;
		}
		// 链接名就是扩展文件夹名，例如 CAAccel / PEWS-API。
		const folderName = path.basename(target);
		const linkPath = path.join(LINKS_ROOT, folderName);
		wanted.add(folderName);
		if (!removeOldLink(linkPath)) continue;
		if (createLink(target, linkPath)) {
			console.log("[extensions] " + folderName + " -> " + entry.path);
		}
	}

	// 清掉清单里已经删掉的旧链接，只处理 build/ 下指向 extensions/ 的符号链接。
	for (const name of fs.readdirSync(LINKS_ROOT)) {
		if (wanted.has(name)) continue;
		const p = path.join(LINKS_ROOT, name);
		try {
			if (!fs.lstatSync(p).isSymbolicLink()) continue;
			const target = path.resolve(LINKS_ROOT, fs.readlinkSync(p));
			if (!isInside(EXT_ROOT, target)) continue;
			fs.unlinkSync(p);
			console.log("[extensions] 移除旧链接：" + name);
		} catch (e) {
			// ignore
		}
	}
}

main();
