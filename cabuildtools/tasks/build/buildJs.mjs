import fs from "node:fs";
import path from "node:path";
import { LAZY_CHUNKS, chunkSourcePath } from "../../lib/lazyAssets.mjs";
import { checkLazySizes } from "./checkLazySize.mjs";

/**
 * 只生成 JS 源码，不打包 APK/AAR。
 *
 * 两种模式：
 *
 *   --multi（默认，推荐）
 *     多文件：build/outputs/js/script.cjs、script-stdlib.js、script.manifest.json、
 *     split/*.js —— 与 APK/AAR 的启动路径完全一致（先 stdlib/core，onModulesReady
 *     之后由宿主按 manifest 逐块加载 lazy）。每个可调度 chunk 目标 <= 64 KiB。
 *     同时会把同一份产物同步进 cadroid 的 assets（历史上的调试便利）。
 *
 *   --single（源码/调试输出，**不是**启动路径）
 *     单文件：build/outputs/js/single/script.single.js —— 把 stdlib、主脚本
 *     （script.cjs）与全部 lazy chunk 内联成一个自包含脚本；并内嵌 manifest 元信息。
 *     它把「安装回调结束（即 onModulesReady 之后）」作为逐块执行时机（包裹
 *     Loader.load），因此不需要 assets/split 也能完整启动。文件必然 > 64 KiB
 *     （整包），只用于源码分发/调试/审阅；APK/AAR 与默认启动路径永远用 multi。
 *     该模式不写 cadroid assets，避免误覆盖默认多文件启动资源。
 *
 * 用法：
 *   node ./cabuildtools/main.mjs buildJs           # 等价 --multi
 *   node ./cabuildtools/main.mjs buildJs --multi
 *   node ./cabuildtools/main.mjs buildJs --single
 */
const OUT_DIR = path.resolve("./build/outputs/js");
const SINGLE_DIR = path.join(OUT_DIR, "single");
const STDLIB_SOURCE = path.resolve(
	"./build/ca-kotlin/js/packages/ca-kotlin/kotlin/kotlin-kotlin-stdlib.js"
);
/** 单文件 bundle 的启动标记：assembleSource 末尾注入的启动调用。 */
const STARTUP_MARKER = "CaKotlinBootstrap.start();";

function copyTree(src, dst) {
	fs.mkdirSync(dst, { recursive: true });
	for (const entry of fs.readdirSync(src, { withFileTypes: true })) {
		const from = path.join(src, entry.name);
		const to = path.join(dst, entry.name);
		if (entry.isDirectory()) copyTree(from, to);
		else if (entry.isFile()) fs.copyFileSync(from, to);
	}
}

function readRequiredText(file, label) {
	if (!fs.existsSync(file)) throw new Error("缺少 " + label + ": " + file);
	return fs.readFileSync(file, "utf-8");
}

function parseMode(args) {
	const list = Array.isArray(args) ? args.filter((a) => typeof a === "string" && a.length) : [];
	let mode = "multi";
	for (const arg of list) {
		if (arg === "--single") mode = "single";
		else if (arg === "--multi") mode = "multi";
		else throw new Error("buildJs 未知参数: " + arg + "（支持 --single / --multi）");
	}
	return mode;
}

/** 多文件模式：把 cadroid assets 里的产物导出到 build/outputs/js。 */
function writeMulti(shellPath) {
	const assetsRoot = path.resolve(shellPath, "./app/src/main/assets");
	const out = OUT_DIR;
	fs.mkdirSync(out, { recursive: true });
	for (const name of ["script.cjs", "script-stdlib.js", "script.manifest.json"]) {
		const src = path.join(assetsRoot, name);
		if (!fs.existsSync(src)) throw new Error("缺少 JS 产物: " + src);
		fs.copyFileSync(src, path.join(out, name));
	}
	const split = path.join(assetsRoot, "split");
	if (fs.existsSync(split)) copyTree(split, path.join(out, "split"));
	console.log("JS (multi) exported to: " + path.relative(process.cwd(), out));
}

/**
 * 生成单文件 bundle。
 *
 * 结构（顺序即启动顺序）：
 *   1. let globalThis = this;               统一全局（Rhino 的 top-level this）
 *   2. 共享 stdlib（宿主已加载时跳过，避免重复求值）
 *   3. CaSingleLazy 内联 chunk 注册表 + CaSingle 调度器（含 Loader.load 包裹）
 *   4. 主脚本（原 script.cjs），在启动调用前插入 CaSingle.install()
 *
 * chunk 用函数包住，只有在 runLazy() 时执行，执行时机与宿主 onModulesReady 之后
 * 的逐块加载一致；每个 chunk 仍是原来的 UMD 源码，依赖的全局（kotlin-stdlib 等）
 * 与多文件模式完全相同。
 */
