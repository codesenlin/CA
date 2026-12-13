/**
 * 24 块 lazy chunk 完整性 / 缺块降级测试（Node vm，无设备依赖）
 * 运行: node tools/tests/lazy-integrity.test.mjs
 *
 * 背景：
 *   - 主包 `script.cjs` 装好 CA 启动占位（CA.kt 的 installCaStartup / installCaLazy），
 *     之后 ScriptManager 才按 manifest 顺序逐块执行 `split/<name>.js`；
 *   - 真机只验证“全部 loaded”，缺块组合、安装期异常、公开 API 面没有永久回归；
 *   - 本套件用共享 stdlib 在 Node vm 里复刻这条加载链：先摆一份与 CA.kt 等价的
 *     启动占位，再按 LAZY_CHUNKS 顺序执行每个 UMD 的 browser 分支（main() 即安装）。
 *
 * 覆盖：
 *   1) 全量加载：24 块按 manifest 顺序安装不抛异常，关键 API / 页面注册 / __lazy 桥齐全；
 *   2) 逐块缺块矩阵（24 块）：省略任意一块，其余 23 块安装期不抛异常，
 *      被省略块的公开 API 退化为启动占位（可调用、toast/空实现）而不是把别的块带崩；
 *   3) 分组缺块（intellisense / library / settings / batch / assist / extra）同上；
 *   4) 无启动占位的裸宿主自检：CA={} 时任意缺块组合也不得在安装期抛异常。
 *      这是防御性检查（真实启动链一定先装占位），暴露 chunk 对宿主 stub 的硬依赖。
 *
 * 不覆盖（见 docs/integration.md 第 12 节）：
 *   - 真实 UI 点击路径（补全输入、打开管理界面、弹窗）；
 *   - Rhino/LockClasses 的锁定语义（Node 是 V8，idlist 覆盖 showDonateDialog 等行为
 *     与 Rhino 不完全一致，见 docs）；
 *   - jar/ClassCompiler、DAX（由 build-lazy-all.mjs 与真机套件覆盖）。
 *
 * 产物依赖：split/<chunk>/<chunk>.js + 共享 stdlib（build/ca-kotlin/js/...）。
 * 缺产物时默认 SKIP（exit 0）；传 --require-artifacts（或 CA_LAZY_TEST_REQUIRE=1）
 * 改为失败，用于 CI / 发版前门禁。
 */

import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import assert from "node:assert";
import process from "node:process";
import { fileURLToPath } from "node:url";
import { LAZY_CHUNKS, chunkSourcePath } from "../lib/lazyAssets.mjs";

const REPO_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
const REQUIRE_ARTIFACTS =
	process.argv.includes("--require-artifacts") || process.env.CA_LAZY_TEST_REQUIRE === "1";

const STDLIB_CANDIDATES = [
	"build/ca-kotlin/js/packages/ca-kotlin/kotlin/kotlin-kotlin-stdlib.js",
	"build/ca-kotlin/compileSync/js/main/productionExecutable/kotlin/kotlin-kotlin-stdlib.js",
];

// ───────────────────────────── 通用小工具 ─────────────────────────────

function fail(failures, message) {
	failures.push(message);
}

function typeName(value) {
	return value === null ? "null" : Array.isArray(value) ? "array" : typeof value;
}

function readText(relPath) {
	return fs.readFileSync(path.join(REPO_ROOT, relPath), "utf8");
}

function isStub(value) {
	return typeof value === "function" && value.__caStub === true;
}

/**
 * 从 Kotlin 源码的指定函数体里抽取 `<recv>.<name> =` 的赋值键。
 *
 * 用来让测试里的“启动占位”跟 CA.kt / CALibraryCore.kt / CALibraryModule.kt 保持同步：
 * 源码新增/改名一个占位键，scaffold 自动跟上；抽取不到函数时直接让测试失败，
 * 不允许静默退化成空壳。
 */
function extractAssignedKeys(source, functionName, receiver) {
	const head = source.search(new RegExp(`fun\\s+${functionName}\\s*\\(`));
	if (head < 0) throw new Error(`源码里找不到函数 ${functionName}`);
	const open = source.indexOf("{", head);
	if (open < 0) throw new Error(`函数 ${functionName} 没有函数体`);
	let depth = 0;
	let close = -1;
	for (let i = open; i < source.length; i++) {
		const ch = source[i];
		if (ch === "{") depth++;
		else if (ch === "}") {
			depth--;
			if (depth === 0) {
				close = i;
				break;
			}
		}
	}
	if (close < 0) throw new Error(`函数 ${functionName} 的函数体没闭合`);
	const body = source.slice(open + 1, close);
	const re = new RegExp(`(?:^|[^A-Za-z0-9_$])${receiver}\\.([A-Za-z_$][\\w$]*)\\s*=`, "g");
	return [...new Set([...body.matchAll(re)].map((m) => m[1]))];
}

// ───────────────────────────── 启动占位（CA.kt 等价物） ─────────────────────────────

