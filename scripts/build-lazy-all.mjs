#!/usr/bin/env node
/**
 * build-lazy-all.mjs —— 一次构建 manifest 里登记的 11 个 lazy chunk。
 *
 *   assist  ×4：build-lazy-umd.mjs 直接编 src/ca/assist（production DCE 只留本块）
 *   settings×7：build-settings-lazy.mjs（common + 本块，带跨块冒烟）
 *
 * 顺序就是 manifest 顺序（cabuildtools/lib/lazyAssets.mjs 的唯一来源）：
 *   assist-core → assist-dialog → assist-geo → assist-component →
 *   settings-core → settings-about → settings-performance →
 *   settings-appearance-intellisense → settings-userdata-io →
 *   settings-fcs-custom → settings-paste
 *
 * 每块验收：UMD ≤ 64 KiB，jar 存在且非空（--no-jar 可跳过）；任一失败退出非 0。
 * 默认构建完把 chunk 复制进 cadroid 的 assets/split 并写 script.manifest.json。
 *
 * 用法：
 *   node scripts/build-lazy-all.mjs                 # 11 块 + 同步资产
 *   node scripts/build-lazy-all.mjs --skip-assist   # 只重建 settings
 *   node scripts/build-lazy-all.mjs --no-sync       # 只构建，不动 cadroid 资产
 *   node scripts/build-lazy-all.mjs --sync-only     # 只校验 + 同步（不构建）
 */

import fs from "node:fs";
import path from "node:path";
import { spawnSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import { LAZY_CHUNKS, syncLazyAssets } from "../cabuildtools/lib/lazyAssets.mjs";
import shellconfig from "../cabuildtools/lib/shellconfig.mjs";

const REPO_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const LAZY_BUILDER = path.join(REPO_ROOT, "scripts/build-lazy-umd.mjs");
const SETTINGS_BUILDER = path.join(REPO_ROOT, "scripts/build-settings-lazy.mjs");
const JS_LIMIT = 64 * 1024;

const ASSIST = [
  { name: "assist-core", install: "installCaAssistCore" },
  { name: "assist-dialog", install: "installCaAssistDialog" },
  { name: "assist-geo", install: "installCaAssistGeo" },
  { name: "assist-component", install: "installCaAssistComponent" },
];

const USAGE = `用法：node scripts/build-lazy-all.mjs [选项]

选项：
  --no-jar          不生成 Rhino ClassCompiler 的 jar
  --skip-assist     跳过 assist 四块
  --skip-settings   跳过 settings 七块
  --sync-only       只校验 split/ 里的产物并同步到 cadroid，不重新构建
  --no-sync         构建完不同步到 cadroid assets
  --clean           清掉各块 work 目录后全量构建
  -h, --help        显示帮助
`;

function parseArgs(argv) {
  const opts = { jar: true, assist: true, settings: true, sync: true, build: true, clean: false };
  for (let i = 0; i < argv.length; i++) {
    switch (argv[i]) {
      case "--no-jar": opts.jar = false; break;
      case "--skip-assist": opts.assist = false; break;
      case "--skip-settings": opts.settings = false; break;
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

function checkArtifacts(opts) {
  const rows = [];
  for (const name of LAZY_CHUNKS) {
    const jsPath = path.join(REPO_ROOT, "split", name, `${name}.js`);
    const jarPath = path.join(REPO_ROOT, "split", name, `${name}.jar`);
    const row = { name, js: null, jar: null, ok: false, reason: "" };
    if (!fs.existsSync(jsPath)) {
      row.reason = "缺少 UMD";
      rows.push(row);
      continue;
    }
    row.js = fs.statSync(jsPath).size;
    if (row.js > JS_LIMIT) {
      row.reason = `UMD > 64 KiB（${row.js} B）`;
      rows.push(row);
      continue;
    }
    if (opts.jar) {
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
  console.log("\n══ 11 块汇总 ═════════════════════════════════════════════════════════════");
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
    if (opts.assist) {
      for (const chunk of ASSIST) {
        const args = [
          LAZY_BUILDER,
          "--source", "src/ca/assist",
          "--install", chunk.install,
          "--name", chunk.name,
          "--out", "split",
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