/**
 * 单文件 chunk 的执行环境对齐宿主：
 *
 * cadroid 原生懒加载路径是「用 prepare 线程创建的 Rhino Context，在 Loader 线程执行 chunk」，
 * 严格模式在当前实现里不生效（idlist 因此能静默忽略对 LockClasses 锁定的
 * CA.showDonateDialog 的赋值，继续安装其余 API）。单文件 bundle 由 Rhino 在 Loader
 * 线程按标准语义执行 chunk，严格模式会真正抛错，导致 idlist 在那一行中断。
 *
 * 为了让单文件产物与默认启动路径行为一致，这里去掉 UMD 工厂的 'use strict' 指令
 * （只去第一条；chunk 源码其余部分不动）。这是单文件模式**专用**的兼容 shim，
 * 不参与 APK/AAR 构建；如果将来 cadroid 的懒加载改为严格语义，应去掉本 shim 并
 * 修正 idlist chunk 对锁定属性的赋值。
 */
function stripStrictDirective(source) {
	return source.replace("'use strict';", "'';");
}

function buildSingleBundle(assembled, shellPath) {
	const stdlib = readRequiredText(STDLIB_SOURCE, "共享 Kotlin stdlib（先跑 npm run kotlin:js）");

	const chunks = LAZY_CHUNKS.map(function (name) {
		const file = chunkSourcePath(process.cwd(), name);
		const source = readRequiredText(file, "lazy chunk");
		return { asset: "split/" + name + ".js", source: source };
	});

	// 启动标记是 assembleSource 末尾注入的 STARTUP；单文件模式只能靠它插入
	// “先装 Loader 钩子、再启动”的顺序，所以必须精确命中一次。
	const markerCount = assembled.split(STARTUP_MARKER).length - 1;
	if (markerCount !== 1) {
		throw new Error(
			"single bundle 需要唯一的启动标记 " + JSON.stringify(STARTUP_MARKER) +
				"，实际出现 " + markerCount + " 次；请同步更新 buildJs 的单文件适配"
		);
	}
	const core = assembled.replace(
		STARTUP_MARKER,
		"CaSingle.install();\n" + STARTUP_MARKER
	);

	const manifest = {
		core: "script.cjs",
		stdlib: "script-stdlib.js",
		lazy: chunks.map(function (item) {
			return item.asset;
		}),
		mode: "single"
	};

	const lazyEntries = chunks
		.map(function (item) {
			return (
				"\t{\n" +
				"\t\tasset: " + JSON.stringify(item.asset) + ",\n" +
				"\t\tsource: " + JSON.stringify(stripStrictDirective(item.source)) + "\n" +
				"\t}"
			);
		})
		.join(",\n");

	const parts = [
		"//CA-SINGLE-1",
		"// 由 `node ./cabuildtools/main.mjs buildJs --single` 生成；不要手改。",
		"// 自包含单文件 bundle：stdlib + 主脚本 + " + chunks.length + " 个 lazy chunk 全部内联。",
		"// 仅用于源码分发/调试；APK/AAR 与默认启动路径仍使用多文件（script.cjs + split/*.js）。",
		"// 启动顺序：stdlib → 主脚本；安装回调结束（= onModulesReady 之后）逐块执行内联 chunk。",
		'"ui";',
		"",
		"let globalThis = this;",
		"",
		"// ---- 共享 Kotlin stdlib（宿主已加载时跳过）----",
		"if (typeof globalThis['kotlin-kotlin-stdlib'] === 'undefined') {(function () {",
		"\tvar module = { exports: {} };",
		"\tvar exports = module.exports;",
		stdlib,
		"\t;",
		"\tvar g = (typeof MapScript !== 'undefined' ? MapScript.global : globalThis);",
		"\tg['kotlin-kotlin-stdlib'] = module.exports;",
		"})();}",
		"",
		"// ---- 内联 lazy chunk 注册表 ----",
		"var CaSingleLazy = [",
		lazyEntries,
		"];",
		"",
		"// ---- 单文件调度器（多文件模式由宿主 ScriptManager 完成同样的调度）----",
		"var CaSingle = (function () {",
		"\tvar ran = false;",
		"\tvar hooked = false;",
		"\tfunction log(level, msg) {",
		"\t\ttry {",
		"\t\t\tvar cls = null;",
		"\t\t\ttry { if (typeof android !== 'undefined' && android.util && android.util.Log) cls = android.util.Log; } catch (ignore) { }",
		"\t\t\tif (!cls) { try { cls = Packages.android.util.Log; } catch (ignore) { } }",
		"\t\t\tif (!cls) return;",
		"\t\t\tif (level === 'w') cls.w('Script', msg); else cls.i('Script', msg);",
		"\t\t} catch (ignore) { }",
		"\t}",
		"\t// 每个 chunk 以独立脚本编译执行，语义与多文件模式（宿主 executeAdditionalScript）一致；",
		"\t// 不能直接内嵌成函数：Rhino 对“同脚本内嵌函数”与“独立脚本”的严格模式/作用域处理不同。",
		"\t// chunk 源码的 use strict 已在生成时去掉（见 stripStrictDirective 的说明）。",
		"\tfunction runChunk(item) {",
		"\t\tif (typeof org !== 'undefined' && org.mozilla && org.mozilla.javascript) {",
		"\t\t\tvar cx = org.mozilla.javascript.Context.getCurrentContext();",
		"\t\t\tvar script = cx.compileString(item.source, item.asset, 0, null);",
		"\t\t\tscript.exec(cx, MapScript.global);",
		"\t\t} else {",
		"\t\t\t// 非 Rhino 宿主（QuickJS 等）没有 org.mozilla.javascript，退化成函数执行。",
		"\t\t\t(new Function(item.source))();",
		"\t\t}",
		"\t}",
		"\tfunction runLazy() {",
		"\t\tif (ran) return;",
		"\t\tran = true;",
		"\t\tvar ok = 0, failed = 0;",
		"\t\tfor (var i = 0; i < CaSingleLazy.length; i++) {",
		"\t\t\tvar item = CaSingleLazy[i];",
		"\t\t\ttry {",
		"\t\t\t\trunChunk(item);",
		"\t\t\t\tok++;",
		"\t\t\t\tlog('i', 'lazy chunk loaded: ' + item.asset + ' (single)');",
		"\t\t\t} catch (error) {",
		"\t\t\t\tfailed++;",
		"\t\t\t\tlog('w', 'lazy chunk failed: ' + item.asset + ' (single): ' + error + (error && error.stack ? '\\n' + error.stack : ''));",
		"\t\t\t}",
		"\t\t}",
		"\t\tlog('i', 'single bundle lazy chunks: ' + ok + '/' + CaSingleLazy.length + ' inline');",
		"\t}",
		"\treturn {",
		"\t\tversion: '1',",
		"\t\tmanifest: " + JSON.stringify(manifest) + ",",
		"\t\tinstall: function () {",
		"\t\t\tif (hooked) return;",
		"\t\t\tif (typeof Loader === 'undefined' || !Loader || typeof Loader.load !== 'function') {",
		"\t\t\t\tlog('w', 'single bundle: Loader 不可用，内联 chunk 未调度');",
		"\t\t\t\treturn;",
		"\t\t\t}",
		"\t\t\thooked = true;",
		"\t\t\tvar originalLoad = Loader.load;",
		"\t\t\tLoader.load = function (installer) {",
		"\t\t\t\treturn originalLoad.call(this, function () {",
		"\t\t\t\t\tinstaller();",
		"\t\t\t\t\trunLazy();",
		"\t\t\t\t});",
		"\t\t\t};",
		"\t\t},",
		"\t\trunLazy: runLazy",
		"\t};",
		"})();",
		"",
		"// ---- 主脚本（原 script.cjs；启动前插入 CaSingle.install）----",
		"(function () {",
		core,
		"}).call(globalThis);",
		""
	];
	return parts.join("\n");
}