/**
 * 与 CA.kt 启动期一致的占位语义：缺块时被调用只 toast “模块尚未加载：X”，
 * 不抛异常；少数占位有返回值语义（见 STUB_RETURNS）。
 *
 * 名单只用于“被省略块的 API 仍可调用”的断言；键的完整性由上面源码抽取保证。
 */
const TOAST_STUBS = new Set([
	// settings
	"showSettings",
	"importSettings",
	"exportSettings",
	"manageErrors",
	"listErrors",
	"showFCS",
	"hideFCS",
	"showCustomExpression",
	"showCustomExpEdit",
	"performPaste",
	"showPaste",
	"hidePaste",
	"showPasteDelaySet",
	// favorite
	"showFavEditDialog",
	"showAssist",
	"showHistoryEdit",
	"showFavoriteEdit",
	// batch
	"showBatchBuilder",
	"showActions",
	// agreement
	"showActionEdit",
	"showAgreement",
	"showAgreementSync",
	// assist 启动占位里仅编辑器入口会 toast（见 CA.kt buildCaAssistStub）
	"editParamDialog",
	"editParamJSON",
	"editParamPosition",
	"editParamSelector",
	"editComponent",
	"chooseCommand",
	"choosePatterns",
	// library UI 占位
	"showSourceMan",
	"showLibraryMan",
	"showOnlineLib",
	"showModeChooser",
	"showManageBgImage",
	"showIconChooser",
]);

const STUB_RETURNS = {
	smallVMaker: () => null,
	getParamType: () => "文本",
	formatPattern: () => "",
	getPatternDescription: () => "",
	isMinecraftTextbox: () => false,
	buildIDList: (_CA, list) => list,
	filterIDList: (_CA, texts) => texts,
	idListCachePath: () => "",
	idListCacheKey: () => "",
	loadIDListDiskCache: () => null,
	getTip: () => "",
	hasFeature: () => false,
	customIcon: (CA, _path, size) =>
		CA.Icon && typeof CA.Icon.default === "function" ? CA.Icon.default(size) : null,
	createParamTable: (_CA, table) => table,
	createParamRow: (_CA, _text, view) => view,
	createParamTextbox: (_CA, options) => options,
	createVariableSelector: () => null,
};

const NON_FUNCTION_STUBS = new Set([
	"active",
	"Features",
	"SpecialTips",
	"Actions",
	"BatchPattern",
	"PluginMenu",
	"PluginExpression",
	"library",
	"inner",
	"cache",
	"sourceInfoCache",
	"loadingStatus",
	"currentLoadingLibrary",
	"builtinLibs",
]);

/** 启动期 Features 的四个键（CALibraryCore.kt caBuildFeatures）。 */
const FEATURE_KEYS = ["enableCommand", "enableCommandBlock", "enableLocalCoord", "version_1_1"];

let STUB_SOURCE = null;

function stubSource() {
	if (STUB_SOURCE) return STUB_SOURCE;
	const caKt = readText("src/jsMain/kotlin/ca/kotlin/ca/CA.kt");
	const libraryCoreKt = readText("src/jsMain/kotlin/ca/kotlin/ca/library/CALibraryCore.kt");
	const libraryModuleKt = readText("src/jsMain/kotlin/ca/kotlin/ca/library/CALibraryModule.kt");
	STUB_SOURCE = {
		assist: extractAssignedKeys(caKt, "buildCaAssistStub", "asApi"),
		settings: extractAssignedKeys(caKt, "installCaSettingsStub", "api"),
		favorite: extractAssignedKeys(caKt, "installCaFavoriteStub", "api"),
		idlist: extractAssignedKeys(caKt, "installCaIdListStub", "api"),
		batch: extractAssignedKeys(caKt, "installCaBatchStub", "api"),
		agreement: extractAssignedKeys(caKt, "installCaAgreementStub", "api"),
		intellisense: extractAssignedKeys(caKt, "buildCaIntelliSenseStub", "isApi"),
		libraryUi: extractAssignedKeys(libraryCoreKt, "installCaLibraryStub", "api"),
		libraryModule: extractAssignedKeys(libraryModuleKt, "buildCaLibraryModule", "libApi"),
	};
	for (const [name, keys] of Object.entries(STUB_SOURCE)) {
		if (!keys.length) throw new Error(`启动占位抽取为空：${name}`);
	}
	return STUB_SOURCE;
}

function makeStub(name, CA, toast) {
	if (TOAST_STUBS.has(name)) {
		const fn = function caStartupStub() {
			toast(`模块尚未加载：${name}`);
			return undefined;
		};
		fn.__caStub = true;
		return fn;
	}
	const impl = STUB_RETURNS[name];
	const fn = function caStartupStub(...args) {
		return impl ? impl(CA, ...args) : undefined;
	};
	fn.__caStub = true;
	return fn;
}

/**
 * 复刻 installCaStartup + installCaLazy 之后的 CA 状态（主包启动链的等价物）。
 *
 * 注意：这里不是“为了测试通过而放宽”的宽松代理 —— 它按 CA.kt 的占位键逐项生成，
 * 任何缺块场景下 chunk 能看到的 API 面与真机启动后一致。
 */
