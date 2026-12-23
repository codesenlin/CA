#!/usr/bin/env node
/**
 * build-lazy-umd.mjs — 把 CA 的一个 Kotlin/JS 源文件（或目录）单独编成
 * 「共享 stdlib」的 lazy UMD chunk，测量体积，可选再用 Rhino ClassCompiler 打 jar。
 *
 * 设计要点（详见 docs/lazy-build-pipeline.md）：
 *   1. 在 build/lazy-umd/<name>/work 下生成一个一次性 Kotlin/JS 工程，不改动
 *      仓库里任何 Gradle 文件；
 *   2. 只编译 jsProductionExecutableCompileSync —— 产物是 UMD，浏览器分支要求
 *      宿主先挂好 globalThis['kotlin-kotlin-stdlib']；
 *   3. 单包编译出来的 stdlib 导出表（$_.$_$ 的 a/b/c 索引）是按本程序 DCE 重新
 *      编号的，和共享 stdlib 的表不一致。脚本会按「符号名」把 chunk 里的
 *      kotlin_kotlin.$_$.<idx> 重映射到共享 stdlib 的索引，再做静态校验和
 *      可选的 Node 运行自检；
 *   4. --jar 时用 ~/.gradle 缓存里的 rhino jar 调 ClassCompiler 生成 jar。
 *
 * 用法：
 *   node scripts/build-lazy-umd.mjs --source src/jsMain/kotlin/ca/kotlin/ca/CAIdList.kt --install installCaIdList --name lazy-idlist --jar
 *
 * 完整参数见 `--help`。
 */

import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import vm from 'node:vm';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const REPO_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const GRADLEW = path.join(REPO_ROOT, 'gradlew');
const KOTLIN_VERSION = (() => {
  const rootBuild = fs.readFileSync(path.join(REPO_ROOT, 'build.gradle.kts'), 'utf8');
  const match = rootBuild.match(/kotlin\("multiplatform"\)\s+version\s+"([^"]+)"/);
  if (!match) throw new Error('无法从 build.gradle.kts 解析 Kotlin 版本');
  return match[1];
})();
const DEFAULT_NODE_MODULES = path.join(REPO_ROOT, 'build/ca-kotlin/js/node_modules');
const DEFAULT_SHARED_STDLIB = path.join(
  REPO_ROOT,
  'build/ca-kotlin/js/packages/ca-kotlin/kotlin/kotlin-kotlin-stdlib.js',
);
const DEFAULT_OUT_ROOT = path.join(REPO_ROOT, 'build/lazy-umd');
const DEFAULT_SHIMS = ['android', 'MapScript', 'com'];
const JS_SIZE_LIMIT = 64 * 1024;
const GRADLE_TIMEOUT_MS = 20 * 60 * 1000;

class CliError extends Error {
  constructor(message, exitCode = 2) {
    super(message);
    this.name = 'CliError';
    this.exitCode = exitCode;
  }
}

// ───────────────────────────── CLI ─────────────────────────────

const USAGE = `用法：
  node scripts/build-lazy-umd.mjs --source <文件|目录> (--install <函数> | --main <表达式>) [选项]

必选：
  --source <path>       要编译的 .kt 文件，或包含 .kt 的目录（递归）
  入口（二选一）：
  --install <fn>        安装入口函数；生成 <fn>(js("CA"))。fn 可以是简单名或 FQN
  --main <expr>         自定义 main 体（Kotlin 表达式/语句，原样插入）

常用：
  --name <name>         模块名/产物名（默认 lazy-<文件名>，全小写，如 lazy-idlist）
  --jar                 用 Rhino ClassCompiler 生成 <name>.jar
  --jar-main-class <fqcn>  jar 里脚本主类名（默认 ca.generated.<PascalName>Main）
  --out <dir>           输出根目录（默认 build/lazy-umd）
  --shim <a,b,...>      额外宿主全局 shim（默认 android,MapScript,com）
  --call-arg <expr>     --install 的实参（默认 js("CA")）
  --clean               清掉旧的 work 目录后全量构建

共享 stdlib：
  --shared-stdlib <p>   共享 stdlib 路径
                        （默认 build/ca-kotlin/js/packages/ca-kotlin/kotlin/kotlin-kotlin-stdlib.js）
  --no-stdlib-remap     不按符号名重映射 $_.$_$ 索引（不推荐：索引不一致会静默错绑）
  --no-verify           跳过 Node 运行自检

Rhino / 环境：
  --rhino-jar <p>       指定 rhino jar（默认在 ~/.gradle/caches 里找）
  --node-modules <p>    node_modules 缓存（默认 build/ca-kotlin/js/node_modules）
  --verbose             打印 Gradle 完整输出
  -h, --help            显示本帮助

示例：
  node scripts/build-lazy-umd.mjs --source src/jsMain/kotlin/ca/kotlin/ca/CAIdList.kt --install installCaIdList --name lazy-idlist --jar
  node scripts/build-lazy-umd.mjs --source src/jsMain/kotlin/ca/kotlin/ca/CAFavorite.kt --install installCaFavorite --name lazy-favorite
  node scripts/build-lazy-umd.mjs --source src/jsMain/kotlin/ca/kotlin/ca/CAAssistModule.kt \\
      --main 'js("CA").Assist = ca.kotlin.ca.buildCaAssistModule()' --name lazy-assist
`;

