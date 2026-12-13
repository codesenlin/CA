#!/usr/bin/env node
/**
 * build-lazy-all.mjs —— 一次构建 manifest 里登记的全部 lazy chunk（当前 24 块）。
 *
 *   intellisense ×3：common + 本块摊平后逐块编（core / param / ui，各带 jar）
 *   library ×3：common + 本块摊平后逐块编（menus / man / views，各带 jar）；
 *               core（Icon/Features/checkFeatures）留在主包，不在这里
 *   assist  ×4：build-lazy-umd.mjs 直接编 src/jsMain/kotlin/ca/kotlin/ca/assist（production DCE 只留本块）
 *   settings×7：build-settings-lazy.mjs（common + 本块，带跨块冒烟）
 *   batch   ×3：common + 本块摊平后逐块编（core / pattern / builder）
 *   extra   ×4：favorite-core / favorite-fav / agreement / idlist
 *
 * 顺序就是 manifest 顺序（tools/lib/lazyAssets.mjs 的唯一来源）：
 *   intellisense-core → intellisense-param → intellisense-ui → library-menus →
 *   library-man → library-views → assist-core → … →
 *   settings-paste → favorite-core → favorite-fav → idlist → batch-core → batch-pattern →
 *   batch-builder → agreement
 *
 * 每块验收：UMD ≤ 64 KiB，jar 存在且非空（--no-jar 可跳过）；JS-only 块只验 UMD。
 * 任一失败退出非 0。
 * 默认构建完把 chunk 复制进 cadroid 的 assets/split 并写 script.manifest.json。
 *
 * 用法：
 *   node scripts/build-lazy-all.mjs                 # 24 块 + 同步资产
 *   node scripts/build-lazy-all.mjs --skip-assist   # 只重建 settings 之后
 *   node scripts/build-lazy-all.mjs --no-sync       # 只构建，不动 cadroid 资产
 *   node scripts/build-lazy-all.mjs --sync-only     # 只校验 + 同步（不构建）
 */

import fs from "node:fs";
import path from "node:path";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import { LAZY_CHUNKS, JS_ONLY_CHUNKS, syncLazyAssets } from "../tools/lib/lazyAssets.mjs";
import shellconfig from "../tools/lib/shellconfig.mjs";

const REPO_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const LAZY_BUILDER = path.join(REPO_ROOT, "scripts/build-lazy-umd.mjs");
const SETTINGS_BUILDER = path.join(REPO_ROOT, "scripts/build-settings-lazy.mjs");
const JS_LIMIT = 64 * 1024;

/**
 * intellisense 三块：原 CAIntelliSenseModule.kt 单块 129 KB，超过 ClassCompiler
 * 的 65,535 B 上限。按 API 接缝拆成 core（proc 管线/参数标签/selector/position）、
 * param（matchParam 家族）、ui（show/补全/schema），三块共用
 * IntelliSenseCommon.kt；安装时在同一个 CA.IntelliSense 对象上追加方法，
 * manifest 顺序 core → param → ui。
 */
const INTELLISENSE_SRC = path.join(REPO_ROOT, "src/jsMain/kotlin/ca/kotlin/ca/intellisense");
const INTELLISENSE = [
  {
    name: "intellisense-core",
    files: ["IntelliSenseCommon.kt", "IntelliSenseCore.kt"],
    install: "installCaIntelliSenseCore",
    desc: "proc 管线 + 参数标签/selector/position",
  },
  {
    name: "intellisense-param",
    files: ["IntelliSenseCommon.kt", "IntelliSenseParam.kt"],
    install: "installCaIntelliSenseParam",
    desc: "matchParam 家族",
  },
  {
    name: "intellisense-ui",
    files: ["IntelliSenseCommon.kt", "IntelliSenseUi.kt"],
    install: "installCaIntelliSenseUi",
    desc: "show + 补全 + schema",
  },
];

/**
 * library 三块：原 CALibrary.kt 单文件 137 KB（UMD），拆成
 *   menus  管理拓展包的菜单/动作（注入 Library.__lazy.menus）
 *   man    showSourceMan + showLibraryMan 界面/列表骨架（读 menus）
 *   views  在线/模式/背景/图标选择/自定义图标/二维码/捐赠（注入 Library.__lazy.donate）
 * 三块共用 CALibraryCommon.kt；manager（CALibraryModule.kt）与 Icon/Features/
 * checkFeatures/hasFeature 留在主包。顺序 menus → man → views。
 */
