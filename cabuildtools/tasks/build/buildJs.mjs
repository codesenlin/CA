import fs from "node:fs";
import path from "node:path";

/**
 * 只生成 JS 源码，不打包 APK/AAR。
 *
 * 产物：
 *   build/outputs/js/script.cjs
 *   build/outputs/js/script-stdlib.js
 *   build/outputs/js/script.manifest.json
 *   build/outputs/js/split/*.js
 *
 * 用法：
 *   node ./cabuildtools/main.mjs buildJs
 */
function copyTree(src, dst) {
	fs.mkdirSync(dst, { recursive: true });
	for (const entry of fs.readdirSync(src, { withFileTypes: true })) {
		const from = path.join(src, entry.name);
		const to = path.join(dst, entry.name);
		if (entry.isDirectory()) copyTree(from, to);
		else if (entry.isFile()) fs.copyFileSync(from, to);
	}
}

export default function (context) {
	const out = path.resolve("./build/outputs/js");
	return context
		.execute("getBuildConfig", ["debug", "stable", "default"])
		.then(context.task("getShellConfig"))
		.then(context.task("initDirectory", { "./build/": { "outputs/": ["js"] } }))
		.then(context.task("assembleSource"))
		.then(context.pipe("shellWriteScript"))
		.then(function () {
			const shellPath = context.shellConfig.shellPath;
			const assetsRoot = path.resolve(shellPath, "./app/src/main/assets");
			fs.mkdirSync(out, { recursive: true });
			for (const name of ["script.cjs", "script-stdlib.js", "script.manifest.json"]) {
				const src = path.join(assetsRoot, name);
				if (!fs.existsSync(src)) throw new Error("缺少 JS 产物: " + src);
				fs.copyFileSync(src, path.join(out, name));
			}
			const split = path.join(assetsRoot, "split");
			if (fs.existsSync(split)) copyTree(split, path.join(out, "split"));
			console.log("JS exported to: " + path.relative(process.cwd(), out));
		});
}

export const input = "cli";