function buildStartupScaffold(toast) {
	const keys = stubSource();
	const CA = {};

	// CA.Assist：buildCaAssistStub，assist-core 加载后会整体替换。
	const assist = {};
	for (const key of keys.assist) {
		if (key === "active") continue;
		assist[key] = makeStub(key, CA, toast);
	}
	assist.active = false;
	CA.Assist = assist;

	// settings / favorite / idlist / batch / agreement：平铺在 CA 上。
	for (const group of ["settings", "favorite", "idlist", "batch", "agreement"]) {
		for (const key of keys[group]) {
			if (NON_FUNCTION_STUBS.has(key) || key in CA) continue;
			CA[key] = makeStub(key, CA, toast);
		}
	}
	CA.Features = Object.fromEntries(FEATURE_KEYS.map((key) => [key, { flag: 0 }]));
	CA.SpecialTips = [];
	CA.Actions = [];
	CA.BatchPattern = {};
	CA.PluginMenu = [];
	CA.PluginExpression = [];
	CA.hasFeature = STUB_RETURNS.hasFeature;
	CA.checkFeatures = function caStartupStub() {};

	// CA.Library：buildCaLibraryModule + installCaLibraryStub + installCaLibraryCore。
	const library = {
		inner: {},
		cache: {},
		sourceInfoCache: {},
		loadingStatus: null,
		currentLoadingLibrary: null,
		builtinLibs: "",
		__lazy: { menus: null, donate: null },
	};
	for (const key of keys.libraryModule) {
		if (NON_FUNCTION_STUBS.has(key) || key in library) continue;
		library[key] = makeStub(key, CA, toast);
	}
	CA.Library = library;

	// 启动期 library UI 占位（installCaLibraryStub）。
	for (const key of keys.libraryUi) {
		if (!(key in CA)) CA[key] = makeStub(key, CA, toast);
	}

	// CA.Icon 由 installCaLibraryCore 建立；customIcon 占位会退回 Icon.default。
	CA.Icon = {
		default: function caStartupIconDefault() { return {}; },
		default_old: function caStartupIconDefaultOld() { return {}; },
	};

	// CA.IntelliSense：buildCaIntelliSenseStub，三块都在同一对象上原地补方法。
	const intelliSense = {};
	for (const key of keys.intellisense) {
		if (key === "library") continue;
		intelliSense[key] = makeStub(key, CA, toast);
	}
	intelliSense.library = null;
	CA.IntelliSense = intelliSense;

	return CA;
}

// ───────────────────────────── 每块安装面（真机行为基线） ─────────────────────────────

const SURFACES = {
	"intellisense-core": {
		intelliSense: [
			"apply", "callDelay", "proc", "procCmd", "procParams", "getParamTag",
			"procSelector", "procPosition", "matchString", "assistJSON",
		],
	},
	"intellisense-param": { intelliSense: ["matchParam"] },
	"intellisense-ui": {
		intelliSense: [
			"show", "hide", "showHelp", "showMoreUsage", "getParserCompletions",
			"isSelectorComplete", "parseSelectorPath", "getSelectorParamCompletions",
			"getSchemaByContext", "removeKeysFromSchema",
		],
	},
	"library-menus": { lazyMenus: ["contextMenu", "itemMenu", "enabledMenu", "disabledMenu", "errMenu"] },
	"library-man": { root: ["showSourceMan", "showLibraryMan"] },
	"library-views": {
		root: [
			"showOnlineLib", "showModeChooser", "showManageBgImage", "showIconChooser",
			"customIcon", "drawQRCode",
		],
		lazyDonate: true,
	},
	"assist-core": {
		assist: [
			"show", "hide", "refreshCommand", "paramAdapter", "editParam", "editParamEnum",
			"editParamDialog", "editParamJSON", "editParamPosition", "editParamSelector",
			"smallVMaker", "smallVBinder", "getParamType", "formatPattern",
			"getPatternDescription", "chooseCommand", "choosePatterns", "editComponent",
		],
	},
	"assist-dialog": { assist: ["editParamDialog", "editParamJSON"] },
	"assist-geo": { assist: ["editParamPosition", "editParamSelector"] },
	"assist-component": { assist: ["editComponent"] },
	"settings-core": {
		root: [
			"showSettings", "resetGUI", "importSettings", "exportSettings", "manageErrors",
			"listErrors", "showFCS", "hideFCS", "showCustomExpression", "showCustomExpEdit",
			"isMinecraftTextbox", "performPaste", "showPaste", "hidePaste", "showPasteDelaySet",
		],
	},
	"settings-about": { pages: ["about"] },
	"settings-performance": { pages: ["performance"] },
	"settings-appearance-intellisense": { pages: ["appearance", "intellisense"] },
	"settings-userdata-io": {
		root: ["importSettings", "exportSettings", "manageErrors", "listErrors"],
		pages: ["userdata"],
	},
	"settings-fcs-custom": {
		root: ["showFCS", "hideFCS", "showCustomExpression", "showCustomExpEdit"],
	},
	"settings-paste": {
		root: ["isMinecraftTextbox", "performPaste", "showPaste", "hidePaste", "showPasteDelaySet"],
	},
	"favorite-core": { root: ["showFavEditDialog", "showAssist", "hideAssist", "showHistoryEdit"] },
	"favorite-fav": { root: ["showFavoriteEdit", "performExit"] },
	idlist: {
		root: [
			"checkFeatures", "hasFeature", "drawQRCode", "chooseIDList", "buildIDList",
			"idListCachePath", "idListCacheKey", "loadIDListDiskCache", "saveIDListDiskCache",
			"prewarmIDList", "filterIDList", "showIDList", "getTip",
		],
		features: true,
		specialTips: true,
	},
	"batch-core": {
		root: [
			"getTip", "createParamTable", "createParamRow", "createParamTextbox",
			"createVariableSelector", "showActions",
		],
		specialTips: true,
		pluginMenus: true,
	},
	"batch-pattern": { batchPattern: true },
	"batch-builder": { root: ["showBatchBuilder"] },
	agreement: { root: ["showActions", "showActionEdit", "showAgreement", "showAgreementSync"], actions: true },
};