const LIBRARY_SRC = path.join(REPO_ROOT, "src/jsMain/kotlin/ca/kotlin/ca/library");
const LIBRARY = [
  {
    name: "library-menus",
    files: ["CALibraryCommon.kt", "CALibraryMenus.kt"],
    install: "installCaLibraryMenus",
    desc: "拓展包管理菜单/动作",
  },
  {
    name: "library-man",
    files: ["CALibraryCommon.kt", "CALibraryMan.kt"],
    install: "installCaLibraryMan",
    desc: "showSourceMan/showLibraryMan 界面",
  },
  {
    name: "library-views",
    files: ["CALibraryCommon.kt", "CALibraryViews.kt"],
    install: "installCaLibraryViews",
    desc: "在线/模式/背景/图标/捐赠",
  },
];

const FAVORITE_SRC = path.join(REPO_ROOT, "src/jsMain/kotlin/ca/kotlin/ca/favorite");
const FAVORITE = [
  {
    name: "favorite-core",
    files: ["common/FavoriteCommon.kt", "core/FavoriteCore.kt"],
    install: "ca.kotlin.ca.favorite.core.installCaFavoriteCore",
  },
  {
    name: "favorite-fav",
    files: ["common/FavoriteCommon.kt", "fav/FavoriteFav.kt"],
    install: "ca.kotlin.ca.favorite.fav.installCaFavoriteFav",
  },
];

const EXTRA = [
  { name: "agreement", source: "src/jsMain/kotlin/ca/kotlin/ca/base/CAAgreement.kt", install: "installCaAgreement" },
  { name: "idlist", source: "src/jsMain/kotlin/ca/kotlin/ca/CAIdList.kt", install: "installCaIdList" },
];

/**
 * batch 三块：原 installCaBatch 的总装拆成三段，每块各编一份 CABatchCommon.kt
 * （与 settings 的 common 层同构）。每块只接管自己的 API，互不覆盖：
 *   batch-core    SpecialTips / getTip / createParam* / createVariableSelector /
 *                 PluginMenu / PluginExpression / showActions
 *   batch-pattern BatchPattern（运行期被 builder 读取，因此先于 builder 加载）
 *   batch-builder showBatchBuilder（初始化时才用 BatchPattern）
 */
const BATCH_SRC = path.join(REPO_ROOT, "src/jsMain/kotlin/ca/kotlin/ca/batch");
const BATCH = [
  {
    name: "batch-core",
    files: ["CABatchCommon.kt", "CABatchCore.kt", "CABatchUi.kt"],
    install: "installCaBatchCore",
    desc: "提示 + 参数表 + showActions",
  },
  {
    name: "batch-pattern",
    files: ["CABatchCommon.kt", "CABatchPattern.kt"],
    install: "installCaBatchPattern",
    desc: "BatchPattern 类型表",
  },
  {
    name: "batch-builder",
    files: ["CABatchCommon.kt", "CABatchBuilder.kt"],
    install: "installCaBatchBuilder",
    desc: "showBatchBuilder + 编辑器/变量实现",
  },
];

const ASSIST = [
  { name: "assist-core", install: "installCaAssistCore" },
  { name: "assist-dialog", install: "installCaAssistDialog" },
  { name: "assist-geo", install: "installCaAssistGeo" },
  { name: "assist-component", install: "installCaAssistComponent" },
];

const USAGE = `用法：node scripts/build-lazy-all.mjs [选项]

选项：
  --no-jar          不生成 Rhino ClassCompiler 的 jar
  --skip-intellisense 跳过 intellisense 三块
  --skip-library    跳过 library 三块
  --skip-assist     跳过 assist 四块
  --skip-settings   跳过 settings 七块
  --skip-batch      跳过 batch 三块
  --skip-extra      跳过 favorite/idlist/agreement 四块
  --sync-only       只校验 split/ 里的产物并同步到 cadroid，不重新构建
  --no-sync         构建完不同步到 cadroid assets
  --clean           清掉各块 work 目录后全量构建
  -h, --help        显示帮助
`;

function parseArgs(argv) {
  const opts = { jar: true, intellisense: true, library: true, assist: true, settings: true, batch: true, extra: true, sync: true, build: true, clean: false };
  for (let i = 0; i < argv.length; i++) {
    switch (argv[i]) {
      case "--no-jar": opts.jar = false; break;
      case "--skip-intellisense": opts.intellisense = false; break;
      case "--skip-library": opts.library = false; break;
      case "--skip-assist": opts.assist = false; break;
      case "--skip-settings": opts.settings = false; break;
      case "--skip-batch": opts.batch = false; break;
      case "--skip-extra": opts.extra = false; break;
      case "--sync-only": opts.build = false; break;
      case "--no-sync": opts.sync = false; break;
      case "--clean": opts.clean = true; break;
      case "-h":
      case "--help":
        console.log(USAGE);
        process.exit(0);
        break;
      default:
        throw new Error(`无法识别的参数：${argv[i]}\n\n${USAGE}`);
    }
  }
  return opts;
}

