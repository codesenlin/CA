import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

/**
 * lazy chunk 的 manifest 顺序 —— 唯一来源。
 *
 * 顺序即语义：intellisense 拆成 core → param → ui 三块，core 先装 proc 管线与
 * 参数标签/selector/position，param 追加 matchParam 家族，ui 最后装 show/补全/
 * schema；三块共用一个 CA.IntelliSense 对象，运行期只能通过该对象互相调用。
 * library 拆成 menus → man → views：manager / Icon / Features 留在主包，menus 先把
 * 五个菜单入口写进 Library.__lazy.menus，man 再装 showSourceMan / showLibraryMan
 * （打开管理界时读 menus），views 最后装在线/模式/背景/图标/捐赠；三块都原地补到
 * 同一个 CA 对象，不替换 api.Library 身份。
 * assist 必须 core → dialog → geo → component；settings 必须 core 最先，
 * 其余页面/覆盖块之间不敏感（页面注册表用 `||` 取或建）。batch 三块对应原
 * installCaBatch 的三段总装：core（提示/参数表/showActions）→ pattern（BatchPattern）
 * → builder（showBatchBuilder，运行期读 BatchPattern），且都在 agreement 之前。
 * 改动这里会同时影响 shellWriteScript（主资源 manifest）与
 * scripts/device-lazy-suite.mjs（真机断言）。
 */
export const LAZY_CHUNKS = [
	"intellisense-core",
	"intellisense-param",
	"intellisense-ui",
	"library-menus",
	"library-man",
	"library-views",
	"assist-core",
	"assist-dialog",
	"assist-geo",
	"assist-component",
	"settings-core",
	"settings-about",
	"settings-performance",
	"settings-appearance-intellisense",
	"settings-userdata-io",
	"settings-fcs-custom",
	"settings-paste",
	"favorite-core",
	"favorite-fav",
	"idlist",
	"batch-core",
	"batch-pattern",
	"batch-builder",
	"agreement",
];

/**
 * 超过 64 KiB、暂只走 JS lazy（没有 jar）的块。
 *
 * Rhino ClassCompiler 的硬上限是 65,535 B（整段源码写进常量池 UTF-8 项），
 * 这些块还没拆到线内，先以 JS 形式进 manifest；build-lazy-all / buildAar
 * 会跳过它们的 64 KiB 与 jar 校验。
 *
 * 当前为空：intellisense 已拆成 intellisense-core / intellisense-param /
 * intellisense-ui 三块，都能通过 ClassCompiler 生成 jar。
 */
export const JS_ONLY_CHUNKS = new Set();

const REPO_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");

export function chunkSourcePath(repoRoot, name) {
	return path.join(repoRoot, "build/split", name, name + ".js");
}

/**
 * 把 CA/split 里 LAZY_CHUNKS 登记的全部 chunk 复制进 cadroid 的 main assets/split，并写主 manifest。
 *
 * 缺块不报错（构建早期 chunk 还没编出来），但 manifest 仍登记完整顺序 —— 运行期
 * 由 cadroid 的 ScriptManager 逐条 try/catch，缺块只会打 "lazy chunk failed"，不会崩。
 * 返回值里 missing 供调用方打印明确告警。
 */
export function syncLazyAssets(options = {}) {
	const repoRoot = options.repoRoot || REPO_ROOT;
	const shellPath = options.shellPath;
	if (!shellPath) throw new Error("syncLazyAssets: 缺少 shellPath");
	const destRoot = path.join(shellPath, "app/src/main/assets/split");
	fs.mkdirSync(destRoot, { recursive: true });
	// 清掉上一轮 manifest 里存在、这一轮已删除/改名的旧 chunk，避免 APK 里残留。
	const keep = new Set(LAZY_CHUNKS.map((name) => name + ".js"));
	for (const file of fs.readdirSync(destRoot)) {
		if (file.endsWith(".js") && !keep.has(file)) fs.rmSync(path.join(destRoot, file), { force: true });
	}

	const copied = [];
	const missing = [];
	for (const name of LAZY_CHUNKS) {
		const source = chunkSourcePath(repoRoot, name);
		if (!fs.existsSync(source)) {
			missing.push(name);
			continue;
		}
		const dest = path.join(destRoot, name + ".js");
		fs.copyFileSync(source, dest);
		copied.push({ name, bytes: fs.statSync(source).size });
	}

	const manifest = {
		core: "script.cjs",
		stdlib: "script-stdlib.js",
		lazy: LAZY_CHUNKS.map((name) => "split/" + name + ".js"),
	};
	const manifestPath = path.join(shellPath, "app/src/main/assets/script.manifest.json");
	fs.writeFileSync(manifestPath, JSON.stringify(manifest, null, 2) + "\n");

	return { copied, missing, destRoot, manifestPath, manifest };
}
