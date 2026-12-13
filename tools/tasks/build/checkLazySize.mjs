import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { LAZY_CHUNKS, chunkSourcePath } from "../../lib/lazyAssets.mjs";

/**
 * lazy chunk 大小检查 —— 未来 Rhino dex 预编译的切块红线。
 *
 * Rhino 的 ClassCompiler 把整段源码写进常量池 UTF-8 项，硬上限 65,535 B；
 * 超过就需要再拆块（参见 docs/lazy-build-pipeline.md）。本模块是构建期/手工
 * 检查的共同实现，只读 split/ 产物，不修改任何文件。
 *
 * 用法：
 *   import { checkLazySizes } from "./checkLazySize.mjs";
 *   checkLazySizes();                       // 打印表格 + 超限/缺失
 *   checkLazySizes({ limit: 65535, quiet: true });
 *
 *   node ./cabuildtools/tasks/build/checkLazySize.mjs          # 独立检查（超限返回码 1）
 */

/** Rhino ClassCompiler / dex 预编译的目标上限（字节）。 */
export const LAZY_CHUNK_LIMIT = 65535;

export function checkLazySizes(options = {}) {
	const repoRoot = options.repoRoot || process.cwd();
	const limit = options.limit || LAZY_CHUNK_LIMIT;
	const quiet = !!options.quiet;
	const rows = [];
	let max = { name: null, bytes: 0 };
	const missing = [];
	const overLimit = [];

	for (const name of LAZY_CHUNKS) {
		const file = chunkSourcePath(repoRoot, name);
		if (!fs.existsSync(file)) {
			missing.push(name);
			rows.push({ name, bytes: null, over: false });
			continue;
		}
		const bytes = fs.statSync(file).size;
		const over = bytes > limit;
		rows.push({ name, bytes, over });
		if (bytes > max.bytes) max = { name, bytes };
		if (over) overLimit.push({ name, bytes });
	}

	if (!quiet) {
		const width = rows.reduce((w, row) => Math.max(w, row.name.length), 0);
		console.log("lazy chunk 大小（上限 " + limit + " B）：");
		for (const row of rows) {
			const size = row.bytes === null ? "缺失" : String(row.bytes).padStart(7) + " B";
			const mark = row.bytes === null ? "  MISSING" : row.over ? "  OVER" : "";
			console.log("  " + row.name.padEnd(width) + "  " + size + mark);
		}
		if (max.name) console.log("  最大: " + max.name + " " + max.bytes + " B");
		if (overLimit.length) {
			console.log(
				"WARN lazy chunk 超过 64 KiB（需再切块，否则无法进 Rhino dex 预编译）: " +
					overLimit.map((item) => item.name + "=" + item.bytes + "B").join(", ")
			);
		} else if (!missing.length) {
			console.log("OK 全部 " + rows.length + " 块 <= " + limit + " B");
		}
		if (missing.length) console.log("WARN 缺产物（未参与大小检查）: " + missing.join(", "));
	}

	return { rows, max, limit, missing, overLimit };
}

const invokedDirectly =
	process.argv[1] && path.resolve(process.argv[1]) === path.resolve(fileURLToPath(import.meta.url));
if (invokedDirectly) {
	const result = checkLazySizes();
	// 独立运行时把超限视为检查失败，方便脚本/CI 当门禁用。
	process.exitCode = result.overLimit.length ? 1 : 0;
}