function humanBytes(n) {
  return n >= 1024 * 1024 ? `${(n / 1024 / 1024).toFixed(2)} MB` : `${(n / 1024).toFixed(1)} KiB`;
}

function buildEnv() {
  const shell = shellconfig.shell(REPO_ROOT);
  const env = { ...process.env };
  env.JAVA_HOME = env.JAVA_HOME || shell.javaHome || "/usr/lib/jvm/java-25-openjdk-amd64";
  env.PATH = path.join(env.JAVA_HOME, "bin") + path.delimiter + (env.PATH || "");
  return env;
}

function runNode(args, label) {
  console.log(`\n══ ${label}`);
  const res = spawnSync(process.execPath, args, {
    cwd: REPO_ROOT,
    stdio: "inherit",
    env: buildEnv(),
  });
  if (res.error) throw res.error;
  if (res.status !== 0) throw new Error(`${label} 失败（exit ${res.status}）`);
}

/**
 * 把一块源码集合（common + 本块文件）摊平复制到 staging 目录。
 * 与 batch 相同：多块共用 common，但每块只带自己的部分文件，避免把别的
 * installer 编进同一块。
 */
function stageSourceChunk(srcDir, chunk) {
  const staging = path.join(REPO_ROOT, "build/lazy-umd", chunk.stagingDir || "intellisense-src", chunk.name);
  fs.rmSync(staging, { recursive: true, force: true });
  fs.mkdirSync(staging, { recursive: true });
  for (const file of chunk.files) {
    const from = path.join(srcDir, file);
    if (!fs.existsSync(from)) throw new Error(`chunk ${chunk.name} 缺少源文件：${from}`);
    fs.copyFileSync(from, path.join(staging, file));
  }
  return staging;
}

/**
 * batch 三块共用 CABatchCommon.kt，每块只带自己的部分文件。
 */
function stageBatchChunk(chunk) {
  const staging = path.join(REPO_ROOT, "build/lazy-umd/batch-src", chunk.name);
  fs.rmSync(staging, { recursive: true, force: true });
  fs.mkdirSync(staging, { recursive: true });
  for (const file of chunk.files) {
    const from = path.join(BATCH_SRC, file);
    if (!fs.existsSync(from)) throw new Error(`batch chunk ${chunk.name} 缺少源文件：${from}`);
    fs.copyFileSync(from, path.join(staging, file));
  }
  return staging;
}

function stageFavoriteChunk(chunk) {
  const staging = path.join(REPO_ROOT, "build/lazy-umd/favorite-src", chunk.name);
  fs.rmSync(staging, { recursive: true, force: true });
  fs.mkdirSync(staging, { recursive: true });
  for (const rel of chunk.files) {
    const from = path.join(FAVORITE_SRC, rel);
    if (!fs.existsSync(from)) throw new Error(`favorite chunk ${chunk.name} 缺少源文件：${from}`);
    fs.copyFileSync(from, path.join(staging, path.basename(rel)));
  }
  return staging;
}

function checkArtifacts(opts) {
  const rows = [];
  for (const name of LAZY_CHUNKS) {
    const jsPath = path.join(REPO_ROOT, "build/split", name, `${name}.js`);
    const jarPath = path.join(REPO_ROOT, "build/split", name, `${name}.jar`);
    const row = { name, js: null, jar: null, ok: false, reason: "" };
    if (!fs.existsSync(jsPath)) {
      row.reason = "缺少 UMD";
      rows.push(row);
      continue;
    }
    row.js = fs.statSync(jsPath).size;
    if (!JS_ONLY_CHUNKS.has(name) && row.js > JS_LIMIT) {
      row.reason = `UMD > 64 KiB（${row.js} B）`;
      rows.push(row);
      continue;
    }
    if (opts.jar && !JS_ONLY_CHUNKS.has(name)) {
      if (!fs.existsSync(jarPath)) {
        row.reason = "缺少 jar";
        rows.push(row);
        continue;
      }
      row.jar = fs.statSync(jarPath).size;
      if (!row.jar) {
        row.reason = "jar 为空";
        rows.push(row);
        continue;
      }
    }
    row.ok = true;
    rows.push(row);
  }
  return rows;
}

