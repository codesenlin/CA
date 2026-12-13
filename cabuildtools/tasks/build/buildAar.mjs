import fs from "node:fs";
import path from "node:path";
import { spawnSync } from "node:child_process";
import JSZip from "jszip";
import { LAZY_CHUNKS, JS_ONLY_CHUNKS } from "../../lib/lazyAssets.mjs";
import { checkLazySizes } from "./checkLazySize.mjs";

/**
 * 把 CA 的脚本产物封装为 Android AAR。
 *
 * 只包含运行期需要的 CA 资产，不重新构建 APK：
 *   AndroidManifest.xml
 *   classes.jar                编译 aar/src/main/java 得到的可选 Java 启动接口
 *   proguard.txt               consumer keep 规则（反射入口不能被 R8 收敛）
 *   assets/script.cjs
 *   assets/script-stdlib.js
 *   assets/script.manifest.json
 *   assets/split/*.js
 *   libs/*.jar                 Rhino ClassCompiler 产物（dex 路径用）
 *
 * classes.jar 里的 com.xero.ca.aar.CaAarStartup 是**可选**接口：
 * 消费方可以用 Class.forName 反射查找并委托脚本启动调度，找不到就按原来的
 * assets/script.cjs 路径自己加载 —— 旧消费方无需任何改动。
 *
 * 用法：
 *   node ./cabuildtools/main.mjs buildAar
 *   node ./cabuildtools/main.mjs buildAar --flavor <name>
 *
 * 产物：
 *   build/outputs/aar/CA-debug.aar
 *   build/dist/命令助手(<version>)-debug.aar
 */
const AAR_JAVA_ROOT = path.resolve("./aar/src/main/java");
const AAR_PROGUARD = path.resolve("./aar/proguard.txt");
const AAR_CLASSES_DIR = path.resolve("./build/outputs/aar/classes");
/** Android 平台目录 → 版本 tuple；android-37.2 / 36-ext18 都能比较。 */
function platformVersion(dirName) {
	const parts = dirName.replace(/^android-/, "").split(/[-.]/);
	return parts.map(function (part) {
		const n = parseInt(part, 10);
		return Number.isFinite(n) ? n : 0;
	});
}
function comparePlatform(a, b) {
	const pa = platformVersion(a), pb = platformVersion(b);
	const n = Math.max(pa.length, pb.length);
	for (let i = 0; i < n; i++) {
		const d = (pa[i] || 0) - (pb[i] || 0);
		if (d) return d;
	}
	return 0;
}
/** 取 SDK 里最新平台的 android.jar；javac 需要它来解析 android.* / org.json。 */
function findAndroidJar(sdk) {
	if (!sdk) throw new Error("找不到 Android SDK，无法编译 AAR Java 源（设 ANDROID_HOME 或 config/shell.json）");
	const platforms = path.join(sdk, "platforms");
	if (!fs.existsSync(platforms)) throw new Error("SDK 里没有 platforms/: " + platforms);
	const versions = fs
		.readdirSync(platforms)
		.filter(function (name) {
			return fs.existsSync(path.join(platforms, name, "android.jar"));
		})
		.sort(comparePlatform);
	if (!versions.length) throw new Error("没有可用的 android.jar（platforms/*/android.jar）: " + platforms);
	return path.join(platforms, versions[versions.length - 1], "android.jar");
}
function javacPath(javaHome) {
	if (javaHome) {
		const candidate = path.join(javaHome, "bin", process.platform === "win32" ? "javac.exe" : "javac");
		if (fs.existsSync(candidate)) return candidate;
	}
	return "javac";
}
function javacMajor(javac) {
	const res = spawnSync(javac, ["-version"], { encoding: "utf-8" });
	if (res.error) throw res.error;
	const out = String(res.stdout || "") + String(res.stderr || "");
	const m = out.match(/javac\s+(?:1\.)?(\d+)/);
	return m ? parseInt(m[1], 10) : 17;
}
function walk(dir, root = dir) {
	const out = [];
	for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
		const full = path.join(dir, entry.name);
		if (entry.isDirectory()) out.push(...walk(full, root));
		else if (entry.isFile()) out.push(path.relative(root, full));
	}
	return out;
}

/**
 * 用 javac 把 aar/src/main/java 编成 classes.jar 的内容。
 *
 * 只依赖 android.jar（不引 cadroid / Rhino），-target 8 保证 d8/R8 与老消费方都能吃。
 */
function compileAarClasses(context) {
	if (!fs.existsSync(AAR_JAVA_ROOT)) throw new Error("缺少 AAR Java 源目录: " + AAR_JAVA_ROOT);
	const sources = walk(AAR_JAVA_ROOT).filter(function (rel) {
		return rel.endsWith(".java");
	});
	if (!sources.length) throw new Error("AAR Java 源目录里没有 .java: " + AAR_JAVA_ROOT);

	const androidJar = findAndroidJar(context.shellConfig.androidSdk);
	const javac = javacPath(context.shellConfig.javaHome);
	fs.rmSync(AAR_CLASSES_DIR, { recursive: true, force: true });
	fs.mkdirSync(AAR_CLASSES_DIR, { recursive: true });

	// JDK 9+ 用 --release 8（锁定 Java 8 API）；老 JDK 退回 -source/-target。
	const versionArgs = javacMajor(javac) >= 9 ? ["--release", "8"] : ["-source", "8", "-target", "8"];
	const args = versionArgs.concat([
		"-encoding", "UTF-8",
		"-classpath", androidJar,
		"-d", AAR_CLASSES_DIR,
	].concat(sources.map(function (rel) { return path.join(AAR_JAVA_ROOT, rel); })));

	console.log("AAR javac: " + path.basename(javac) + " " + versionArgs.join(" ") + " (android.jar: " + androidJar + ")");
	const res = spawnSync(javac, args, { cwd: process.cwd(), stdio: "inherit" });
	if (res.error) throw res.error;
	if (res.status !== 0) throw new Error("javac 编译 AAR Java 源失败，exit " + res.status);

	const classes = walk(AAR_CLASSES_DIR);
	if (!classes.length) throw new Error("javac 没有产出任何 class 文件: " + AAR_CLASSES_DIR);
	return classes;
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

	const classes = compileAarClasses(context);

	const zip = new JSZip();
	// classes.jar：真实的 Java 启动接口（+ MANIFEST.MF），不再只是空壳。
	const jar = new JSZip();
	jar.file("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\nCreated-By: CA buildAar\n\n");
	for (const rel of classes) {
		jar.file(rel.split(path.sep).join("/"), fs.readFileSync(path.join(AAR_CLASSES_DIR, rel)));
	}
	const classesJar = await jar.generateAsync({ type: "nodebuffer" });
	zip.file("classes.jar", classesJar);
	console.log("AAR classes.jar: " + classes.length + " 个 class（" + classes.join(", ") + "）");

	// consumer keep 规则：反射入口 + 动态代理接口不能被消费方的 R8 删掉。
	if (fs.existsSync(AAR_PROGUARD)) {
		zip.file("proguard.txt", fs.readFileSync(AAR_PROGUARD));
		console.log("AAR proguard.txt: " + path.relative(process.cwd(), AAR_PROGUARD));
	} else {
		console.log("WARN 缺少 aar/proguard.txt：消费方开 R8 时可能删掉反射入口");
	}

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

	// 未来 Rhino dex 预编译要求每个可调度 chunk 能放进 64 KiB 常量池，这里顺带体检。
	checkLazySizes();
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
