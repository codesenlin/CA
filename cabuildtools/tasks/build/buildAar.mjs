import fs from "node:fs";
import path from "node:path";
import { spawnSync } from "node:child_process";
import JSZip from "jszip";
import { LAZY_CHUNKS, JS_ONLY_CHUNKS } from "../../lib/lazyAssets.mjs";

/**
 * 把 CA 的脚本产物封装为 Android AAR。
 *
 * 只包含运行期需要的 CA 资产，不重新构建 APK：
 *   assets/script.cjs
 *   assets/script-stdlib.js
 *   assets/script.manifest.json
 *   assets/split/*.js
 *
 * 用法：
 *   node ./cabuildtools/main.mjs buildAar
 *   node ./cabuildtools/main.mjs buildAar --flavor <name>
 *
 * 产物：
 *   build/outputs/aar/CA-debug.aar
 *   build/dist/命令助手(<version>)-debug.aar
 */
function walk(dir, root = dir) {
	const out = [];
	for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
		const full = path.join(dir, entry.name);
		if (entry.isDirectory()) out.push(...walk(full, root));
		else if (entry.isFile()) out.push(path.relative(root, full));
	}
	return out;
}

function ensureLazyJars() {
	const missing = [];
	for (const name of LAZY_CHUNKS) {
		// JS-only 块没有 jar 产物，不参与缺失检查。
		if (JS_ONLY_CHUNKS.has(name)) continue;
		const jar = path.resolve("./split", name, name + ".jar");
		if (!fs.existsSync(jar) || fs.statSync(jar).size === 0) missing.push(name);
	}
	if (!missing.length) return;
	console.log("lazy jar 缺失，先构建: " + missing.join(", "));
	const res = spawnSync(process.execPath, ["./scripts/build-lazy-all.mjs"], {
		cwd: process.cwd(),
		stdio: "inherit",
		env: process.env,
	});
	if (res.error) throw res.error;
	if (res.status !== 0) throw new Error("build-lazy-all 失败，exit " + res.status);
}

async function writeAar(context) {
	const shellPath = context.shellConfig.shellPath;
	const assetsRoot = path.resolve(shellPath, "./app/src/main/assets");
	const required = ["script.cjs", "script-stdlib.js", "script.manifest.json"];
	for (const name of required) {
		if (!fs.existsSync(path.join(assetsRoot, name))) {
			throw new Error("缺少 CA 资产: " + path.join(assetsRoot, name));
		}
	}

	const zip = new JSZip();
	// AAR 消费端通常期望 classes.jar 存在；这里没有 Java API，放一个空 jar。
	const jar = new JSZip();
	jar.file("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n\n");
	const emptyJar = await jar.generateAsync({ type: "nodebuffer" });
	zip.file("classes.jar", emptyJar);
	zip.file(
		"AndroidManifest.xml",
		'<?xml version="1.0" encoding="utf-8"?>\n' +
			'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.xero.ca.core" />\n'
	);

	// 只收 CA 运行期资产，不把 cadroid 自己的图标/配置带进 AAR。
	for (const name of required) {
		zip.file("assets/" + name, fs.readFileSync(path.join(assetsRoot, name)));
	}
	const splitRoot = path.join(assetsRoot, "split");
	if (fs.existsSync(splitRoot)) {
		for (const rel of walk(splitRoot)) {
			zip.file("assets/split/" + rel.split(path.sep).join("/"), fs.readFileSync(path.join(splitRoot, rel)));
		}
	} else {
		console.log("WARN 没有 assets/split，AAR 仅包含 core");
	}

	// Rhino ClassCompiler 产出的 lazy jar：放进 AAR 的 libs/，供 dex 路径使用。
	// 全部按 LAZY_CHUNKS 动态收集（intellisense / library / assist / settings / …），
	// library 三块也是 jar-backed，新增块只要登记进 manifest 就会自动进 AAR。
	ensureLazyJars();
	let jarCount = 0;
	const jarChunkCount = LAZY_CHUNKS.length - JS_ONLY_CHUNKS.size;
	for (const name of LAZY_CHUNKS) {
		if (JS_ONLY_CHUNKS.has(name)) continue;
		const jar = path.resolve("./split", name, name + ".jar");
		if (fs.existsSync(jar)) {
			zip.file("libs/" + name + ".jar", fs.readFileSync(jar));
			jarCount++;
		}
	}
	console.log("AAR rhino jars: " + jarCount + "/" + jarChunkCount);

	const buffer = await zip.generateAsync({ type: "nodebuffer", compression: "DEFLATE", compressionOptions: { level: 9 } });
	const outDir = path.resolve("./build/outputs/aar");
	fs.mkdirSync(outDir, { recursive: true });
	const local = path.join(outDir, "CA-debug.aar");
	fs.writeFileSync(local, buffer);

	const version = context.buildConfig.version || "unknown";
	const dist = path.resolve("./build/dist");
	fs.mkdirSync(dist, { recursive: true });
	const named = path.join(dist, "命令助手(" + version + ")-debug.aar");
	fs.copyFileSync(local, named);
	console.log("AAR exported to: " + path.relative(process.cwd(), local) + " (" + buffer.length + " bytes)");
	console.log("AAR dist: " + path.relative(process.cwd(), named));
}

export default function (context, args) {
	const flavor = args && args[0] && args[0] !== "--flavor" ? String(args[0]) : "default";
	return context
		.execute("getBuildConfig", ["debug", "stable", flavor])
		.then(context.task("getShellConfig"))
		.then(
			context.task("initDirectory", {
				"./build/": { "outputs/": ["aar"], dist: "" },
			})
		)
		.then(context.task("assembleSource"))
		.then(context.pipe("shellWriteScript"))
		.then(function () {
			return writeAar(context);
		});
}

export const input = "cli";