function printRows(rows) {
  console.log("\n══ " + LAZY_CHUNKS.length + " 块汇总 ═════════════════════════════════════════════════════════════");
  console.log("chunk".padEnd(34) + "UMD bytes".padStart(11) + "size".padStart(11) + "jar".padStart(11) + "  status");
  for (const r of rows) {
    console.log(
      r.name.padEnd(34) +
      String(r.js ?? "-").padStart(11) +
      (r.js === null ? "-" : humanBytes(r.js)).padStart(11) +
      (r.jar === null ? "-" : humanBytes(r.jar)).padStart(11) +
      "  " + (r.ok ? "OK" : `FAIL (${r.reason})`),
    );
  }
  const failed = rows.filter((r) => !r.ok);
  const jsTotal = rows.reduce((a, r) => a + (r.js || 0), 0);
  const jarTotal = rows.reduce((a, r) => a + (r.jar || 0), 0);
  console.log(
    `\n${rows.length - failed.length}/${rows.length} 通过；UMD 合计 ${jsTotal} B（${humanBytes(jsTotal)}）` +
    (jarTotal ? `；jar 合计 ${humanBytes(jarTotal)}` : ""),
  );
  if (failed.length) console.log(`失败块：${failed.map((r) => r.name).join(", ")}`);
  return failed.length === 0;
}

function main() {
  const opts = parseArgs(process.argv.slice(2));

  if (opts.build) {
    if (opts.intellisense) {
      for (const chunk of INTELLISENSE) {
        const staging = stageSourceChunk(INTELLISENSE_SRC, chunk);
        const args = [
          LAZY_BUILDER,
          "--source", staging,
          "--install", chunk.install,
          "--name", chunk.name,
          "--out", "build/split",
        ];
        if (opts.jar) args.push("--jar");
        if (opts.clean) args.push("--clean");
        runNode(args, `${chunk.name}（${chunk.desc}）`);
      }
    }
    if (opts.library) {
      for (const chunk of LIBRARY) {
        const staging = stageSourceChunk(LIBRARY_SRC, chunk);
        const args = [
          LAZY_BUILDER,
          "--source", staging,
          "--install", chunk.install,
          "--name", chunk.name,
          "--out", "build/split",
        ];
        if (opts.jar) args.push("--jar");
        if (opts.clean) args.push("--clean");
        runNode(args, `${chunk.name}（${chunk.desc}）`);
      }
    }
    if (opts.assist) {
      for (const chunk of ASSIST) {
        const args = [
          LAZY_BUILDER,
          "--source", "src/jsMain/kotlin/ca/kotlin/ca/assist",
          "--install", chunk.install,
          "--name", chunk.name,
          "--out", "build/split",
        ];
        if (opts.jar) args.push("--jar");
        if (opts.clean) args.push("--clean");
        runNode(args, chunk.name);
      }
    }
    if (opts.settings) {
      const args = [SETTINGS_BUILDER, "--smoke"];
      if (!opts.jar) args.push("--no-jar");
      if (opts.clean) args.push("--clean");
      runNode(args, "settings ×7");
    }
    if (opts.batch) {
      for (const chunk of BATCH) {
        const staging = stageBatchChunk(chunk);
        const args = [
          LAZY_BUILDER,
          "--source", staging,
          "--install", chunk.install,
          "--name", chunk.name,
          "--out", "build/split",
        ];
        if (opts.jar) args.push("--jar");
        if (opts.clean) args.push("--clean");
        runNode(args, `${chunk.name}（${chunk.desc}）`);
      }
    }
    if (opts.extra) {
      for (const chunk of EXTRA) {
        const eargs = [LAZY_BUILDER, "--source", chunk.source];
        if (chunk.main) eargs.push("--main", chunk.main);
        else eargs.push("--install", chunk.install);
        eargs.push("--name", chunk.name, "--out", "build/split");
        if (opts.jar) eargs.push("--jar");
        if (opts.clean) eargs.push("--clean");
        runNode(eargs, chunk.name);
      }
      for (const chunk of FAVORITE) {
        const staging = stageFavoriteChunk(chunk);
        const fargs = [LAZY_BUILDER, "--source", staging, "--install", chunk.install, "--name", chunk.name, "--out", "build/split"];
        if (opts.jar) fargs.push("--jar");
        if (opts.clean) fargs.push("--clean");
        runNode(fargs, chunk.name);
      }
    }
  }

  const rows = checkArtifacts(opts);
  const ok = printRows(rows);
  if (!ok) process.exit(1);

  if (opts.sync) {
    const shell = shellconfig.shell(REPO_ROOT);
    const result = syncLazyAssets({ shellPath: shell.shellPath });
    console.log(`\nsync        ${result.copied.length}/${LAZY_CHUNKS.length} chunk -> ${result.destRoot}`);
    console.log(`manifest    ${result.manifestPath}`);
    if (result.missing.length) {
      console.log(`WARN        缺块：${result.missing.join(", ")}`);
      process.exit(1);
    }
  }
}

try {
  main();
} catch (err) {
  console.error(`\nerror: ${err && err.message ? err.message : err}`);
  process.exit(2);
}
