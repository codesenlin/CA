package ca.kotlin.bootstrap

/**
 * CA 启动壳（原 modules/main.cjs 与 modules/bootstrap 下的各 .cjs）。
 *
 * Rhino 宿主入口需要先于 Kotlin 业务模块建立这些全局：
 *   - hooks：Minecraft / BlockLauncher 钩子占位（按原名挂到全局）
 *   - MapScript：模块注册表、JSON-EX、钩子代理与生命周期
 *   - ctx / gHandler：宿主 Context 与主线程 Handler
 *   - Log / erp：日志与错误上报
 *   - Loader：构建期 fromFile 展开后的运行时加载器与工具方法
 *
 * 注意：这里不用 js("内联代码") 直接执行。Kotlin/JS 的 production bundle
 * 会被 webpack 的 Terser 压缩，js() 里的代码也会被改名；启动壳依赖
 * toString/eval/属性名等语义，改名后在 Rhino 里会解析失败（实测 erp
 * 的块级 const 被压成和形参同名的 i）。所以把原文保存在 Kotlin 字符串
 * 常量里，运行时用 Function 构造器在宿主全局执行一次，字符串内容不会
 * 被压缩器改写，语义与旧 main.cjs 完全一致。
 */

fun installShell() {
    val install: dynamic = js("Function")("globalThis", SHELL_JS)
    install(js("globalThis"))
}

private val HOOKS_JS = """globalThis.attackHook = function attackHook(attacker, victim) { };
globalThis.chatHook = function chatHook(str) { };
globalThis.continueDestroyBlock = function continueDestroyBlock(x, y, z, side, progress) { };
globalThis.destroyBlock = function destroyBlock(x, y, z, side) { };
globalThis.projectileHitEntityHook = function projectileHitEntityHook(projectile, targetEntity) { };
globalThis.eatHook = function eatHook(hearts, saturationRatio) { };
globalThis.entityAddedHook = function entityAddedHook(entity) { };
globalThis.entityHurtHook = function entityHurtHook(attacker, victim, halfhearts) { };
globalThis.entityRemovedHook = function entityRemovedHook(entity) { };
globalThis.explodeHook = function explodeHook(entity, x, y, z, power, onFire) { };
globalThis.serverMessageReceiveHook = function serverMessageReceiveHook(str) { };
globalThis.deathHook = function deathHook(attacker, victim) { };
globalThis.playerAddExpHook = function playerAddExpHook(player, experienceAdded) { };
globalThis.playerExpLevelChangeHook = function playerExpLevelChangeHook(player, levelsAdded) { };
globalThis.redstoneUpdateHook = function redstoneUpdateHook(x, y, z, newCurrent, someBooleanIDontKnow, blockId, blockData) { };
globalThis.screenChangeHook = function screenChangeHook(screenName) { };
globalThis.newLevel = function newLevel() { };
globalThis.startDestroyBlock = function startDestroyBlock(x, y, z, side) { };
globalThis.projectileHitBlockHook = function projectileHitBlockHook(projectile, blockX, blockY, blockZ, side) { };
globalThis.modTick = function modTick() { };
globalThis.leaveGame = function leaveGame() { };
globalThis.useItem = function useItem(x, y, z, itemid, blockid, side, itemDamage, blockDamage) { };
globalThis.initialize = function initialize() { };
globalThis.unload = function unload() { };"""

