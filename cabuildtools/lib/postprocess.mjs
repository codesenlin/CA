/**
 * 构建产物后处理。
 *
 * AST 加载器逐文件处理并重新生成代码，旧的逐文件 postprocessor 会被排版回去，
 * 且 {DATE} 等处理会失效。现在所有构建产物的压缩/日期替换统一在这里执行一次，
 * 不再依赖 main.js / G.js / builtinData.js / intl/index.js 里的旧 LOADER 块。
 *
 * 压缩改用 terser 的 minify_sync：只去空白/注释，不压缩、不改名。
 * 旧的 jsmin 在 `/^\//` 这类正则字面量上会错误截断产物（CACore 的
 * caTestSlashJs 就会命中），导致 release 脚本尾部的启动调用直接丢失；
 * terser 走“解析 -> 重新打印”，语义不变，也保留 Rhino 依赖的标识符、
 * 函数名与 eval 字符串。
 */
import { minify_sync } from "terser";

function minify(source) {
	const result = minify_sync(source, {
		// 只做排版压缩：改写表达式或改名都可能影响 Rhino 里的 eval/toString/fn.length
		compress: false,
		mangle: false,
		format: { comments: false, ascii_only: false }
	});
	if (typeof result.code !== "string") {
		throw new Error("terser 未生成代码" + (result.error ? ": " + result.error.message : ""));
	}
	return result.code;
}

export default function postprocess(source, buildConfig) {
	const variants = buildConfig.variants;
	if (variants === "release") {
		return minify(source)
			.replace(/\{DATE\}/g, buildConfig.date)
			.replace(/^\s+/, "")
			.replace(/^"ui";\n?/, "")
			.replace(/CA\.RELEASE/g, "true");
	}
	if (variants === "snapshot") {
		return source.replace(/\{DATE\}/g, "S" + buildConfig.date);
	}
	if (/^(beta|dev|canary)$/.test(variants)) {
		return minify(source)
			.replace(/\{DATE\}/g, buildConfig.date)
			.replace(/^\s+/, "");
	}
	if (variants === "debug") {
		return source.replace(/\{DATE\}/g, buildConfig.date);
	}
	return source;
};
