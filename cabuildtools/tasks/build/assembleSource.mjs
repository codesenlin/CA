import loader from "../../lib/loader-ast.mjs";
import postprocess from "../../lib/postprocess.mjs";
import buildKotlinJs from "./buildKotlinJs.mjs";
import kotlinData from "../../lib/kotlin-data.mjs";
import { createRequire } from "node:module";
const require = createRequire(import.meta.url);

// 启动壳已经迁到 Kotlin（src/bootstrap/Shell.kt），构建期不再有 modules/main.cjs。
// 这里只产出宿主需要的两样东西：
//   1. 最小 globalThis shim（Rhino 里 Kotlin/JS UMD 需要脚本级 globalThis）；
//   2. 一个显式的启动层调用，触发 CaKotlinBootstrap.start() -> Loader.load。
// Kotlin bundle 里的 Loader.fromFile（数据 JSON / BuildConfig）仍由 loader-ast 展开。
const KOTLIN_BUNDLE = "./build/outputs/kotlin-js/Internal.kotlin.cjs";
const HEADER = `//noinspection JSDuplicatedDeclaration
"ui";

let globalThis = this;
`;
const STARTUP = `
// 启动壳已在 Kotlin bundle 内部安装；这里进入异步装载阶段。
CaKotlinBootstrap.start();
`;

export default function (context, args) {
	buildKotlinJs();
	kotlinData(context);
	let result = loader.load(KOTLIN_BUNDLE, {
		buildConfig: context.buildConfig,
		// 更新源配置（config/update-sources.json），注入成核心里的 UpdateSources
		updateSources: require("../../../config/update-sources.json")
	}, "utf-8", {transformAsync: true});
	// 直接以 Kotlin bundle 为构建根，路径与旧 modules/main.cjs 的 fromFile 目标一致。
	result = HEADER + result + STARTUP;
	// AST 加载器是逐文件处理的，压缩/日期替换要在拼装结果上统一做一次
	result = postprocess(result, context.buildConfig);
	// caclib 是在线源工程，不参与打包：占位符替换成空数组
	result = result.replace('"__BUILTIN_LIBS__"', "[]");
	return result;
}
