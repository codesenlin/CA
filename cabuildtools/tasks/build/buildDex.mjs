import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
import os from "node:os";
import { spawnSync } from "node:child_process";
import { LAZY_CHUNKS, JS_ONLY_CHUNKS } from "../../lib/lazyAssets.mjs";

/**
 * 把 lazy chunk 的 Rhino ClassCompiler jar 转成 dex（startup core/dex 的前置 PoC 构建步骤）。
 *
 * 输入：split/<chunk>/<chunk>.jar（build-lazy-umd.mjs --jar 的产物）
 * 输出：build/outputs/dex/<chunk>.dex + build/outputs/dex/dex.manifest.json
 *
 * 用法：
 *   node ./cabuildtools/main.mjs buildDex                    # 全部 jar-backed chunk
 *   node ./cabuildtools/main.mjs buildDex agreement          # 只转指定 chunk
 *   node ./cabuildtools/main.mjs buildDex agreement idlist   # 多块
 *
 * 选项：
 *   --all                显式指定全部块（默认行为）
 *   --min-api <n>        D8 --min-api，默认 26（理由见下）
 *   --out <dir>          输出目录，默认 build/outputs/dex
 *   --d8 <path>          指定 d8 可执行文件（默认从 ANDROID_HOME build-tools 里找最新）
 *   --keep-tmp           保留 D8 临时目录，便于排查
 *
 * 为什么默认 --min-api 26 而不是 21：
 *   Rhino 1.9.2 ClassCompiler 的产物用 invokedynamic（BootstrapMethods →
 *   org.mozilla.javascript.optimizer.Bootstrapper）实现属性/变量访问。D8 在
 *   --min-api 21 下无法 desugar 任意 invoke-custom，只能把它替换成
 *   「Instruction is unrepresentable in DEX V35: invoke-dynamic」的运行时 throw。
 *   Android 的 invoke-custom 从 API 26（O）才有，所以这样产的 dex 只会
 *   在真机上抛异常。传 --min-api <26 时脚会显式警告。
 *
 * 注意：这里只做构建产物，不改 AAR/APK；是否把 dex 放进 AAR assets/dex/ 由
 * 后续 startup core 集成决定。
 */

const DEX_DEFAULT_MIN_API = 26;
const MAX_BUFFER = 32 * 1024 * 1024;

function kebabToPascal(name) {
	return name
		.split(/[^A-Za-z0-9]+/)
		.filter(Boolean)
		.map((s) => s[0].toUpperCase() + s.slice(1))
		.join("");
}

function findD8(explicit) {
	if (explicit) {
		const p = path.resolve(process.cwd(), explicit);
		if (!fs.existsSync(p)) throw new Error("--d8 指向的文件不存在: " + p);
		return p;
	}
	const homes = [process.env.ANDROID_HOME, process.env.ANDROID_SDK_ROOT, path.join(os.homedir(), "Android/Sdk")].filter(Boolean);
	for (const home of homes) {
		const bt = path.join(home, "build-tools");
		if (!fs.existsSync(bt)) continue;
		const versions = fs
			.readdirSync(bt, { withFileTypes: true })
			.filter((e) => e.isDirectory())
			.map((e) => e.name)
			.sort((a, b) => {
				const va = a.split(/[.-]/).map((n) => parseInt(n, 10) || 0);
				const vb = b.split(/[.-]/).map((n) => parseInt(n, 10) || 0);
				for (let i = 0; i < Math.max(va.length, vb.length); i++) {
					const d = (vb[i] || 0) - (va[i] || 0);
					if (d) return d;
				}
				return 0;
			});
		for (const v of versions) {
			const d8 = path.join(bt, v, "d8");
			if (fs.existsSync(d8)) return d8;
		}
	}
	throw new Error("找不到 d8。设 ANDROID_HOME，或用 --d8 指定 build-tools 里的 d8。");
}

function findDexDump(d8) {
	const dir = path.dirname(d8);
	const p = path.join(dir, "dexdump");
	return fs.existsSync(p) ? p : null;
}

function sha256(file) {
	return crypto.createHash("sha256").update(fs.readFileSync(file)).digest("hex");
}