const SETTINGS_PAGE_CHUNKS = [
	"settings-about",
	"settings-performance",
	"settings-appearance-intellisense",
	"settings-userdata-io",
];

const GROUP_OMISSIONS = [
	{ name: "intellisense ×3", omit: ["intellisense-core", "intellisense-param", "intellisense-ui"] },
	{ name: "library ×3", omit: ["library-menus", "library-man", "library-views"] },
	{ name: "settings ×7", omit: [
		"settings-core", "settings-about", "settings-performance",
		"settings-appearance-intellisense", "settings-userdata-io",
		"settings-fcs-custom", "settings-paste",
	] },
	{ name: "batch ×3", omit: ["batch-core", "batch-pattern", "batch-builder"] },
	{ name: "assist ×4", omit: ["assist-core", "assist-dialog", "assist-geo", "assist-component"] },
	{ name: "favorite/idlist/agreement", omit: ["favorite-core", "favorite-fav", "idlist", "agreement"] },
];

// ───────────────────────────── 断言 ─────────────────────────────

function surfaceProblems(CA, sandbox, chunk, failures) {
	const spec = SURFACES[chunk];
	if (!spec) {
		fail(failures, `${chunk}: 测试表 SURFACES 缺少该块`);
		return;
	}
	for (const key of spec.root || []) {
		if (typeof CA[key] !== "function") {
			fail(failures, `${chunk}: CA.${key} 缺失或不是 function（实际 ${typeName(CA[key])}）`);
		}
	}
	for (const key of spec.assist || []) {
		if (!CA.Assist || typeof CA.Assist[key] !== "function") {
			fail(failures, `${chunk}: CA.Assist.${key} 缺失或不是 function`);
		}
	}
	for (const key of spec.intelliSense || []) {
		if (!CA.IntelliSense || typeof CA.IntelliSense[key] !== "function") {
			fail(failures, `${chunk}: CA.IntelliSense.${key} 缺失或不是 function`);
		}
	}
	for (const page of spec.pages || []) {
		const pages = sandbox.CaSettings && sandbox.CaSettings.pages;
		if (!pages || typeof pages[page] !== "function") {
			fail(failures, `${chunk}: CaSettings.pages.${page} 未注册`);
		}
	}
	for (const key of spec.lazyMenus || []) {
		const menus = CA.Library && CA.Library.__lazy && CA.Library.__lazy.menus;
		if (!menus || typeof menus[key] !== "function") {
			fail(failures, `${chunk}: Library.__lazy.menus.${key} 缺失或不是 function`);
		}
	}
	if (spec.lazyDonate) {
		const lazy = CA.Library && CA.Library.__lazy;
		if (!lazy || typeof lazy.donate !== "function") {
			fail(failures, `${chunk}: Library.__lazy.donate 缺失或不是 function`);
		}
	}
	if (spec.features && (!CA.Features || typeof CA.Features !== "object")) {
		fail(failures, `${chunk}: CA.Features 缺失或不是 object`);
	}
	if (spec.specialTips && !Array.isArray(CA.SpecialTips)) {
		fail(failures, `${chunk}: CA.SpecialTips 缺失或不是 array`);
	}
	if (spec.pluginMenus) {
		if (!Array.isArray(CA.PluginMenu)) fail(failures, `${chunk}: CA.PluginMenu 不是 array`);
		if (!Array.isArray(CA.PluginExpression)) fail(failures, `${chunk}: CA.PluginExpression 不是 array`);
	}
	if (spec.actions && (!CA.Actions || typeof CA.Actions !== "object")) {
		fail(failures, `${chunk}: CA.Actions 缺失或不是 object`);
	}
	if (spec.batchPattern) {
		if (!CA.BatchPattern || typeof CA.BatchPattern !== "object" || Array.isArray(CA.BatchPattern)) {
			fail(failures, `${chunk}: CA.BatchPattern 缺失或不是 object`);
		} else if (Object.keys(CA.BatchPattern).length === 0) {
			fail(failures, `${chunk}: CA.BatchPattern 为空（pattern 块没装上）`);
		}
	}
}