function parseArgs(argv) {
  const opts = {
    shims: [...DEFAULT_SHIMS],
    jar: false,
    clean: false,
    verbose: false,
    remap: true,
    verify: true,
  };
  const nextValue = (key, inline) => {
    if (inline !== undefined) return inline;
    const v = argv[++i];
    if (v === undefined || v.startsWith('--')) throw new CliError(`参数 ${key} 缺少取值\n\n${USAGE}`);
    return v;
  };
  let i = -1;
  while (++i < argv.length) {
    const raw = argv[i];
    if (!raw.startsWith('--')) throw new CliError(`无法识别的参数：${raw}\n\n${USAGE}`);
    const eq = raw.indexOf('=');
    const key = eq === -1 ? raw : raw.slice(0, eq);
    const inline = eq === -1 ? undefined : raw.slice(eq + 1);
    switch (key) {
      case '--source':
        opts.source = nextValue(key, inline);
        break;
      case '--install':
        opts.install = nextValue(key, inline);
        break;
      case '--main':
        opts.main = nextValue(key, inline);
        break;
      case '--call-arg':
        opts.callArg = nextValue(key, inline);
        break;
      case '--name':
        opts.name = nextValue(key, inline);
        break;
      case '--out':
        opts.out = nextValue(key, inline);
        break;
      case '--shim': {
        const extra = nextValue(key, inline)
          .split(',')
          .map((s) => s.trim())
          .filter(Boolean);
        for (const n of extra) {
          if (!/^[A-Za-z_]\w*$/.test(n)) throw new CliError(`--shim 里的名字不是合法 Kotlin 标识符：${n}`);
        }
        opts.shims = [...new Set([...DEFAULT_SHIMS, ...extra])];
        break;
      }
      case '--shared-stdlib':
        opts.sharedStdlib = nextValue(key, inline);
        break;
      case '--rhino-jar':
        opts.rhinoJar = nextValue(key, inline);
        break;
      case '--node-modules':
        opts.nodeModules = nextValue(key, inline);
        break;
      case '--jar':
        opts.jar = true;
        break;
      case '--jar-main-class':
        opts.jarMainClass = nextValue(key, inline);
        break;
      case '--clean':
        opts.clean = true;
        break;
      case '--verbose':
        opts.verbose = true;
        break;
      case '--no-stdlib-remap':
        opts.remap = false;
        break;
      case '--no-verify':
        opts.verify = false;
        break;
      case '--help':
      case '-h':
        process.stdout.write(USAGE);
        process.exit(0);
        break;
      default:
        throw new CliError(`未知参数：${key}\n\n${USAGE}`);
    }
  }
  if (!opts.source) throw new CliError(`缺少 --source\n\n${USAGE}`);
  if (!opts.install && !opts.main) throw new CliError(`缺少入口：用 --install <函数> 或 --main <表达式>\n\n${USAGE}`);
  if (opts.install && opts.main) throw new CliError('--install 与 --main 只能二选一');
  return opts;
}

// ───────────────────────────── 工具 ─────────────────────────────

const log = (...args) => console.log(...args);
const rel = (p) => path.relative(REPO_ROOT, p) || '.';
const showPath = (p) => {
  const r = rel(p);
  return r.startsWith('..' + path.sep) || r === '..' ? p : r;
};

function die(message, exitCode = 2) {
  throw new CliError(message, exitCode);
}

function ensureDir(dir) {
  fs.mkdirSync(dir, { recursive: true });
}

function walkFiles(dir, predicate, { skipDirs = new Set(['node_modules', '.git', 'build', '.gradle', '.kotlin']) } = {}) {
  const out = [];
  const stack = [dir];
  while (stack.length) {
    const cur = stack.pop();
    let entries;
    try {
      entries = fs.readdirSync(cur, { withFileTypes: true });
    } catch (err) {
      die(`无法读取目录 ${cur}：${err.message}`);
    }
    for (const ent of entries) {
      const p = path.join(cur, ent.name);
      if (ent.isDirectory()) {
        if (!skipDirs.has(ent.name)) stack.push(p);
      } else if (ent.isFile() && predicate(p)) {
        out.push(p);
      }
    }
  }
  return out.sort();
}

function humanBytes(n) {
  if (n < 1024) return `${n} B`;
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KiB`;
  return `${(n / 1024 / 1024).toFixed(2)} MiB`;
}

/** 把路径固定在某个目录内再删除，避免误删。 */
function safeRemove(target, root, { recursive = true } = {}) {
  const resolved = path.resolve(target);
  const rootResolved = path.resolve(root);
  if (resolved !== rootResolved && !resolved.startsWith(rootResolved + path.sep)) {
    die(`内部错误：拒绝删除工作目录之外的路径 ${resolved}`);
  }
  fs.rmSync(resolved, { recursive, force: true });
}

/** 去注释、去字符串，只留代码骨架，用于判断宿主全局是否真的被引用。 */
function codeOnly(text) {
  let out = '';
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    const n = text[i + 1];
    if (c === '/' && n === '/') {
      while (i < text.length && text[i] !== '\n') i++;
      out += '\n';
    } else if (c === '/' && n === '*') {
      i += 2;
      while (i < text.length && !(text[i] === '*' && text[i + 1] === '/')) {
        out += text[i] === '\n' ? '\n' : ' ';
        i++;
      }
      i++;
    } else if (c === '"') {
      if (text.startsWith('"""', i)) {
        i += 3;
        while (i < text.length && !text.startsWith('"""', i)) {
          out += text[i] === '\n' ? '\n' : ' ';
          i++;
        }
        i += 2;
      } else {
        i++;
        while (i < text.length && text[i] !== '"') {
          if (text[i] === '\\') i++;
          out += text[i] === '\n' ? '\n' : ' ';
          i++;
        }
      }
    } else if (c === "'") {
      i++;
      while (i < text.length && text[i] !== "'") {
        if (text[i] === '\\') i++;
        out += ' ';
        i++;
      }
    } else {
      out += c;
    }
  }
  return out;
}

const escapeRe = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');

const PACKAGE_RE = /^\s*package\s+([A-Za-z_][\w.]*)\s*$/m;
const DECLARATION_RE = (name) =>
  new RegExp(
    `^\\s*(?:(?:private|internal|public|protected|open|abstract|sealed|data|enum|annotation|value|inline|actual|expect|external|tailrec|operator|infix|suspend|const|lateinit)\\s+)*(?:val|var|fun|class|object|interface|typealias)\\s+\`?${escapeRe(name)}\`?\\b`,
    'm',
  );