private val MAPSCRIPT_JS = """var MapScript = {
	//可访问钩子
	hooks: ["attackHook", "chatHook", "continueDestroyBlock", "destroyBlock", "projectileHitEntityHook", "eatHook", "entityAddedHook", "entityHurtHook", "entityRemovedHook", "explodeHook", "serverMessageReceiveHook", "deathHook", "playerAddExpHook", "playerExpLevelChangeHook", "redstoneUpdateHook", "screenChangeHook", "newLevel", "startDestroyBlock", "projectileHitBlockHook", "modTick", "leaveGame", "useItem", "initialize", "unload"],

	//已加载模块列表
	modules: [],

	//重置函数代码
	clearCode: function (func) {
		if (!(func in this) || typeof this[func] != "function") return null;
		let q = this[func].toString();
		q = q.slice(q.indexOf("function"), q.indexOf("{"));
		return this[func] = eval("(" + q + "{})");
	},

	//补充函数代码
	addCode: function (func, code) {
		if (!(func in this) || typeof this[func] != "function") return null;
		let q = this[func].toString();
		q = q.slice(q.indexOf("function"), q.lastIndexOf("}"));
		return this[func] = eval("(" + q + code + "})");
	},

	//读取并解析JSON-EX
	readJSON: function (path, defaultValue, gzipped) {
		try {
			if (!(new java.io.File(path)).isFile()) return defaultValue;
			let rd;
			const s = [];
			let q;
			if (gzipped) {
				rd = new java.io.BufferedReader(new java.io.InputStreamReader(new java.util.zip.GZIPInputStream(new java.io.FileInputStream(path))));
			} else {
				rd = new java.io.BufferedReader(new java.io.FileReader(path));
			}
			while (q = rd.readLine()) s.push(q);
			rd.close();
			return eval("(" + s.join("\n") + ")");
		} catch (e) {
			return defaultValue;
		}
	},

	//保存JSON-EX
	saveJSON: function (path, object, gzipped) {
		let wr;
		const f = new java.io.File(path).getParentFile();
		if (f) f.mkdirs();
		if (gzipped) {
			wr = new java.util.zip.GZIPOutputStream(new java.io.FileOutputStream(path));
		} else {
			wr = new java.io.FileOutputStream(path);
		}
		wr.write(new java.lang.String(this.toSource(object)).getBytes());
		wr.close();
	},

	//加载模块
	loadModule: function (name, obj, ignoreHook) {
		let i, sn;
		const dx = this.modules.indexOf(name);
		if (obj === undefined && dx >= 0) {
			delete this.global[name];
		} else if (!(name in this.global) || dx >= 0) {
			this.global[name] = obj;
			if (dx < 0) this.modules.push(name);
			if (!ignoreHook && (obj instanceof Object)) {
				if (typeof obj.onCreate == "function") obj.onCreate();
				sn = this.toSource(name);
				for (i in obj)
					if (typeof obj[i] == "function" && this.hooks.indexOf(i) >= 0 && this.global[i].length === obj[i].length)
						this.addCode.call(this.global, i, "this[" + sn + "]." + i + ".apply(this[" + sn + "],arguments);");
			}
		} else return false;
		return true;
	},

	//返回对象源代码
	toSource: function (obj) {
		const strtok = ["\\\\", "\\n", "\\t", /*"\\b",*/ "\\r", "\\f", "\\\"", "\\\'"];
		const _toJSON = function toJSON(x, lev) {
			let p = "", r, i;
			if (lev < 0) return toJSON(String(x), 0);
			if (typeof x == "string") {
				for (i = 0; i < strtok.length; i++) x = x.replace(new RegExp(strtok[i], "g"), strtok[i]);
				return "\"" + x + "\"";
			} else if (Array.isArray(x)) {
				r = [];
				for (i = 0; i < x.length; i++) r.push(toJSON(x[i], lev - 1));
				p = "[" + r.join(",") + "]";
			} else if (x instanceof Error) {
				p = "new Error(" + toJSON(x.message) + ")";
			} else if (x instanceof RegExp) {
				p = x.toString();
			} else if (x instanceof Date) {
				p = "new Date(" + x.getTime() + ")";
			} else if (x instanceof Function) {
				p = x.toString();
			} else if (x instanceof Object) {
				r = [];
				for (i in x) r.push(toJSON(i, lev) + ":" + toJSON(x[i], lev - 1));
				p = "{" + r.join(",") + "}";
			} else if (typeof x == "object" && x != null) {
				p = toJSON(String(x), lev);
			} else {
				p = String(x);
			}
			return p;
		};
		return _toJSON(obj, 32);
	},

	//初始化
	init: function (g) {
		Object.defineProperty(this, "global", {
			enumerable: false,
			configurable: false,
			writable: false,
			value: g
		});
		if ("module" in g) { //Node.js
			module.exports = function (name) {
				return g[name];
			}
		}
	},

	initialize: function () {
		this.global.initialize();
	}
};
globalThis.MapScript = MapScript;
MapScript.init(globalThis);"""