/**
 * 省略某块后，该块独有的 API 应仍可安全调用：
 *   - 启动占位：toast “模块尚未加载：X” 或返回约定的降级值；
 *   - assist 跨块编辑器：assist-core 里的 “参数编辑器尚未加载（X）” 占位；
 *   - settings 页面：注册表里没有该页面。
 */
const DEGRADE_CHECKS = {
	"intellisense-core"(CA) {
		assert.equal(CA.IntelliSense, this.snapshot.IntelliSense, "IntelliSense 对象身份被换掉");
		assert.equal(CA.IntelliSense.proc("x"), undefined, "缺 core 时 proc 应退化为空实现");
	},
	"intellisense-param"(CA) {
		assert.equal(CA.IntelliSense.matchParam("x", [], []), undefined, "缺 param 时 matchParam 应退化为空实现");
	},
	"intellisense-ui"(CA) {
		assert.equal(CA.IntelliSense.show({}), undefined, "缺 ui 时 show 应退化为空实现");
	},
	"library-menus"(CA) {
		assert.equal(CA.Library.__lazy.menus, null, "缺 menus 时 __lazy.menus 应为 null");
	},
	"library-man"(CA, sandbox) {
		CA.showLibraryMan({});
		assert.ok(sandbox.__toasts.some((t) => t.includes("showLibraryMan")), "缺 man 时应 toast 提示 showLibraryMan");
	},
	"library-views"(CA, sandbox) {
		assert.equal(CA.Library.__lazy.donate, null, "缺 views 时 __lazy.donate 应为 null");
		CA.showOnlineLib({});
		assert.ok(sandbox.__toasts.some((t) => t.includes("showOnlineLib")), "缺 views 时应 toast 提示 showOnlineLib");
	},
	"assist-core"(CA, sandbox) {
		assert.equal(CA.Assist, this.snapshot.Assist, "缺 core 时 Assist 应保持启动占位对象");
		assert.equal(CA.Assist.active, false, "缺 core 时 Assist.active 应保持 false");
		CA.Assist.chooseCommand({}, false);
		assert.ok(sandbox.__toasts.some((t) => t.includes("chooseCommand")), "缺 core 时应 toast 提示 chooseCommand");
	},
	"assist-dialog"(CA, sandbox) {
		CA.Assist.editParamDialog(null, null, null, null);
		assert.ok(sandbox.__toasts.some((t) => t.includes("editParamDialog")), "缺 dialog 时应提示 editParamDialog 未加载");
	},
	"assist-geo"(CA, sandbox) {
		CA.Assist.editParamPosition(null, null, null, null);
		assert.ok(sandbox.__toasts.some((t) => t.includes("editParamPosition")), "缺 geo 时应提示 editParamPosition 未加载");
	},
	"assist-component"(CA, sandbox) {
		CA.Assist.editComponent(null, null, null, null);
		assert.ok(sandbox.__toasts.some((t) => t.includes("editComponent")), "缺 component 时应提示 editComponent 未加载");
	},
	"settings-core"(CA, sandbox) {
		CA.showSettings();
		assert.ok(sandbox.__toasts.some((t) => t.includes("showSettings")), "缺 settings-core 时应 toast 提示 showSettings");
	},
	"settings-about"(CA, sandbox) {
		assert.equal(sandbox.CaSettings.pages.about, undefined, "缺 about 时不应注册 about 页");
	},
	"settings-performance"(CA, sandbox) {
		assert.equal(sandbox.CaSettings.pages.performance, undefined, "缺 performance 时不应注册 performance 页");
	},
	"settings-appearance-intellisense"(CA, sandbox) {
		assert.equal(sandbox.CaSettings.pages.appearance, undefined, "缺 appearance 页");
		assert.equal(sandbox.CaSettings.pages.intellisense, undefined, "缺 intellisense 页");
	},
	"settings-userdata-io"(CA, sandbox) {
		CA.importSettings({});
		assert.ok(sandbox.__toasts.some((t) => /importSettings/.test(t)), "缺 userdata 时应提示 importSettings 未加载");
		assert.equal(sandbox.CaSettings.pages.userdata, undefined, "缺 userdata 时不应注册 userdata 页");
	},
	"settings-fcs-custom"(CA, sandbox) {
		CA.showFCS(true);
		assert.ok(sandbox.__toasts.some((t) => t.includes("showFCS")), "缺 fcs-custom 时应提示 showFCS 未加载");
	},
	"settings-paste"(CA, sandbox) {
		CA.showPaste();
		assert.ok(sandbox.__toasts.some((t) => t.includes("showPaste")), "缺 paste 时应提示 showPaste 未加载");
	},
	"favorite-core"(CA, sandbox) {
		CA.showFavEditDialog({}, {});
		assert.ok(sandbox.__toasts.some((t) => t.includes("showFavEditDialog")), "缺 favorite-core 时应提示");
	},
	"favorite-fav"(CA, sandbox) {
		CA.showFavoriteEdit(null, null, null);
		assert.ok(sandbox.__toasts.some((t) => t.includes("showFavoriteEdit")), "缺 favorite-fav 时应提示");
	},
	idlist(CA, sandbox) {
		const list = [1, 2];
		assert.deepEqual(CA.buildIDList(list), list, "缺 idlist 时 buildIDList 应退化为原样返回");
		assert.equal(CA.chooseIDList(() => {}), undefined, "缺 idlist 时 chooseIDList 应退化为空实现");
		assert.equal(CA.Features, this.snapshot.Features, "缺 idlist 时 Features 应保持启动期对象");
	},
	"batch-core"(CA) {
		const table = {};
		assert.equal(CA.createParamTable(table), table, "缺 batch-core 时 createParamTable 应退化为原样返回");
		assert.equal(CA.PluginMenu, this.snapshot.PluginMenu, "缺 batch-core 时 PluginMenu 应保持空数组");
	},
	"batch-pattern"(CA) {
		assert.equal(CA.BatchPattern, this.snapshot.BatchPattern, "缺 batch-pattern 时 BatchPattern 应保持启动占位");
		assert.equal(Object.keys(CA.BatchPattern).length, 0, "缺 batch-pattern 时 BatchPattern 应为空对象");
	},
	"batch-builder"(CA, sandbox) {
		CA.showBatchBuilder(null, null, null);
		assert.ok(sandbox.__toasts.some((t) => t.includes("showBatchBuilder")), "缺 builder 时应 toast 提示");
	},
	agreement(CA, sandbox) {
		CA.showAgreement(() => {});
		assert.ok(sandbox.__toasts.some((t) => t.includes("showAgreement")), "缺 agreement 时应 toast 提示");
		assert.equal(CA.Actions, this.snapshot.Actions, "缺 agreement 时 Actions 应保持启动期空数组");
	},
};