function packageOf(text) {
  const m = PACKAGE_RE.exec(text);
  return m ? m[1] : '';
}

function packageDir(pkg) {
  return pkg ? pkg.split('.').join(path.sep) : '';
}

function kebabToPascal(name) {
  return name
    .split(/[^A-Za-z0-9]+/)
    .filter(Boolean)
    .map((s) => s[0].toUpperCase() + s.slice(1))
    .join('');
}

// ───────────────────────────── 源码准备 ─────────────────────────────

function collectSources(sourcePath) {
  if (!fs.existsSync(sourcePath)) die(`--source 不存在：${sourcePath}`);
  const st = fs.statSync(sourcePath);
  if (st.isFile()) {
    if (!sourcePath.endsWith('.kt')) die(`--source 是文件但不是 .kt：${sourcePath}`);
    return { root: path.dirname(sourcePath), files: [sourcePath], kind: 'file' };
  }
  if (!st.isDirectory()) die(`--source 既不是文件也不是目录：${sourcePath}`);
  const files = walkFiles(sourcePath, (p) => p.endsWith('.kt'));
  if (files.length === 0) die(`目录里没有找到 .kt 文件：${sourcePath}`);
  return { root: sourcePath, files, kind: 'dir' };
}

/**
 * lazy chunk 不能链接 ca.kotlin.core。历史源文件里常见的 `import ca.kotlin.core.*`
 * 是迁移残留，这里剥掉；显式 import 单个 core 符号则视为硬依赖，直接报错。
 */
function sanitizeSources(files) {
  const texts = new Map();
  const stripped = [];
  for (const file of files) {
    const original = fs.readFileSync(file, 'utf8');
    let removed = 0;
    const kept = [];
    original.split('\n').forEach((line, idx) => {
      if (/^\s*import\s+ca\.kotlin\.core\.\*\s*$/.test(line)) {
        removed++;
        return;
      }
      if (/^\s*import\s+ca\.kotlin\.core\.[A-Za-z_][\w.]*\s*$/.test(line)) {
        die(
          `${rel(file)}:${idx + 1} 显式 import 了 ca.kotlin.core，lazy chunk 不能链接 core。\n` +
            `请先让该文件只通过 dynamic 宿主 shim / api 访问外部能力，或把这段依赖拆回 core。`,
        );
      }
      kept.push(line);
    });
    const text = kept.join('\n');
    texts.set(file, text);
    if (removed > 0) stripped.push(`${rel(file)} (${removed} 处)`);
  }
  return { texts, stripped };
}

