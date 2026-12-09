import fs from "node:fs";
import path from "node:path";
import { LAZY_CHUNKS, syncLazyAssets } from "../../lib/lazyAssets.mjs";

export default function (context, args) {
	const script = path.resolve(context.shellConfig.shellPath, "./app/src/main/assets/script.cjs");
	fs.writeFileSync(script, args[0]);
	// 多脚本启动入口：core 仍是完整 script.cjs，lazy chunk 见 cabuildtools/lib/lazyAssets.mjs。
	// 共享 Kotlin stdlib：native 以 fake module/exports 载入后挂到全局。
	// 注意用 build 目录里的 compileSync 产物，不能用 dist 的 library distribution。
	const stdlib = path.resolve(context.shellConfig.shellPath, "./app/src/main/assets/script-stdlib.js");
	const stdlibSource = path.resolve(process.cwd(), "build/ca-kotlin/js/packages/ca-kotlin/kotlin/kotlin-kotlin-stdlib.js");
	if (fs.existsSync(stdlibSource)) fs.copyFileSync(stdlibSource, stdlib);

	// 11 个 lazy chunk 复制进 assets/split；manifest 顺序固定，缺块只告警。
	const result = syncLazyAssets({ shellPath: context.shellConfig.shellPath });
	console.log("lazy assets: " + result.copied.length + "/" + LAZY_CHUNKS.length + " -> " + result.destRoot);
	console.log("script manifest: " + result.manifestPath + " (lazy=" + LAZY_CHUNKS.length + ")");
	if (result.missing.length) {
		console.log("WARN lazy chunk 缺失（manifest 仍按完整顺序登记，运行时会逐块 try/catch）: " + result.missing.join(", "));
	}
}