// ───────────────────────────── vm 加载 ─────────────────────────────

function loadArtifacts() {
	const stdlib = STDLIB_CANDIDATES.map((rel) => path.join(REPO_ROOT, rel)).find((p) => fs.existsSync(p));
	const missing = LAZY_CHUNKS.filter((name) => !fs.existsSync(chunkSourcePath(REPO_ROOT, name)));
	return { stdlib: stdlib || null, missing };
}

function compileScripts(stdlibPath) {
	const stdlibSource = fs.readFileSync(stdlibPath, "utf8");
	const stdlibWrapper =
		"(function(){var module={exports:{}};var exports=module.exports;\n" +
		stdlibSource +
		"\n;globalThis['kotlin-kotlin-stdlib']=module.exports;})()";
	const stdlibScript = new vm.Script(stdlibWrapper, { filename: "script-stdlib.js" });
	const chunkScripts = new Map();
	for (const name of LAZY_CHUNKS) {
		const source = fs.readFileSync(chunkSourcePath(REPO_ROOT, name), "utf8");
		chunkScripts.set(name, new vm.Script(source, { filename: name + ".js" }));
	}
	return { stdlibScript, chunkScripts };
}

function newSandbox() {
	const sandbox = {
		console: { log() {}, warn() {}, error() {} },
		__toasts: [],
	};
	sandbox.globalThis = sandbox;
	sandbox.Common = {
		toast(message) {
			sandbox.__toasts.push(String(message));
		},
	};
	return sandbox;
}

/**
 * 新开一个 vm 上下文，摆好启动占位（withScaffold）后按 manifest 顺序执行 chunk。
 * 返回每个失败块（安装期异常），不因为前一块失败就停止后续块 —— 与 ScriptManager
 * 的逐块 try/catch 一致。
 */
function runScenario(scripts, { omit = [], withScaffold = true } = {}) {
	const sandbox = newSandbox();
	const toast = (message) => sandbox.__toasts.push(String(message));
	let scaffold = null;
	if (withScaffold) {
		scaffold = buildStartupScaffold(toast);
		sandbox.CA = scaffold;
	} else {
		sandbox.CA = {};
	}
	const snapshot = {
		Assist: sandbox.CA.Assist,
		IntelliSense: sandbox.CA.IntelliSense,
		Library: sandbox.CA.Library,
		Features: sandbox.CA.Features,
		SpecialTips: sandbox.CA.SpecialTips,
		Actions: sandbox.CA.Actions,
		BatchPattern: sandbox.CA.BatchPattern,
		PluginMenu: sandbox.CA.PluginMenu,
	};
	const context = vm.createContext(sandbox);
	scripts.stdlibScript.runInContext(context);
	const omitSet = new Set(omit);
	const errors = [];
	const loaded = [];
	for (const name of LAZY_CHUNKS) {
		if (omitSet.has(name)) continue;
		try {
			scripts.chunkScripts.get(name).runInContext(context);
			loaded.push(name);
		} catch (err) {
			errors.push({ name, err });
		}
	}
	return { sandbox, context, CA: sandbox.CA, scaffold, snapshot, loaded, errors, toasts: sandbox.__toasts };
}

function reportErrors(failures, label, errors) {
	for (const { name, err } of errors) {
		const detail = (err && (err.stack || err.message)) || String(err);
		fail(failures, `${label}: ${name} 安装抛异常：${detail.split("\n").slice(0, 3).join(" | ")}`);
	}
}