private val CONTEXT_JS = """//noinspection JSCheckFunctionSignatures
MapScript.loadModule("ctx", (function (global) {
	let cx;
	if ("ModPE" in global) { //以ModPE脚本加载(BlockLauncher及衍生App)
		MapScript.host = "BlockLauncher";
		MapScript.baseDir = android.os.Environment.getExternalStorageDirectory().getAbsolutePath() + "/games/com.mojang/ca/";
		cx = com.mojang.minecraftpe.MainActivity.currentMainActivity.get();
	} else if ("activity" in global) { //以AutoJS脚本加载（UI模式）
		MapScript.host = "AutoJs";
		MapScript.baseDir = android.os.Environment.getExternalStorageDirectory().getAbsolutePath() + "/com.xero.ca.script/";
		cx = activity;
	} else if ("context" in global) { //以AutoJS脚本加载（非UI模式）
		MapScript.host = "AutoJsNoUI";
		MapScript.baseDir = android.os.Environment.getExternalStorageDirectory().getAbsolutePath() + "/com.xero.ca.script/";
		cx = context;
	} else if ("ScriptInterface" in global) { //在Android脚本外壳中加载
		MapScript.host = "Android";
		MapScript.baseDir = ScriptInterface.getContext().getDir("rhino", 0).getAbsolutePath() + "/";
		cx = ScriptInterface.getContext();
	} else if ("World" in global) { //在Inner Core中加载
		MapScript.host = "InnerCore";
		MapScript.baseDir = android.os.Environment.getExternalStorageDirectory().getAbsolutePath() + "/games/com.mojang/ca/";
		cx = Packages.zhekasmirnov.launcher.utils.UIUtils.getContext();
	} else {
		MapScript.host = "Unknown";
		MapScript.baseDir = android.os.Environment.getExternalStorageDirectory().getAbsolutePath() + "/games/com.mojang/ca/";
		cx = com.mojang.minecraftpe.MainActivity.currentMainActivity.get();
	}
	new java.io.File(MapScript.baseDir).mkdirs();
	return cx;
})(globalThis));

MapScript.loadModule("gHandler", new android.os.Handler(ctx.getMainLooper()));"""

