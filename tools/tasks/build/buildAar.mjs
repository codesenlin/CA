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
 *   classes.jar                编译 src/androidMain/java 得到的可选 Java 启动接口
 *   proguard.txt               consumer keep 规则（反射入口不能被 R8 收敛）
 *   assets/script.cjs
 *   assets/script-stdlib.js
 *   assets/script.manifest.json
 *   assets/split/*.js
 *   libs/*.jar                 可选：--with-dex 时附带的 Rhino ClassCompiler 产物（dex 路径用）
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
 *   build/outputs/aar/ca.aar
 *   build/dist/命令助手(<version>)-debug.aar
 */
const AAR_JAVA_ROOT = path.resolve("./src/androidMain/java");
const AAR_PROGUARD = path.resolve("./aar/consumer-rules.pro");
const AAR_ASSETS_DIR = path.resolve("./aar/src/main/assets");
const AAR_BUILD_AAR = path.resolve("./build/outputs/aar/ca.aar");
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
 * 调独立 Android library build（aar/settings.gradle.kts）产出 AGP AAR。
 * 返回 classes.jar 里的 class 相对路径，供日志/校验。
 */
async function compileAarClasses(context, withDex) {
	if (!fs.existsSync(AAR_JAVA_ROOT)) throw new Error("缺少 AAR Java 源目录（src/androidMain/java）: " + AAR_JAVA_ROOT);
	const gradlew = path.join(process.cwd(), process.platform === "win32" ? "gradlew.bat" : "gradlew");
	const env = Object.assign({}, process.env, {
		ANDROID_HOME: context.shellConfig.androidSdk,
		JAVA_HOME: context.shellConfig.javaHome,
	});
	const res = spawnSync(gradlew, ["-p", "aar", "clean", "assembleCaAar", "--offline"].concat(withDex ? ["-PwithDex=true"] : []), {
		cwd: process.cwd(),
		stdio: "inherit",
		env,
	});
	if (res.error) throw res.error;
	if (res.status !== 0) throw new Error("Gradle :aar:assembleCaAar 失败，exit " + res.status);
	if (!fs.existsSync(AAR_BUILD_AAR)) throw new Error("Gradle 没有产出 AAR: " + AAR_BUILD_AAR);
	const zip = await JSZip.loadAsync(fs.readFileSync(AAR_BUILD_AAR));
	const classesJar = zip.file("classes.jar");
	if (!classesJar) throw new Error("AGP AAR 缺少 classes.jar");
	const jarZip = await JSZip.loadAsync(await classesJar.async("nodebuffer"));
	const classes = Object.keys(jarZip.files).filter((name) => !jarZip.files[name].dir && name.endsWith(".class"));
	if (!classes.length) throw new Error("AGP AAR 的 classes.jar 里没有 class");
	console.log("AAR AGP: " + classes.length + " 个 class");
	return classes;
}

function ensureLazyJars() {
	const missing = [];
	for (const name of LAZY_CHUNKS) {
		// JS-only 块没有 jar 产物，不参与缺失检查。
		if (JS_ONLY_CHUNKS.has(name)) continue;
		const jar = path.resolve("./build/split", name, name + ".jar");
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

async function writeAar(context, withDex) {
	const shellPath = context.shellConfig.shellPath;
	const assetsRoot = path.resolve(shellPath, "./app/src/main/assets");
	const required = ["script.cjs", "script-stdlib.js", "script.manifest.json"];
	for (const name of required) {
		if (!fs.existsSync(path.join(assetsRoot, name))) {
			throw new Error("缺少 CA 资产: " + path.join(assetsRoot, name));
		}
	}
	if (withDex) ensureLazyJars();

	// 只把 CA 运行期资产放进 Android module，不把 cadroid 图标/配置带进 AAR。
	fs.rmSync(AAR_ASSETS_DIR, { recursive: true, force: true });
	fs.mkdirSync(path.join(AAR_ASSETS_DIR, "split"), { recursive: true });
	for (const name of required) fs.copyFileSync(path.join(assetsRoot, name), path.join(AAR_ASSETS_DIR, name));
	for (const name of LAZY_CHUNKS) {
		const src = path.join(assetsRoot, "split", name + ".js");
		if (!fs.existsSync(src)) throw new Error("缺少 lazy 资产: " + src);
		fs.copyFileSync(src, path.join(AAR_ASSETS_DIR, "split", name + ".js"));
	}

	const classes = await compileAarClasses(context, withDex);
	const zip = await JSZip.loadAsync(fs.readFileSync(AAR_BUILD_AAR));
	if (!zip.file("AndroidManifest.xml")) throw new Error("AGP AAR 缺少 AndroidManifest.xml");

	// Gradle assembleCaAar 已注入 libs/*.jar。
	if (withDex) {
		let jarCount = 0;
		for (const name of LAZY_CHUNKS) {
			if (JS_ONLY_CHUNKS.has(name)) continue;
			if (fs.existsSync(path.resolve("./build/split", name, name + ".jar"))) jarCount++;
		}
		console.log("AAR rhino jars: " + jarCount + "/" + (LAZY_CHUNKS.length - JS_ONLY_CHUNKS.size));
	}

	const buffer = fs.readFileSync(AAR_BUILD_AAR);
	const outDir = path.resolve("./build/outputs/aar");
	fs.mkdirSync(outDir, { recursive: true });
	const local = path.join(outDir, "ca.aar");
	fs.writeFileSync(local, buffer);

	const version = context.buildConfig.version || "unknown";
	const dist = path.resolve("./build/dist");
	fs.mkdirSync(dist, { recursive: true });
	const named = path.join(dist, "命令助手(" + version + ")-debug.aar");
	fs.copyFileSync(local, named);
	console.log("AAR exported to: " + path.relative(process.cwd(), local) + " (" + buffer.length + " bytes)");
	console.log("AAR dist: " + path.relative(process.cwd(), named));
	console.log("AAR classes: " + classes.length);

	checkLazySizes();
}

export default function (context, args) {
	const withDex = Array.isArray(args) && args.includes("--with-dex");
	const flavorArg = Array.isArray(args) ? args.find((arg) => arg !== "--with-dex" && arg !== "--flavor") : null;
	const flavor = flavorArg ? String(flavorArg) : "default";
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
			return writeAar(context, withDex);
		});
}

export const input = "cli";