// ───────────────────────────── 测试：全量 ─────────────────────────────

function testFullLoad(scripts, failures) {
	console.log(`\n[1/4] 全量加载（${LAZY_CHUNKS.length} 块，manifest 顺序）`);
	const scenario = runScenario(scripts);
	const { CA, sandbox, snapshot, errors } = scenario;
	reportErrors(failures, "全量", errors);
	if (errors.length) return;

	for (const chunk of LAZY_CHUNKS) surfaceProblems(CA, sandbox, chunk, failures);

	// 启动占位是“原地补 / 整体替换”两类，身份变化本身是契约的一部分。
	if (CA.IntelliSense !== snapshot.IntelliSense) {
		fail(failures, "全量: CA.IntelliSense 应保持启动占位对象身份（三块原地补方法）");
	}
	if (!CA.IntelliSense || CA.IntelliSense.UNINITIALIZED !== 0 || CA.IntelliSense.COMMAND_WITH_PATTERN !== 2) {
		fail(failures, "全量: IntelliSense 状态常量未安装（core 块没生效）");
	}
	if (CA.Assist === snapshot.Assist) {
		fail(failures, "全量: CA.Assist 应被 assist-core 换成完整门面");
	}
	if (!CA.Assist || typeof CA.Assist.active !== "boolean") {
		fail(failures, "全量: CA.Assist.active 缺失或不是 boolean");
	}
	if (CA.Library !== snapshot.Library) {
		fail(failures, "全量: CA.Library 身份不应被 chunk 替换");
	}
	const lazy = CA.Library && CA.Library.__lazy;
	if (!lazy || typeof lazy.donate !== "function") {
		fail(failures, "全量: Library.__lazy.donate 缺失");
	}
	for (const manager of ["initLibrary", "loadBuiltinLibraries", "addLibrary", "loadLibrary", "checkPackVer"]) {
		if (typeof CA.Library[manager] !== "function" || CA.Library[manager] !== snapshot.Library[manager]) {
			fail(failures, `全量: Library manager ${manager} 被 chunk 覆盖或丢失`);
		}
	}
	const pages = sandbox.CaSettings && sandbox.CaSettings.pages;
	const wantPages = ["about", "performance", "appearance", "intellisense", "userdata"];
	for (const page of wantPages) {
		if (!pages || typeof pages[page] !== "function") fail(failures, `全量: 设置页 ${page} 未注册`);
	}
	if (!Array.isArray(CA.SpecialTips) || CA.SpecialTips.length === 0) {
		fail(failures, "全量: SpecialTips 应为非空数组（batch-core/idlist）");
	}
	if (Object.keys(CA.Actions || {}).length === 0) {
		fail(failures, "全量: Actions 动作表为空（agreement 没生效）");
	}
	for (const key of FEATURE_KEYS) {
		if (!CA.Features || !CA.Features[key]) fail(failures, `全量: Features.${key} 缺失`);
	}
	if (typeof CA.Icon.default !== "function" || typeof CA.Icon.default_old !== "function") {
		fail(failures, "全量: Icon.default / default_old 缺失");
	}
	if (typeof CA.showDonateDialog !== "function") {
		fail(failures, "全量: showDonateDialog 缺失");
	}
	if (failures.length === 0) console.log("  ✓ 24 块安装完成，关键 API / 页面 / __lazy 桥齐全");
}

// ───────────────────────────── 测试：逐块缺块 ─────────────────────────────

function testMissingMatrix(scripts, failures) {
	console.log(`\n[2/4] 逐块缺块矩阵（${LAZY_CHUNKS.length} 个场景）`);
	let ok = 0;
	const before = failures.length;
	for (const omitted of LAZY_CHUNKS) {
		const scenario = runScenario(scripts, { omit: [omitted] });
		const local = [];
		reportErrors(local, `缺 ${omitted}`, scenario.errors);
		for (const chunk of scenario.loaded) surfaceProblems(scenario.CA, scenario.sandbox, chunk, local);
		const check = DEGRADE_CHECKS[omitted];
		if (!check) {
			local.push(`缺 ${omitted}: 测试表 DEGRADE_CHECKS 缺少该块`);
		} else {
			try {
				check.call(scenario, scenario.CA, scenario.sandbox);
			} catch (err) {
				local.push(`缺 ${omitted}: 降级断言失败：${(err && err.message) || err}`);
			}
		}
		if (local.length) {
			for (const message of local) fail(failures, message);
			console.log(`  ✗ 缺 ${omitted}：${local.length} 项`);
		} else {
			ok++;
			console.log(`  ✓ 缺 ${omitted}：其余 ${scenario.loaded.length} 块安装正常，缺块 API 已降级`);
		}
	}
	if (failures.length === before) console.log(`  ✓ ${ok}/${LAZY_CHUNKS.length} 个缺块场景通过`);
}

// ───────────────────────────── 测试：分组缺块 ─────────────────────────────