function ensureLazyJars() {
	const missing = [];
	for (const name of LAZY_CHUNKS) {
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

function dexDumpInfo(dexDump, dexPath) {
	if (!dexDump) return null;
	const res = spawnSync(dexDump, ["-f", dexPath], { encoding: "utf8", maxBuffer: MAX_BUFFER });
	if (res.status !== 0 || !res.stdout) return null;
	const m = /class_defs_size\s*:\s*(\d+)/.exec(res.stdout);
	return m ? Number(m[1]) : null;
}

function convertChunk(opts, name, d8, dexDump) {
	const jar = path.resolve("./split", name, name + ".jar");
	if (!fs.existsSync(jar) || fs.statSync(jar).size === 0) throw new Error("jar 不存在: " + jar);
	const mainClass = `ca.generated.${kebabToPascal(name) || "LazyChunk"}Main`;
	const tmp = fs.mkdtempSync(path.join(os.tmpdir(), "ca-dex-" + name + "-"));
	const outFile = path.join(opts.out, name + ".dex");
	try {
		const args = ["--min-api", String(opts.minApi), "--output", tmp, jar];
		const res = spawnSync(d8, args, { encoding: "utf8", maxBuffer: MAX_BUFFER });
		if (res.error) throw res.error;
		if (res.status !== 0) {
			throw new Error(
				"D8 失败（exit " + res.status + "）: " + name + "\n" + (res.stderr || res.stdout || "").trim(),
			);
		}
		const produced = path.join(tmp, "classes.dex");
		if (!fs.existsSync(produced)) throw new Error("D8 没有产出 classes.dex: " + name);
		fs.mkdirSync(opts.out, { recursive: true });
		fs.copyFileSync(produced, outFile);
		const entry = {
			name,
			jar: path.relative(process.cwd(), jar).split(path.sep).join("/"),
			jarBytes: fs.statSync(jar).size,
			dex: path.relative(process.cwd(), outFile).split(path.sep).join("/"),
			dexBytes: fs.statSync(outFile).size,
			sha256: sha256(outFile),
			mainClass,
			mainClassSecondary: mainClass + "Main",
			classes: dexDumpInfo(dexDump, outFile),
		};
		// D8 的告警也带出来，避免被静默吞掉（例如 min-api < 26 的 invoke-custom 提示）
		const warn = (res.stderr || "").trim();
		if (warn && !opts.quiet) console.log("   D8: " + warn.split("\n").slice(0, 2).join(" / "));
		return entry;
	} finally {
		if (!opts.keepTmp) fs.rmSync(tmp, { recursive: true, force: true });
	}
}

export default function (context, args) {
	const opts = {
		minApi: DEX_DEFAULT_MIN_API,
		out: path.resolve("./build/outputs/dex"),
		d8: null,
		keepTmp: false,
		quiet: false,
		all: false,
		chunks: [],
	};
	const argv = Array.isArray(args) ? args.slice() : [];
	for (let i = 0; i < argv.length; i++) {
		const raw = argv[i];
		if (!raw.startsWith("--")) {
			opts.chunks.push(raw);
			continue;
		}
		const eq = raw.indexOf("=");
		const key = eq === -1 ? raw : raw.slice(0, eq);
		const inline = eq === -1 ? undefined : raw.slice(eq + 1);
		const value = () => {
			if (inline !== undefined) return inline;
			const v = argv[++i];
			if (v === undefined) throw new Error(key + " 缺少取值");
			return v;
		};
		switch (key) {
			case "--all":
				opts.all = true;
				break;
			case "--min-api":
				opts.minApi = Number(value());
				if (!Number.isInteger(opts.minApi) || opts.minApi < 21) throw new Error("--min-api 需要 >= 21 的整数");
				break;
			case "--out":
				opts.out = path.resolve(value());
				break;
			case "--d8":
				opts.d8 = value();
				break;
			case "--keep-tmp":
				opts.keepTmp = true;
				break;
			case "--quiet":
				opts.quiet = true;
				break;
			default:
				throw new Error("未知选项: " + key);
		}
	}

	const jarChunks = LAZY_CHUNKS.filter((n) => !JS_ONLY_CHUNKS.has(n));
	const selected = opts.chunks.length ? opts.chunks : jarChunks;
	const unknown = selected.filter((n) => !jarChunks.includes(n));
	if (unknown.length) {
		throw new Error(
			"未知/无 jar 的 chunk: " + unknown.join(", ") + "\n可选: " + jarChunks.join(", "),
		);
	}
	if (opts.minApi < 26) {
		console.warn(
			"WARN --min-api " + opts.minApi + " < 26：Rhino 1.9.2 编译产物含 invoke-custom，" +
				"D8 在低 API 下会把它换成运行时 throw（\"Instruction is unrepresentable in DEX V35\"），" +
				"生成物只能用于对比，不能在真机执行。",
		);
	}

	const d8 = findD8(opts.d8);
	const dexDump = findDexDump(d8);
	ensureLazyJars();

	const entries = [];
	for (const name of selected) {
		console.log("D8 " + name + " …");
		const entry = convertChunk(opts, name, d8, dexDump);
		entries.push(entry);
		console.log(
			"  " + name + ": jar " + entry.jarBytes + " B → dex " + entry.dexBytes + " B (" +
				(entry.dexBytes / entry.jarBytes).toFixed(2) + "x, " +
				(entry.classes == null ? "classes=?" : "classes=" + entry.classes) + ") mainClass=" + entry.mainClass,
		);
	}

	const manifest = {
		generatedAt: new Date().toISOString(),
		d8: path.relative(process.cwd(), d8).split(path.sep).join("/"),
		minApi: opts.minApi,
		dependencies: ["org.mozilla:rhino:1.9.2"],
		knownBlocker:
			"Rhino 1.9.2 的编译模式字节码用 invoke-custom + org.mozilla.javascript.optimizer.Bootstrapper，" +
			"Bootstrapper 依赖 jdk.dynalink；Android 没有该模块，exec 会 NoClassDefFoundError。" +
			"真机 PoC 证据见 docs/startup-dex-plan.md §十四；min-api 必须 >= 26。",
		// Rhino 生成类的真实入口：加载 <mainClass>Main 触发静态初始化，再取
		// <mainClass>._descriptors[0] 构造 JSScript，调用 exec(Context, Scriptable)。
		// 计划文档里写的「Class.forName(mainClass).getMethod("exec", ...)」对
		// Rhino 1.9.2 不成立（生成类上没有静态 exec）。
		entryContract: {
			descriptorClass: "org.mozilla.javascript.JSScript",
			descriptorField: "_descriptors",
			exec: "exec(org.mozilla.javascript.Context, org.mozilla.javascript.Scriptable)",
			notes: "JSScript 由 JSDescriptor 构造；exec 的 2 参版本是 Script 接口的 default 方法",
		},
		chunks: entries,
	};
	fs.mkdirSync(opts.out, { recursive: true });
	fs.writeFileSync(path.join(opts.out, "dex.manifest.json"), JSON.stringify(manifest, null, "\t") + "\n");
	console.log(
		"dex manifest: " + path.relative(process.cwd(), path.join(opts.out, "dex.manifest.json")) +
			" (" + entries.length + " chunk, min-api " + opts.minApi + ")",
	);
	return entries;
}

export const input = "cli";