function writeSingle(assembled) {
	const bundle = buildSingleBundle(assembled, null);
	fs.rmSync(SINGLE_DIR, { recursive: true, force: true });
	fs.mkdirSync(SINGLE_DIR, { recursive: true });
	const target = path.join(SINGLE_DIR, "script.single.js");
	fs.writeFileSync(target, bundle);
	const bytes = Buffer.byteLength(bundle);
	console.log("JS (single) exported to: " + path.relative(process.cwd(), target));
	console.log("  bundle=" + bytes + " bytes（单文件允许 > 64 KiB；默认启动路径仍是 multi）");
	console.log("  inline: stdlib + script.cjs + " + LAZY_CHUNKS.length + " lazy chunks");
	return target;
}

export default function (context, args) {
	const mode = parseMode(args);
	return context
		.execute("getBuildConfig", ["debug", "stable", "default"])
		.then(context.task("getShellConfig"))
		.then(context.task("initDirectory", { "./build/": { "outputs/": ["js"] } }))
		.then(context.task("assembleSource"))
		.then(function (assembled) {
			if (mode === "single") {
				// 单文件是纯源码输出：不写 cadroid assets，避免抢默认启动路径。
				writeSingle(assembled);
			} else {
				// multi：沿用历史行为，先同步进 cadroid assets，再导出到 build/outputs/js。
				return context.execute("shellWriteScript", [assembled]).then(function () {
					writeMulti(context.shellConfig.shellPath);
				});
			}
			return null;
		})
		.then(function () {
			// 两块模式都体检：未来 Rhino dex 预编译要求每个可调度 chunk <= 64 KiB。
			checkLazySizes();
		});
}

export const input = "cli";