/** 解析 --install 函数所在的包，返回可直接调用的 FQN。 */
function resolveInstallFqn(files, texts, fn) {
  if (fn.includes('.')) return fn;
  const escaped = escapeRe(fn);
  const fnRe = new RegExp(`(?:^|[\\s{;])fun\\s+(?:<[^>]*>\\s*)?\`?${escaped}\`?\\s*\\(`, 'm');
  const hits = [];
  const topFns = new Set();
  for (const file of files) {
    const text = texts.get(file);
    const code = codeOnly(text);
    const pkg = packageOf(text);
    if (fnRe.test(code)) hits.push({ file, pkg });
    for (const m of code.matchAll(/^\s*fun\s+(?:<[^>]*>\s*)?`?([A-Za-z_]\w*)`?\s*\(/gm)) topFns.add(m[1]);
  }
  if (hits.length === 0) {
    const hint = [...topFns].slice(0, 12).join(', ');
    die(
      `在源码里找不到安装入口函数 ${fn}。\n` +
        (hint ? `源文件顶层函数有：${hint}\n` : '') +
        `可以用 --install <包名.函数名> 或 --main 自定义入口。`,
    );
  }
  const pkgs = new Set(hits.map((h) => h.pkg));
  if (pkgs.size > 1) {
    die(
      `安装入口 ${fn} 同时出现在多个包里，无法自动消歧：\n` +
        hits.map((h) => `  - ${h.pkg || '(默认包)'}  (${rel(h.file)})`).join('\n') +
        `\n请改用 --install <包名.${fn}>。`,
    );
  }
  const pkg = hits[0].pkg;
  return pkg ? `${pkg}.${fn}` : fn;
}

/** 为每个包生成宿主全局 shim（android / MapScript / com / --shim 补充项）。 */
function buildShimFiles(files, texts, shimNames) {
  const byPackage = new Map();
  for (const file of files) {
    const text = texts.get(file);
    const pkg = packageOf(text);
    if (!byPackage.has(pkg)) byPackage.set(pkg, []);
    byPackage.get(pkg).push({ file, code: codeOnly(text) });
  }
  const shimFiles = new Map();
  for (const [pkg, entries] of byPackage) {
    const needed = [];
    for (const name of shimNames) {
      if (entries.some((e) => DECLARATION_RE(name).test(e.code))) continue;
      const refRe = new RegExp(`(?<![\\w.$])\`?${escapeRe(name)}\`?\\b`);
      if (!entries.some((e) => refRe.test(e.code))) continue;
      needed.push(name);
    }
    if (needed.length === 0) continue;
    const decls = needed.map((n) => `val ${n}: dynamic = js("${n}")`).join('\n');
    const content =
      `// 由 scripts/build-lazy-umd.mjs 生成：CA 宿主（Rhino）提供的全局对象。\n` +
      `// 这些名字不能从 ca.kotlin.core 拿；lazy chunk 只通过全局访问。\n` +
      (pkg ? `package ${pkg}\n\n` : '') +
      decls +
      '\n';
    const relPath = path.join(packageDir(pkg), '__LazyHostShims.kt');
    shimFiles.set(relPath, content);
  }
  return shimFiles;
}

function buildEntryFile(opts, files, texts) {
  let body;
  if (opts.main) {
    body = opts.main
      .split('\n')
      .map((line) => (line.trim() ? `    ${line}` : ''))
      .join('\n');
  } else {
    const fqn = resolveInstallFqn(files, texts, opts.install);
    body = `    ${fqn}(${opts.callArg || 'js("CA")'})`;
  }
  return (
    '// 由 scripts/build-lazy-umd.mjs 生成，不要手改。\n' +
    'package ca.kotlin.lazyentry\n\n' +
    'fun main() {\n' +
    body +
    '\n}\n'
  );
}

function writeIfChanged(file, content) {
  ensureDir(path.dirname(file));
  if (fs.existsSync(file) && fs.readFileSync(file, 'utf8') === content) return false;
  fs.writeFileSync(file, content);
  return true;
}

function prepareWorkTree(workDir, source, texts, shimFiles, entryFile, clean) {
  const srcDir = path.join(workDir, 'src');
  if (clean) {
    safeRemove(workDir, workDir);
  }
  ensureDir(srcDir);

  const desired = new Map();
  for (const file of source.files) {
    const relPath = path.relative(source.root, file);
    desired.set(path.join(srcDir, relPath), texts.get(file));
  }
  for (const [relPath, content] of shimFiles) desired.set(path.join(srcDir, relPath), content);
  desired.set(path.join(srcDir, '__LazyEntry.kt'), entryFile);

  // 清掉上一轮残留、这一轮不再需要的 .kt（保证增量正确）。
  for (const file of walkFiles(srcDir, (p) => p.endsWith('.kt'))) {
    if (!desired.has(file)) {
      safeRemove(file, srcDir, { recursive: false });
    }
  }
  let written = 0;
  for (const [file, content] of desired) {
    if (writeIfChanged(file, content)) written++;
  }
  return written;
}

function writeGradleProject(workDir, name) {
  const settings =
    `// 由 scripts/build-lazy-umd.mjs 生成，不要手改。\n` + `rootProject.name = "${name}"\n`;
  const build =
    `// 由 scripts/build-lazy-umd.mjs 生成，不要手改。\n` +
    `plugins { kotlin("multiplatform") version "${KOTLIN_VERSION}" }\n\n` +
    `repositories { mavenCentral() }\n\n` +
    `kotlin {\n` +
    `    js(IR) {\n` +
    `        browser()\n` +
    `        binaries.executable()\n` +
    `    }\n` +
    `    sourceSets {\n` +
    `        getByName("jsMain") { kotlin.setSrcDirs(listOf("src")) }\n` +
    `    }\n` +
    `}\n\n` +
    `// 本流水线只跑 compileSync；npm 依赖由宿主仓库的 node_modules 缓存提供。\n` +
    `tasks.matching { it.name == "kotlinNpmInstall" }.configureEach { enabled = false }\n`;
  writeIfChanged(path.join(workDir, 'settings.gradle.kts'), settings);
  writeIfChanged(path.join(workDir, 'build.gradle.kts'), build);
}

function validateNodeModules(cacheDir) {
  if (!fs.existsSync(cacheDir) || !fs.statSync(cacheDir).isDirectory()) {
    die(
      `node_modules 缓存不存在：${cacheDir}\n` +
        `本流水线不自己安装 npm 依赖，需要复用 build/ca-kotlin 已生成的缓存。\n` +
        `请先在主构建（npm run build 或 shellBuildDebug）跑一次会触发 kotlinNpmInstall 的 Gradle 构建，或传 --node-modules <已有目录>。`,
      1,
    );
  }
}

function ensureNodeModulesCache(workDir, cacheDir) {
  validateNodeModules(cacheDir);
  const buildJs = path.join(workDir, 'build', 'js');
  ensureDir(buildJs);
  const link = path.join(buildJs, 'node_modules');
  let needLink = true;
  let exists = false;
  try {
    const lst = fs.lstatSync(link);
    exists = true;
    if (lst.isSymbolicLink()) {
      try {
        if (fs.realpathSync(link) === fs.realpathSync(cacheDir)) needLink = false;
      } catch {
        // 断链（旧 split 路径等）：下面删掉重连
      }
    }
  } catch {
    /* 不存在：下面创建 */
  }
  if (needLink) {
    if (exists) safeRemove(link, workDir);
    fs.symlinkSync(cacheDir, link, 'dir');
  }
}

// ───────────────────────────── Gradle ─────────────────────────────

function runGradle(workDir, verbose) {
  const args = ['-p', workDir, 'jsProductionExecutableCompileSync', '--console=plain'];
  const started = Date.now();
  const res = spawnSync(GRADLEW, args, {
    cwd: REPO_ROOT,
    encoding: 'utf8',
    timeout: GRADLE_TIMEOUT_MS,
    maxBuffer: 64 * 1024 * 1024,
  });
  const output = `${res.stdout || ''}${res.stderr || ''}`;
  if (verbose) log(output);
  if (res.error) {
    die(`执行 Gradle 失败：${res.error.message}\n包装脚本：${GRADLEW}`, 1);
  }
  if (res.status !== 0) {
    const tail = output.trim().split('\n').slice(-40).join('\n');
    const unresolved = [...new Set([...output.matchAll(/Unresolved reference(?::\s*'?([A-Za-z_]\w*)'?)?/g)].map((m) => m[1]).filter(Boolean))];
    let hint = '';
    if (unresolved.length) {
      hint =
        `\n未解析的符号：${unresolved.join(', ')}\n` +
        `  - 若是宿主全局（android/MapScript/com 等），用 --shim 补：--shim ${unresolved.join(',')}\n` +
        `  - 若是 ca.kotlin.core 的函数/类型，说明这段源码还不能 lazy（需要先改成 dynamic 宿主访问）。`;
    }
    die(`Gradle 编译失败（退出码 ${res.status}）：\n${tail}${hint}`, 1);
  }
  return { seconds: ((Date.now() - started) / 1000).toFixed(1), output };
}

function findBuiltJs(workDir, name) {
  const direct = path.join(workDir, 'build', 'compileSync', 'js', 'main', 'productionExecutable', 'kotlin', `${name}.js`);
  if (fs.existsSync(direct)) return direct;
  const hits = walkFiles(path.join(workDir, 'build'), (p) => path.basename(p) === `${name}.js`);
  if (hits.length === 1) return hits[0];
  die(
    `Gradle 结束但找不到产物 ${name}.js。\n` +
      (hits.length ? `候选：\n${hits.map((h) => `  ${h}`).join('\n')}` : `检查 work 目录：${workDir}`),
    1,
  );
}

// ───────────────────────────── 共享 stdlib ─────────────────────────────

function parseStdlibExports(source) {
  const table = new Map();
  const re = /^\s*_\.\$_\$\.([A-Za-z0-9_$]+)\s*=\s*([^;]+);\s*$/gm;
  for (const m of source.matchAll(re)) table.set(m[1], m[2].trim());
  return table;
}

function stdlibPath(opts) {
  if (opts.sharedStdlib) {
    const p = path.resolve(process.cwd(), opts.sharedStdlib);
    if (!fs.existsSync(p)) die(`--shared-stdlib 不存在：${p}`);
    return p;
  }
  const candidates = [
    DEFAULT_SHARED_STDLIB,
    path.join(REPO_ROOT, 'build/ca-kotlin/compileSync/js/main/productionExecutable/kotlin/kotlin-kotlin-stdlib.js'),
  ];
  const hit = candidates.find((p) => fs.existsSync(p));
  if (!hit) {
    die(
      `找不到共享 stdlib：\n  ${candidates.join('\n  ')}\n` +
        `请先构建 CA 的 Kotlin/JS（产生 compileSync 产物），或用 --shared-stdlib 指定。`,
    );
  }
  return hit;
}

/**
 * 单包编译的 stdlib 导出表是「本程序 DCE 后重新编号」的（a/b/c…），
 * 与共享 stdlib 的编号不同。按导出符号名把 chunk 里的引用重映射过去。
 */
function remapSharedStdlib(opts, workDir, jsText, sharedPath) {
  const refs = [...new Set([...jsText.matchAll(/kotlin_kotlin\.\$_\$\.([A-Za-z0-9_$]+)/g)].map((m) => m[1]))];
  const lazyStdlib = path.join(
    workDir,
    'build/compileSync/js/main/productionExecutable/kotlin/kotlin-kotlin-stdlib.js',
  );
  const emptyResult = { text: jsText, sharedPath, total: 0, changed: [] };
  if (!fs.existsSync(lazyStdlib)) {
    if (refs.length === 0) return emptyResult;
    die(`找不到本次构建自带的 stdlib：${lazyStdlib}\n用 --no-stdlib-remap 可跳过共享 stdlib 对齐。`, 1);
  }
  const lazyTable = parseStdlibExports(fs.readFileSync(lazyStdlib, 'utf8'));
  if (lazyTable.size === 0 && refs.length === 0) {
    // 纯业务代码可能一个 stdlib 符号都不用：UMD 连 './kotlin-kotlin-stdlib.js' 都不依赖。
    return emptyResult;
  }
  if (lazyTable.size === 0) {
    die(`无法解析 ${rel(lazyStdlib)} 的导出表（Kotlin 版本可能变化）。用 --no-stdlib-remap 跳过。`, 1);
  }
  const sharedTable = parseStdlibExports(fs.readFileSync(sharedPath, 'utf8'));
  if (sharedTable.size === 0) {
    die(`无法解析共享 stdlib 的导出表：${sharedPath}\n用 --no-stdlib-remap 跳过。`, 1);
  }
  const symbolToShared = new Map([...sharedTable].map(([idx, symbol]) => [symbol, idx]));

  const mappings = [];
  const missing = [];
  for (const idx of refs) {
    const symbol = lazyTable.get(idx);
    if (!symbol) {
      missing.push(`lazy 索引 ${idx}（本包 stdlib 表里没有）`);
      continue;
    }
    const sharedIdx = symbolToShared.get(symbol);
    if (!sharedIdx) {
      missing.push(`${symbol}（lazy 索引 ${idx}，共享 stdlib 未导出）`);
      continue;
    }
    mappings.push({ idx, sharedIdx, symbol });
  }
  if (missing.length) {
    die(
      `chunk 依赖的 ${missing.length} 个 stdlib 符号在共享 stdlib 里不存在：\n` +
        missing.map((m) => `  - ${m}`).join('\n') +
        `\n共享 stdlib 是按 core 程序 DCE 出来的；请让 core 侧也用到这些符号，` +
        `或重新生成包含全部导出的共享 stdlib。\n` +
        `（临时绕过：--no-stdlib-remap，但运行时会错绑，不推荐。）`,
      1,
    );
  }
  let out = jsText;
  const changed = [];
  for (const { idx, sharedIdx } of mappings) {
    if (idx === sharedIdx) continue;
    changed.push(`${idx}→${sharedIdx}`);
    out = out.replace(
      new RegExp(`kotlin_kotlin\\.\\$_\\$\\.${escapeRe(idx)}(?![A-Za-z0-9_$])`, 'g'),
      `kotlin_kotlin.$_$.${sharedIdx}`,
    );
  }
  return { text: out, sharedPath, total: mappings.length, changed };
}

// ───────────────────────────── 运行自检 ─────────────────────────────

function magicHost() {
  const magic = () =>
    new Proxy(function () {}, {
      get(_t, prop) {
        if (prop === Symbol.toPrimitive) return () => 0;
        if (prop === 'length') return 0;
        if (prop === 'toString') return () => '';
        if (prop === Symbol.iterator) return function* () {};
        return magic();
      },
      set() {
        return true;
      },
      apply() {
        return magic();
      },
      construct() {
        return magic();
      },
    });
  return magic;
}

/**
 * 用 Node vm 复刻 native 的加载顺序：先按 fake module 载入共享 stdlib，
 * 再在「没有 define / exports」的全局里执行 lazy UMD（走 browser 分支）。
 * 宿主对象用全通配 Proxy 模拟，只能证明「能加载、能执行 main」，不能替代真机。
 */
function verifyRuntime(opts, jsText, sharedStdlibPath, sourceTexts) {
  const magic = magicHost();
  const sandbox = { console };
  sandbox.globalThis = sandbox;
  const hostNames = new Set([...opts.shims, 'android', 'MapScript', 'com', 'G', 'Threads', 'PopupPage', 'SimpleListAdapter']);
  for (const text of sourceTexts) {
    for (const m of text.matchAll(/\bjs\(\s*"([A-Za-z_]\w*)"\s*\)/g)) hostNames.add(m[1]);
  }
  for (const n of hostNames) sandbox[n] = magic();
  sandbox.CA = {}; // 入口通常拿 js("CA")；--main 模式也给它一个空对象
  const ctx = vm.createContext(sandbox);

  const stdlib = fs.readFileSync(sharedStdlibPath, 'utf8');
  const wrapper =
    '(function(){var module={exports:{}};var exports=module.exports;\n' +
    stdlib +
    "\n;globalThis['kotlin-kotlin-stdlib']=module.exports;})()";
  vm.runInContext(wrapper, ctx, { filename: 'shared-stdlib.js', timeout: 20000 });
  if (!sandbox['kotlin-kotlin-stdlib'] || !sandbox['kotlin-kotlin-stdlib'].$_$) {
    return { ok: false, reason: '共享 stdlib 载入后没有 $_$ 导出表（不是 UMD/CommonJS 产物？）' };
  }
  try {
    vm.runInContext(jsText, ctx, { filename: 'lazy-chunk.js', timeout: 30000 });
  } catch (err) {
    return { ok: false, reason: `${(err && err.name) || 'Error'}: ${(err && err.message) || err}` };
  }
  if (opts.install) {
    const count = Object.keys(sandbox.CA || {}).length;
    if (count === 0) return { ok: false, reason: 'main 执行了，但 CA 上没有任何成员被安装' };
    return { ok: true, installed: count };
  }
  return { ok: true, installed: null };
}

// ───────────────────────────── Rhino jar ─────────────────────────────

const RHINO_HELPER_JAVA = `import org.mozilla.javascript.CompilerEnvirons;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.optimizer.ClassCompiler;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.jar.*;

public class RhinoJar {
  public static void main(String[] args) throws Exception {
    if (args.length < 3) {
      System.err.println("usage: RhinoJar <source.js> <out.jar> <mainClass>");
      System.exit(2);
    }
    String source = Files.readString(Path.of(args[0]), StandardCharsets.UTF_8);
    CompilerEnvirons env = new CompilerEnvirons();
    env.setLanguageVersion(Context.VERSION_ES6);
    env.setOptimizationLevel(9);
    ClassCompiler compiler = new ClassCompiler(env);
    Object[] classes = compiler.compileToClassFiles(
        source, Path.of(args[0]).getFileName().toString(), 1, args[2]);
    try (JarOutputStream jar = new JarOutputStream(new FileOutputStream(args[1]))) {
      for (int i = 0; i < classes.length; i += 2) {
        jar.putNextEntry(new JarEntry(((String) classes[i]).replace('.', '/') + ".class"));
        jar.write((byte[]) classes[i + 1]);
        jar.closeEntry();
      }
    }
    System.out.println("classes=" + (classes.length / 2) + " bytes=" + new File(args[1]).length());
  }
}
`;

function findRhinoJar(opts) {
  const explicit = opts.rhinoJar || process.env.RHINO_JAR;
  if (explicit) {
    const p = path.resolve(process.cwd(), explicit);
    if (!fs.existsSync(p)) die(`--rhino-jar / RHINO_JAR 指向的 jar 不存在：${p}`, 1);
    return p;
  }
  const base = path.join(os.homedir(), '.gradle/caches/modules-2/files-2.1/org.mozilla/rhino');
  if (!fs.existsSync(base)) {
    die(
      `找不到 Rhino。请安装 org.mozilla:rhino:1.9.2（Gradle 缓存路径 ${base}），` +
        `或传 --rhino-jar / 设置 RHINO_JAR。`,
      1,
    );
  }
  const jars = walkFiles(base, (p) => /(^|\/)rhino-\d[\w.-]*\.jar$/.test(p), { skipDirs: new Set() });
  if (jars.length === 0) die(`Gradle 缓存里没有 rhino-*.jar：${base}`, 1);
  const versionOf = (p) => (path.basename(p).match(/^rhino-([\d.]+)\.jar$/)?.[1] || '0')
    .split('.')
    .map((n) => parseInt(n, 10) || 0);
  jars.sort((a, b) => {
    const va = versionOf(a);
    const vb = versionOf(b);
    for (let i = 0; i < Math.max(va.length, vb.length); i++) {
      const d = (vb[i] || 0) - (va[i] || 0);
      if (d) return d;
    }
    return 0;
  });
  return jars[0];
}

function which(cmd) {
  const res = spawnSync(cmd, ['-version'], { encoding: 'utf8' });
  return res.error ? null : cmd;
}

function buildJar(opts, workDir, artifactDir, jsPath, name) {
  const rhinoJar = findRhinoJar(opts);
  const javac = which('javac');
  if (!javac) die('需要 JDK 的 javac 来编译 Rhino 辅助类，但 PATH 里没有 javac。', 1);
  const java = which('java');
  if (!java) die('需要 java 来运行 Rhino ClassCompiler，但 PATH 里没有 java。', 1);

  const helperDir = path.join(workDir, '.rhino');
  ensureDir(helperDir);
  const javaFile = path.join(helperDir, 'RhinoJar.java');
  const classFile = path.join(helperDir, 'RhinoJar.class');
  // 总是重编，避免复用旧 JDK 生成的 RhinoJar.class（运行 java 可能是 JBR 17）。
    if (writeIfChanged(javaFile, RHINO_HELPER_JAVA) || true) {
    const comp = spawnSync(javac, ['--release', '17', '-cp', rhinoJar, '-d', helperDir, javaFile], { encoding: 'utf8' });
    if (comp.status !== 0) {
      die(`编译 RhinoJar.java 失败：\n${(comp.stderr || comp.stdout || '').trim()}`, 1);
    }
  }

  const mainClass = opts.jarMainClass || `ca.generated.${kebabToPascal(name) || 'LazyChunk'}Main`;
  const jarPath = path.join(artifactDir, `${name}.jar`);
  safeRemove(jarPath, artifactDir, { recursive: false });
  const res = spawnSync(java, ['-cp', `${rhinoJar}${path.delimiter}${helperDir}`, 'RhinoJar', jsPath, jarPath, mainClass], {
    encoding: 'utf8',
    maxBuffer: 16 * 1024 * 1024,
  });
  if (res.status !== 0) {
    die(
      `Rhino ClassCompiler 失败（退出码 ${res.status}）：\n${(res.stderr || res.stdout || '').trim()}\n` +
        `提示：超过 64 KiB 或含不支持的语法时无法成 jar。`,
      1,
    );
  }
  const m = /classes=(\d+) bytes=(\d+)/.exec(res.stdout || '');
  if (!m) die(`Rhino 输出无法解析：${(res.stdout || '').trim()}`, 1);
  const classes = Number(m[1]);
  const bytes = Number(m[2]);
  if (!fs.existsSync(jarPath) || fs.statSync(jarPath).size === 0) die(`jar 没有生成：${jarPath}`, 1);
  return { path: jarPath, classes, bytes, ok: classes > 0 };
}

// ───────────────────────────── 主流程 ─────────────────────────────

function run(opts) {
  const sourcePath = path.resolve(process.cwd(), opts.source);
  const source = collectSources(sourcePath);
  const { texts, stripped } = sanitizeSources(source.files);

  let name = opts.name || `lazy-${defaultStem(sourcePath)}`;
  const sanitized = name
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9_-]+/g, '-')
    .replace(/-{2,}/g, '-')
    .replace(/^-+|-+$/g, '');
  if (!/^[a-z]/.test(sanitized)) die(`--name 需要以小写字母开头：${name}`);
  if (sanitized !== name) {
    log(`名称已规范化为 ${sanitized}（原：${name}）`);
    name = sanitized;
  } else {
    name = sanitized;
  }

  const outRoot = opts.out ? path.resolve(process.cwd(), opts.out) : DEFAULT_OUT_ROOT;
  const artifactDir = path.join(outRoot, name);
  const workDir = path.join(artifactDir, 'work');
  const nodeModules = opts.nodeModules
    ? path.resolve(process.cwd(), opts.nodeModules)
    : DEFAULT_NODE_MODULES;

  if (!fs.existsSync(GRADLEW)) die(`找不到 Gradle wrapper：${GRADLEW}`);
  // 先做环境校验再开跑，避免编了几分钟后才发现 node_modules / stdlib 路径不对。
  validateNodeModules(nodeModules);
  const sharedStdlib = opts.remap ? stdlibPath(opts) : null;

  log(`── lazy UMD · ${name} ─────────────────────────────`);
  log(`source      ${showPath(sourcePath)}${source.kind === 'dir' ? ` （目录，${source.files.length} 个 .kt）` : ''}`);
  if (stripped.length) log(`strip       import ca.kotlin.core.* ← ${stripped.join(', ')}`);

  const entryFile = buildEntryFile(opts, source.files, texts);
  const shimFiles = buildShimFiles(source.files, texts, opts.shims);
  if (shimFiles.size) {
    const names = [...shimFiles.values()]
      .flatMap((c) => [...c.matchAll(/^val (\w+): dynamic/mg)].map((m) => m[1]))
      .filter((v, i, a) => a.indexOf(v) === i);
    log(`shim        ${names.join(', ')}`);
  }

  const written = prepareWorkTree(workDir, source, texts, shimFiles, entryFile, opts.clean);
  writeGradleProject(workDir, name);
  ensureNodeModulesCache(workDir, nodeModules);
  log(`work        ${showPath(workDir)}${opts.clean ? ' （已清理）' : ''}${written ? `，更新 ${written} 个文件` : ''}`);

  log('gradle      jsProductionExecutableCompileSync …（首次 2–4 分钟）');
  const gradle = runGradle(workDir, opts.verbose);
  const compiledJs = findBuiltJs(workDir, name);
  log(`gradle      OK（${gradle.seconds}s）`);

  let jsText = fs.readFileSync(compiledJs, 'utf8');
  let remap = { total: 0, changed: [], sharedPath: null };
  if (opts.remap) {
    remap = remapSharedStdlib(opts, workDir, jsText, sharedStdlib);
    jsText = remap.text;
    log(
      `stdlib      ${showPath(remap.sharedPath)} · ${remap.total} 个导入` +
        (remap.total === 0
          ? '（本 chunk 不依赖 stdlib）'
          : remap.changed.length
            ? `，重映射 ${remap.changed.join(', ')}`
            : '，索引已对齐'),
    );
  } else {
    log('stdlib      跳过共享 stdlib 重映射（--no-stdlib-remap，运行时有错绑风险）');
  }

  // UMD 只允许依赖 kotlin-kotlin-stdlib（设备端只加载这一份共享 runtime）。
  const deps = [...jsText.matchAll(/\.\/(kotlin[_-][A-Za-z0-9_.-]+\.js)/g)].map((m) => m[1]);
  const extraDeps = deps.filter((d) => d !== 'kotlin-kotlin-stdlib.js' && d !== 'kotlin-kotlin-stdlib.mjs');
  if (extraDeps.length) {
    die(
      `产物还依赖其它 Kotlin 模块：${extraDeps.join(', ')}\n` +
        `设备端共享运行时只提供 kotlin-kotlin-stdlib；去掉源码里对应的依赖（例如 DOM API）后再编。`,
      1,
    );
  }

  // 去掉会指向 work 目录的 sourceMappingURL（重映射后 map 已失效）。
  jsText = jsText.replace(/^\/\/# sourceMappingURL=.*$/m, '');
  const jsOut = path.join(artifactDir, `${name}.js`);
  fs.writeFileSync(jsOut, jsText);
  const bytes = Buffer.byteLength(jsText);
  // 本次没要 jar 时删掉上一轮的旧 jar，避免交付到过期产物。
  const staleJar = path.join(artifactDir, `${name}.jar`);
  if (!opts.jar && fs.existsSync(staleJar)) {
    safeRemove(staleJar, artifactDir, { recursive: false });
    log('jar         已移除旧 jar（本次未传 --jar）');
  }
  const sizeOk = bytes <= JS_SIZE_LIMIT;
  log(`UMD         ${jsOut}`);
  log(`size        ${bytes} bytes (${humanBytes(bytes)})${sizeOk ? ' ✓ ≤ 64 KiB' : ' ⚠ > 64 KiB，无法直接 jar/dex'}`);

  if (opts.verify) {
    try {
      const verifyStdlib =
        remap.sharedPath ||
        (opts.sharedStdlib ? path.resolve(process.cwd(), opts.sharedStdlib) : DEFAULT_SHARED_STDLIB);
      const v = verifyRuntime(opts, jsText, verifyStdlib, [...texts.values()]);
      if (v.ok) {
        log(`runtime     OK${v.installed != null ? `（CA 上安装 ${v.installed} 个成员）` : ''}`);
      } else {
        log(`runtime     ⚠ 自检未通过（模拟宿主不完整时可忽略）：${v.reason}`);
      }
    } catch (err) {
      log(`runtime     ⚠ 自检异常：${err && err.message ? err.message : err}`);
    }
  }

  let jar = null;
  if (opts.jar) {
    log('jar         Rhino ClassCompiler …');
    jar = buildJar(opts, workDir, artifactDir, jsOut, name);
    log(`jar         ${jar.path}`);
    log(`classes     ${jar.classes}（${humanBytes(jar.bytes)}）`);
    if (!sizeOk) log('warning     JS 超过 64 KiB，jar 仍可能成 class，但 dex 单包上限需要继续拆。');
  }

  log('done        ' + (jar ? 'UMD + jar 就绪' : 'UMD 就绪'));
  return { name, source: sourcePath, jsPath: jsOut, bytes, jar };
}

function defaultStem(p) {
  const st = fs.statSync(p);
  const base = st.isDirectory() ? path.basename(p) : path.basename(p, path.extname(p));
  const stem = base.replace(/^CA/, '').replace(/Module$/, '').replace(/[^A-Za-z0-9]+/g, '');
  return (stem || 'chunk').toLowerCase();
}

// ───────────────────────────── entry ─────────────────────────────

try {
  const opts = parseArgs(process.argv.slice(2));
  run(opts);
} catch (err) {
  if (err instanceof CliError) {
    console.error(`\nerror: ${err.message}`);
    process.exit(err.exitCode);
  }
  console.error(`\nunexpected error: ${err && err.stack ? err.stack : err}`);
  process.exit(1);
}