function testGroupMatrix(scripts, failures) {
	console.log(`\n[3/4] 分组缺块矩阵（${GROUP_OMISSIONS.length} 个场景）`);
	const before = failures.length;
	for (const group of GROUP_OMISSIONS) {
		const scenario = runScenario(scripts, { omit: group.omit });
		const local = [];
		reportErrors(local, `缺 ${group.name}`, scenario.errors);
		for (const chunk of scenario.loaded) surfaceProblems(scenario.CA, scenario.sandbox, chunk, local);
		if (local.length) {
			for (const message of local) fail(failures, message);
			console.log(`  ✗ 缺 ${group.name}：${local.length} 项`);
		} else {
			console.log(`  ✓ 缺 ${group.name}：其余 ${scenario.loaded.length} 块安装正常`);
		}
	}
	if (failures.length === before) console.log(`  ✓ ${GROUP_OMISSIONS.length}/${GROUP_OMISSIONS.length} 个分组场景通过`);
}

// ───────────────────────────── 测试：裸宿主（无启动占位） ─────────────────────────────

/**
 * 真实启动链一定先装 CA 启动占位，但 chunk 各块的 installer 不应因此变成“宿主一空
 * 就炸”的脆弱件：manifest 逐块 try/catch 只保证单块失败不中断后续块，安装期抛异常
 * 仍然会丢掉该块的全部能力。这里故意从 CA={} 起步，逐块省略，只要求安装期不抛异常。
 */
function testBareHostMatrix(scripts, failures) {
	console.log(`\n[4/4] 裸宿主自检（CA={}，${LAZY_CHUNKS.length} 个缺块场景）`);
	const full = runScenario(scripts, { withScaffold: false });
	const before = failures.length;
	reportErrors(failures, "裸宿主全量", full.errors);
	for (const key of ["Assist", "IntelliSense"]) {
		if (!full.CA[key] || typeof full.CA[key] !== "object") {
			fail(failures, `裸宿主全量: CA.${key} 缺失`);
		}
	}
	if (failures.length === before) console.log("  ✓ 24 块在裸宿主上安装完成");
	for (const omitted of LAZY_CHUNKS) {
		const scenario = runScenario(scripts, { omit: [omitted], withScaffold: false });
		if (scenario.errors.length) {
			reportErrors(failures, `裸宿主缺 ${omitted}`, scenario.errors);
			console.log(`  ✗ 裸宿主缺 ${omitted}：${scenario.errors.length} 块安装抛异常`);
		}
	}
	console.log(
		failures.length === before
			? `  ✓ ${LAZY_CHUNKS.length}/${LAZY_CHUNKS.length} 个裸宿主缺块场景通过`
			: "  ✗ 裸宿主缺块矩阵有失败（见上）",
	);
}

// ───────────────────────────── 入口 ─────────────────────────────

function main() {
	console.log("=".repeat(60));
	console.log("CA lazy chunk 完整性 / 缺块降级测试");
	console.log("=".repeat(60));

	const artifacts = loadArtifacts();
	if (!artifacts.stdlib || artifacts.missing.length === LAZY_CHUNKS.length) {
		const why = !artifacts.stdlib
			? "找不到共享 stdlib（build/ca-kotlin/js/...），先运行 npm run kotlin:js"
			: "split/ 里还没有任何 chunk 产物";
		// 全部缺失时视为“尚未构建”，默认跳过；CI/发版用 --require-artifacts 变失败。
		if (REQUIRE_ARTIFACTS) {
			console.error(`\n[FAIL] ${why}`);
			process.exit(1);
		}
		console.log(`\n[SKIP] ${why}`);
		console.log("       构建命令：node scripts/build-lazy-all.mjs");
		console.log("       CI/发版前请加 --require-artifacts 让缺产物直接失败。");
		process.exit(0);
	}
	if (artifacts.missing.length) {
		console.error(`\n[FAIL] 只有部分 chunk 产物，缺 ${artifacts.missing.length} 块：`);
		for (const name of artifacts.missing) console.error(`  - split/${name}/${name}.js`);
		console.error("       先跑 node scripts/build-lazy-all.mjs（或 --sync-only 检查）。");
		process.exit(1);
	}

	console.log(`\n产物: ${LAZY_CHUNKS.length} 块 UMD`);
	console.log(`stdlib: ${path.relative(REPO_ROOT, artifacts.stdlib)}`);
	const t0 = Date.now();
	const scripts = compileScripts(artifacts.stdlib);

	const failures = [];
	testFullLoad(scripts, failures);
	testMissingMatrix(scripts, failures);
	testGroupMatrix(scripts, failures);
	testBareHostMatrix(scripts, failures);

	console.log();
	console.log("=".repeat(60));
	if (failures.length) {
		console.log(`测试结果: ${failures.length} 项失败（${((Date.now() - t0) / 1000).toFixed(1)}s）`);
		for (const message of failures) console.log(`  ✗ ${message}`);
		console.log("=".repeat(60));
		process.exit(1);
	}
	console.log(`测试结果: 全部通过（${((Date.now() - t0) / 1000).toFixed(1)}s）`);
	console.log("=".repeat(60));
	process.exit(0);
}

try {
	main();
} catch (err) {
	console.error("\n[FAIL] 测试自身异常：", err && err.stack ? err.stack : err);
	process.exit(1);
}