private val LOGGING_JS = """//noinspection JSDuplicatedDeclaration
MapScript.loadModule("Log", (function () {
	const proto = {
		nullFunc: function (v) {
			return v
		},
		start: function (target) {
			let i;
			for (i in this) if (i.length < 3) delete this[i];
			this.setTarget(target);
			return this;
		},
		stop: function () {
			let i;
			for (i in this) if (i.length < 3) this[i] = proto.nullFunc;
			this.setTarget("null");
			return this;
		},
		setTarget: function (target) {
			if (target instanceof Function) {
				return this.println = target;
			}
			this.println = proto.nullFunc;
		},
		throwError: function self(err) {
			Error.captureStackTrace(err, self);
			throw err;
		},
		a: function (a, b, m) { //断言
			if (a !== b) {
				this.println("Fatal", m + ": " + a + " !== " + b);
				this.r();
				this.throwError(new Error(m));
			}
		},
		c: function (f, scope) { //尝试调用函数
			try {
				let s = [];
				let i = 2;
				for (; i < arguments.length; i++) s.push(arguments[i]);
				return this.d(f.apply(scope, s), s);
			} catch (e) {
				this.e(e);
			}
		},
		d: function (v) { let s = [];
			let i = 0;
//打印多个信息
			for (; i < arguments.length; i++) s.push(arguments[i]);
			this.println("Debug", s.join("; "));
			return v;
		},
		e: function (e) { //打印错误
			const s = [e, e.stack];
			this.println("Error", s.join("\n"));
		},
		f: function (name, args) { let s = [];
			let i = 0;
//记录函数
			for (; i < args.length; i++) s.push(args[i]);
			this.println("Verbose", name + "(" + s.join(", ") + ")");
		},
		r: function captureStack() { //查看堆栈
			const k = {};
			Error.captureStackTrace(k, captureStack);
			return this.println("Debug", k.stack);
		},
		s: function (s) { //树状解析对象
			this.println("Debug", this.debug("D", s, 0).join("\n"));
			return s;
		},
		t: function self(s) { //显示Toast
			gHandler.post(function () {
				if (self.last) self.last.cancel();
				(self.last = android.widget.Toast.makeText(ctx, String(s), 0)).show();
			});
		},
		e: function (e) { //打印警告
			const s = [e, e.stack];
			this.println("Warning", s.join("\n"));
		},
		debug: function self(name, o, depth, objs) {
			let i;
			const r = [];
			let circular;
			if (!objs) objs = [];
			if (depth > 8) return [name + ": " + o];
			if (o instanceof java.lang.String) o = String(o);
			circular = objs.indexOf(o) >= 0;
			if (o instanceof Array) {
				r.push(name + ": " + "Array[" + o.length + "]");
			} else {
				r.push(name + ": " + (typeof o) + ": " + (o instanceof Function ? "[Function]" : circular ? "[Circular]" : o));
			}
			if (o instanceof Object && !circular) {
				objs.push(o);
				for (i in o) {
					self(i, o[i], depth + 1, objs).forEach(function (e) {
						r.push("\t" + e);
					});
				}
			}
			return r;
		},
		captureStack: function self(srcFunc) {
			const k = {};
			Error.captureStackTrace(k, srcFunc || self);
			return k.stack;
		}
	};
	return Object.create(proto).stop();
})());

MapScript.loadModule("erp", function self(error, silent, extra) {
	if (error instanceof java.lang.Throwable) {
		error = {
			javaException: error,
			stack: "",
			fileName: "",
			toString: function () {
				return this.javaException.toString();
			}
		};
	}
	let tech = [
		error,
		"\n版本: {DATE}",
		"\n来源:", error.fileName,
		"\n包名:", ctx.getPackageName(),
		"\nSDK版本:", android.os.Build.VERSION.SDK_INT,
		"\n制造商:", android.os.Build.MANUFACTURER,
		"\n堆栈:", error.stack
	].join("");
	if (MapScript.host === "BlockLauncher") tech += "\nMinecraft版本: " + ModPE.getMinecraftVersion();
	if (error.javaException) {
		const strw = new java.io.StringWriter(), strp = new java.io.PrintWriter(strw);
		error.javaException.printStackTrace(strp);
		tech += "\nJavaException: " + strw.toString();
	}
	if (extra) tech += "\n" + Log.debug("额外数据", extra, 0).join("\n");
	android.util.Log.e("CA", tech);
	try {
		const fs = new java.io.PrintWriter(new java.io.FileOutputStream(MapScript.baseDir + "com.xero.ca.error.log", true));
		fs.println("* " + (silent ? "Warning" : "Error") + ": " + new Date().toLocaleString());
		fs.println(tech);
		fs.close();
		if (silent) {
			Log.w(error);
		} else {
			Log.e(error);
		}
	} catch (e) {
		android.util.Log.e("CA", e);
	}
	if (silent) return;
	if (self.count) {
		self.count++;
	} else {
		self.count = 1;
	}
	if (self.count > 3) return;
	if (!self.notReport) {
		new java.lang.Thread(function () {
			try {
				const url = new java.net.URL("https://ca.projectxero.top/bugreport");
				const conn = url.openConnection();
				conn.setConnectTimeout(5000);
				conn.setUseCaches(false);
				conn.setRequestMethod("POST");
				conn.setDoInput(true);
				conn.setDoOutput(true);
				let rd, s, ln;
				const wr = conn.getOutputStream();
				wr.write(new java.lang.String(tech).getBytes());
				wr.flush();
				conn.getInputStream().close();
			} catch (e) {
				android.util.Log.e("CA", e);
			}
		}).start();
	}
	if (MapScript.host === "Android") {
		ScriptInterface.reportError(tech);
		return;
	}
	gHandler.post(new java.lang.Runnable({
		run: function () {
			try {
				android.widget.Toast.makeText(ctx, error.fileName + "出现了一个错误：" + error + "\n查看对话框获得更多信息。", 0).show();
				const dialog = new android.app.AlertDialog.Builder(ctx);
				dialog.setTitle("错误");
				dialog.setCancelable(false);
				dialog.setMessage("您好，" + error.fileName + "出现了一个错误。您可以将这个错误反馈给我们，来推动这个Mod的更新。您也可以选择忽略。您可以直接在设置-关于-意见与反馈里进行反馈，也可直接联系作者：QQ-2687587184；Email-projectxero@163.com\n\n错误信息：\n" + tech);
				dialog.setPositiveButton("忽略", new android.content.DialogInterface.OnClickListener({
					onClick: function (dia, w) {
						dia.dismiss();
					}
				}));
				dialog.setNegativeButton("立即停止", new android.content.DialogInterface.OnClickListener({
					onClick: function (dia, w) {
						unload()
						ctx.finish();
					}
				}));
				dialog.setNeutralButton("复制错误信息", new android.content.DialogInterface.OnClickListener({
					onClick: function (dia, w) {
						try {
							ctx.getSystemService(ctx.CLIPBOARD_SERVICE).setText(tech);
							android.widget.Toast.makeText(ctx, "错误信息已复制", 0).show();
							dia.dismiss();
						} catch (e) { }
					}
				}));
				dialog.show();
			} catch (e) { }
		}
	}));
});"""

/**
 * Loader。注意 fromFile 里的 `/;\s*$/`：字面量 `$` 在 Kotlin 字符串里要写成
 * `${'$'}`（模板转义），改成裸 `$` 会被 Kotlin 当成模板开头。
 */
private val LOADER_JS = """MapScript.loadModule("Loader", {
	loading: false,
	modules: {},
	load: function (f) {
		let lto, lm, lmb;
		if (MapScript.host === "Android") {
			lm = MapScript.loadModule;
			lmb = lm.bind(MapScript);
			MapScript.loadModule = function (name, obj, ignoreHook) {
				ScriptInterface.setLoadingTitle("正在加载模块：" + name);
				lmb(name, obj, ignoreHook);
			};
		}
		this.loading = true;
		this.enableCache();
		if (MapScript.host !== "Android") {
			gHandler.post(function () {
				try {
					const startupText = (BuildConfig.flavorData && BuildConfig.flavorData.startupText) || "命令助手 by ProjectXero";
					lto = android.widget.Toast.makeText(ctx, startupText + "\n基于Rhino (" + MapScript.host + ")\n加载中……", 1);
					lto.setGravity(android.view.Gravity.CENTER, 0, 0);
					lto.show();
				} catch (e) { erp(e) }
			});
		}
		const th = new java.lang.Thread(new java.lang.Runnable({
			run: function () {
				try { //Async Loading
					f();
					gHandler.post(function () {
						try {
							if (lto) lto.cancel();
							if (lm) ScriptInterface.setLoadingTitle("初始化模块");
						} catch (e) {
							erp(e)
						}
					});
					if (lm) MapScript.loadModule = lm;
					Loader.loading = false;
					Loader.disableCache();
					MapScript.initialize();
				} catch (e) {
					erp(e)
				}
			}
		}));
		th.start();
	},
	enableCache: function () {
		if (!this.cache) this.cache = {};
	},
	disableCache: function () {
		if (this.cache) this.cache = null;
	},
	open: function (path) {
		if (MapScript.host === "Android") {
			const manager = ScriptInterface.getScriptManager();
			return manager.open(path);
		} else if (MapScript.global.modulePath) {
			return new java.io.FileInputStream(new java.io.File(MapScript.global.modulePath, path));
		} else Log.throwError(new Error("不支持的平台"));
	},
	getCanonicalFile: function (path) {
		let pathFile, rd, s, parentDir, t;
		pathFile = new java.io.File(path.replace(/\\/g, "/")).getCanonicalFile();
		return {
			path: String(pathFile.getPath()),
			name: String(pathFile.getName()),
			parent: String(pathFile.getParent())
		};
	},
	readFile: function (path) {
		let rd, s, t;
		rd = new java.io.BufferedReader(new java.io.InputStreamReader(this.open(path)));
		s = [];
		while (t = rd.readLine()) s.push(t);
		rd.close();
		return s.join("\n");
	},
	fromFile: function (path) { //这是一个占位符函数，它只会在调试过程中起作用
		const file = this.getCanonicalFile(path);
		let s, t;
		path = file.path;
		if (this.cache && path in this.cache) return this.cache[path];
		s = this.readFile(path).replace(/Loader.fromFile\("(.+)"\)/g, function (match, mpath) {
			return match.replace(mpath, file.parent + "/" + mpath);
		});
		if (s.search(/;\s*${'$'}/) < 0) s = "(" + s + ")";
		t = this.evalSpecial(s, file.name, 0, MapScript.global, Loader);
		if (this.cache) this.cache[path] = t;
		return t;
	},
	require: function (path, module) { //这是一个调试用函数
		const file = this.getCanonicalFile(path);
		let s, t;
		path = file.path;
		if (path in this.modules) return this.modules[path].exports;
		if (arguments.length === 2) {
			t = {
				exports: module,
				file: file,
				require: function (path) {
					return Loader.require(file.parent + "/" + path);
				}
			};
		} else {
			s = this.readFile(path);
			t = {
				exports: {},
				file: file,
				require: function (path) {
					return Loader.require(file.parent + "/" + path);
				}
			};
			this.modules[path] = t;
			this.evalSpecial("(function(exports, require, module, __filename, __dirname) {" + s + "})(this.exports, this.require, this, this.path, this.parent)", file.name, 0, MapScript.global, t);
		}
		return t.exports;
	},
	evalSpecial: function (source, sourceName, lineNumber, scope, thisArg) {
		const cx = org.mozilla.javascript.Context.getCurrentContext();
		const ret = org.mozilla.javascript.ScriptRuntime.evalSpecial(cx, scope, thisArg, [new java.lang.String(source)], sourceName, lineNumber);
		if (ret instanceof java.lang.String) {
			return String(ret);
		} else if (ret instanceof java.lang.Boolean) {
			return ret.booleanValue();
		} else if (ret instanceof java.lang.Number) {
			return ret.doubleValue();
		} else {
			return ret;
		}
	},
	lockProperty: function (obj, propertyName) {
		Object.defineProperty(obj, propertyName, {
			enumerable: false,
			configurable: false,
			writable: false,
			value: obj[propertyName]
		});
	},
	lockMethods: function (obj, methods) {
		let i;
		const a = methods || Object.getOwnPropertyNames(obj);
		for (i = 0; i < a.length; i++) {
			if (typeof obj[a[i]] == "function") this.lockProperty(obj, a[i]);
		}
	},
	lockFields: function (obj, fields) {
		let i;
		const a = fields || Object.getOwnPropertyNames(obj);
		for (i = 0; i < a.length; i++) {
			if (typeof obj[a[i]] != "function") this.lockProperty(obj, a[i]);
		}
	},
	freezeObject: function (obj) {
		let i;
		const a = Object.getOwnPropertyNames(obj);
		for (i = 0; i < a.length; i++) {
			if (typeof obj[a[i]] == "object") this.freezeObject(obj[a[i]]);
		}
		Object.freeze(obj);
	},
	freezeProperty: function (obj, propertyName) {
		if (typeof obj[propertyName] == "object") this.freezeObject(obj[propertyName]);
		this.lockProperty(obj, propertyName);
	},
	freezeFields: function (obj, fields) {
		let i;
		const a = fields || Object.getOwnPropertyNames(obj);
		for (i = 0; i < a.length; i++) {
			if (typeof obj[a[i]] != "function") this.freezeProperty(obj, a[i]);
		}
	},
	ProtectedMethodWrapper: function (realFunc) {
		let i;
		const args = new Array(arguments.length - 1);
		for (i = 0; i < args.length; i++) {
			args[i] = arguments[i + 1];
		}
		return realFunc.apply(this, args);
	},
	protectMethods: function (parent, objName, publicProp) {
		let i;
		const obj = parent[objName], target = {};
		let propName, propData;
		for (i = 0; i < publicProp.length; i++) {
			propName = publicProp[i];
			propData = obj[propName];
			if (typeof propData == "function") {
				target[propName] = this.ProtectedMethodWrapper.bind(obj, propData);
			} else {
				Object.defineProperty(obj, propertyName, {
					enumerable: true,
					configurable: false,
					get: function () {
						return obj[propName];
					},
					set: function (value) {
						obj[propName] = value;
					},
				});
			}
		}
		parent[objName] = target;
	}
});"""

/** 按旧 main.cjs 的顺序拼接；globalThis 参数兼容没有原生 globalThis 的宿主。 */
private val SHELL_JS = HOOKS_JS + "\n" + MAPSCRIPT_JS + "\n" + CONTEXT_JS + "\n" + LOGGING_JS + "\n" + LOADER_JS
