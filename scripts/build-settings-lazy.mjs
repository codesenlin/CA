#!/usr/bin/env node
/**
 * build-settings-lazy.mjs — 按 docs/settings-split-plan.md 的七块边界，
 * 把 src/jsMain/kotlin/ca/kotlin/ca/settings/ 下的源码逐块装配成独立源目录，调用 build-lazy-umd.mjs
 * 编成「共享 stdlib」的 lazy UMD（默认同时跑 Rhino ClassCompiler 打 jar）。
 *
 * 每块的源码 = SettingsCommon.kt + 本块文件（公共层每块各编一份，方案 §1.3）。
 *
 * 用法：
 *   node scripts/build-settings-lazy.mjs                 # 七块全跑（串行，每块 --jar）
 *   node scripts/build-settings-lazy.mjs --only paste    # 只跑一块
 *   node scripts/build-settings-lazy.mjs --only core,about --no-jar
 *
 * 产物：
 *   build/lazy-umd/settings-<part>/settings-<part>.js    UMD
 *   build/lazy-umd/settings-<part>/settings-<part>.jar   ClassCompiler 产物
 *   split/settings-<part>/settings-<part>.{js,jar}       交付副本（与 split/assist-* 同构）
 *
 * 验收：任一 chunk > 64 KiB、jar 失败或 class 数为 0 → 非 0 退出；> 43 KiB 只告警
 * （方案目标值，硬线 64 KiB）。
 */

import fs from 'node:fs';
import path from 'node:path';
import vm from 'node:vm';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const REPO_ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const SETTINGS_SRC = path.join(REPO_ROOT, 'src/jsMain/kotlin/ca/kotlin/ca/settings');
const LAZY_SCRIPT = path.join(REPO_ROOT, 'scripts/build-lazy-umd.mjs');
const DEFAULT_OUT = path.join(REPO_ROOT, 'build/lazy-umd');
const DEFAULT_DELIVER = path.join(REPO_ROOT, 'build/split');
const JS_HARD_LIMIT = 64 * 1024;
const JS_TARGET = 43 * 1024;

const CHUNKS = [
  {
    part: 'core',
    files: ['common/SettingsCommon.kt', 'core/SettingsCore.kt'],
    entry: { install: 'installCaSettingsCore' },
    desc: '门面块：showSettings / resetGUI + 15 个 API 占位',
  },
  {
    part: 'about',
    files: ['common/SettingsCommon.kt', 'about/SettingsAbout.kt'],
    entry: { main: 'ca.kotlin.ca.settings.installCaSettingsAbout(js("CA"))' },
    desc: '关于页（只注册页面，不覆盖 API）',
  },
  {
    part: 'performance',
    files: ['common/SettingsCommon.kt', 'performance/SettingsPerformance.kt'],
    entry: { main: 'ca.kotlin.ca.settings.installCaSettingsPerformance(js("CA"))' },
    desc: '性能与兼容性页（只注册页面，不覆盖 API）',
  },
  {
    part: 'appearance-intellisense',
    files: [
      'common/SettingsCommon.kt',
      'appearance-intellisense/SettingsAppearanceIntellisense.kt',
    ],
    entry: { main: 'ca.kotlin.ca.settings.installCaSettingsAppearanceIntellisense(js("CA"))' },
    desc: '外观 + 智能补全两页（只注册页面）',
  },
  {
    part: 'userdata-io',
    files: ['common/SettingsCommon.kt', 'userdata-io/SettingsUserdataIo.kt'],
    entry: { install: 'installCaSettingsUserdataIo' },
    desc: '用户数据页 + 导入/导出/错误记录（覆盖 4 个 API）',
  },
  {
    part: 'fcs-custom',
    files: ['common/SettingsCommon.kt', 'fcs-custom/SettingsFcsCustom.kt'],
    entry: { install: 'installCaSettingsFcsCustom' },
    desc: 'FCS 样式栏 + 自定义短语（覆盖 4 个 API）',
  },
  {
    part: 'paste',
    files: ['common/SettingsCommon.kt', 'paste/SettingsPaste.kt'],
    entry: { install: 'installCaSettingsPaste' },
    desc: '粘贴栏 + 粘贴实现（覆盖 5 个 API）',
  },
];

const USAGE = `用法：node scripts/build-settings-lazy.mjs [选项]

选项：
  --only <a,b,...>   只构建指定块（core/about/performance/appearance-intellisense/
                     userdata-io/fcs-custom/paste）
  --clean            清掉各块 work 目录后全量构建（默认增量）
  --no-jar           跳过 Rhino ClassCompiler（只出 UMD）
  --out <dir>        构建输出根目录（默认 build/lazy-umd）
  --deliver <dir>    交付副本目录（默认 split；传 "none" 则不复制）
  --smoke            构建后用 Node vm 做跨块冒烟（按 manifest 顺序加载七块 +
                     检查 15 个 API 占位/覆盖、页面注册表、根页分派、缺块降级）
  --smoke-only       只跑跨块冒烟，不构建
  --keep-going       某块失败后继续构建后面的块（默认 fail-fast）
  -h, --help         显示本帮助
`;

function parseArgs(argv) {
  const opts = {
    only: null,
    clean: false,
    jar: true,
    keepGoing: false,
    smoke: false,
    smokeOnly: false,
    out: DEFAULT_OUT,
    deliver: DEFAULT_DELIVER,
  };
  for (let i = 0; i < argv.length; i++) {
    const raw = argv[i];
    const eq = raw.indexOf('=');
    const key = eq === -1 ? raw : raw.slice(0, eq);
    const inline = eq === -1 ? undefined : raw.slice(eq + 1);
    const value = () => {
      if (inline !== undefined) return inline;
      const v = argv[++i];
      if (v === undefined) throw new Error(`参数 ${key} 缺少取值\n\n${USAGE}`);
      return v;
    };
    switch (key) {
      case '--only':
        opts.only = value().split(',').map((s) => s.trim()).filter(Boolean);
        break;
      case '--clean':
        opts.clean = true;
        break;
      case '--no-jar':
        opts.jar = false;
        break;
      case '--keep-going':
        opts.keepGoing = true;
        break;
      case '--smoke':
        opts.smoke = true;
        break;
      case '--smoke-only':
        opts.smoke = true;
        opts.smokeOnly = true;
        break;
      case '--out':
        opts.out = path.resolve(REPO_ROOT, value());
        break;
      case '--deliver': {
        const v = value();
        opts.deliver = v === 'none' ? null : path.resolve(REPO_ROOT, v);
        break;
      }
      case '-h':
      case '--help':
        console.log(USAGE);
        process.exit(0);
        break;
      default:
        throw new Error(`无法识别的参数：${raw}\n\n${USAGE}`);
    }
  }
  return opts;
}

function humanBytes(n) {
  return n >= 1024 * 1024 ? `${(n / 1024 / 1024).toFixed(2)} MB` : `${(n / 1024).toFixed(1)} KB`;
}

function ensureDir(dir) {
  fs.mkdirSync(dir, { recursive: true });
}

/** 把一个 chunk 的源码（common + 本块）摊平复制到 staging 目录。 */
function stageChunk(chunk, outRoot) {
  const staging = path.join(outRoot, 'settings-src', chunk.part);
  fs.rmSync(staging, { recursive: true, force: true });
  ensureDir(staging);
  for (const rel of chunk.files) {
    const from = path.join(SETTINGS_SRC, rel);
    if (!fs.existsSync(from)) throw new Error(`缺少源文件：${from}`);
    fs.copyFileSync(from, path.join(staging, path.basename(rel)));
  }
  return staging;
}

function runChunk(chunk, opts) {
  const staging = stageChunk(chunk, opts.out);
  const name = `settings-${chunk.part}`;
  const args = [
    LAZY_SCRIPT,
    '--source', staging,
    '--name', name,
    '--out', opts.out,
  ];
  if (chunk.entry.install) args.push('--install', chunk.entry.install);
  else args.push('--main', chunk.entry.main);
  if (opts.jar) args.push('--jar');
  if (opts.clean) args.push('--clean');

  console.log(`\n══ ${name} · ${chunk.desc}`);
  const res = spawnSync(process.execPath, args, {
    cwd: REPO_ROOT,
    encoding: 'utf8',
    stdio: ['ignore', 'pipe', 'pipe'],
    maxBuffer: 64 * 1024 * 1024,
    env: {
      ...process.env,
      JAVA_HOME: process.env.JAVA_HOME || '/usr/lib/jvm/java-25-openjdk-amd64',
    },
  });
  const output = `${res.stdout || ''}${res.stderr || ''}`;
  process.stdout.write(output);

  const sizeMatch = /^size\s+(\d+) bytes/m.exec(output);
  const classMatch = /^classes\s+(\d+)/m.exec(output);
  const jsPath = path.join(opts.out, name, `${name}.js`);
  const jarPath = path.join(opts.out, name, `${name}.jar`);
  const bytes = fs.existsSync(jsPath)
    ? fs.statSync(jsPath).size
    : sizeMatch
      ? Number(sizeMatch[1])
      : null;
  const classes = classMatch ? Number(classMatch[1]) : null;
  const ok = res.status === 0 && bytes !== null && bytes <= JS_HARD_LIMIT
    && (!opts.jar || (fs.existsSync(jarPath) && (classes || 0) > 0));

  const result = {
    part: chunk.part,
    name,
    bytes,
    classes,
    jar: fs.existsSync(jarPath) ? fs.statSync(jarPath).size : null,
    ok,
    exitCode: res.status,
    overTarget: bytes !== null && bytes > JS_TARGET,
  };

  if (result.ok && opts.deliver) {
    const dest = path.join(opts.deliver, name);
    fs.rmSync(dest, { recursive: true, force: true });
    ensureDir(dest);
    fs.copyFileSync(jsPath, path.join(dest, `${name}.js`));
    if (fs.existsSync(jarPath)) fs.copyFileSync(jarPath, path.join(dest, `${name}.jar`));
    console.log(`deliver     ${path.relative(REPO_ROOT, dest)}/`);
  }

  if (result.ok && result.overTarget) {
    console.log(`warning     ${name} 超过 43 KiB 目标（仍在 64 KiB 硬线内）`);
  }
  return result;
}

function printSummary(results) {
  console.log('\n══ 汇总 ═══════════════════════════════════════════════════════════════════');
  console.log('chunk'.padEnd(30) + 'UMD bytes'.padStart(11) + 'size'.padStart(10) +
    'classes'.padStart(9) + 'jar'.padStart(10) + '  status');
  for (const r of results) {
    const size = r.bytes === null ? '-' : humanBytes(r.bytes);
    console.log(
      r.name.padEnd(30) +
      String(r.bytes ?? '-').padStart(11) +
      size.padStart(10) +
      String(r.classes ?? '-').padStart(9) +
      (r.jar === null ? '-' : humanBytes(r.jar)).padStart(10) +
      '  ' + (r.ok ? (r.overTarget ? 'OK (>43KiB)' : 'OK') : `FAIL (exit ${r.exitCode})`),
    );
  }
  const failed = results.filter((r) => !r.ok);
  const over = results.filter((r) => r.ok && r.overTarget);
  console.log(
    `\n${results.length - failed.length}/${results.length} 通过` +
    (over.length ? `；${over.length} 块超过 43 KiB 目标（硬线 64 KiB）` : '；全部 ≤ 43 KiB 目标'),
  );
  if (failed.length) {
    console.log(`失败块：${failed.map((r) => r.name).join(', ')}`);
  }
}

// ───────────────────────────── 跨块冒烟（--smoke） ─────────────────────────────

const SMOKE_STDLIB = path.join(
  REPO_ROOT,
  'build/ca-kotlin/js/packages/ca-kotlin/kotlin/kotlin-kotlin-stdlib.js',
);

/** 全通配宿主：模拟 native 侧的 android / G / Common 等全局对象。 */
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
      set() { return true; },
      apply() { return magic(); },
      construct() { return magic(); },
    });
  return magic;
}

/**
 * 在 Node vm 里复刻 native 加载顺序：先共享 stdlib，再按 manifest 顺序执行七个 chunk UMD。
 * MapScript.global 指向脚本全局（页面注册表挂这里）；G.ui 同步执行回调，
 * 这样才能真的跑到根页与五个子页 builder。其余宿主用全通配 Proxy。
 */
function makeSmokeSandbox() {
  const magic = magicHost();
  const sandbox = { console };
  sandbox.globalThis = sandbox;
  sandbox.MapScript = new Proxy({ global: sandbox, host: 'Android' }, {
    get(target, p) { return p in target ? target[p] : magic(); },
  });
  sandbox.G = new Proxy({ ui: (f) => { f(); } }, {
    get(target, p) { return p in target ? target[p] : magic(); },
  });
  for (const n of ['android', 'com', 'Common', 'Log', 'Intl', 'ScriptInterface', 'PWM', 'BuildConfig',
    'ctx', 'UserManager', 'AndroidBridge', 'PushService', 'NeteaseAdapter', 'editable', 'Threads',
    'PopupPage', 'SimpleListAdapter']) {
    sandbox[n] = magic();
  }
  sandbox.__errors = [];
  sandbox.erp = (e) => { sandbox.__errors.push(String((e && e.message) || e)); };
  // CA 用「真实属性 + 兜底 magic」的 Proxy：能数 ownKeys，又能模拟真实 CA 上其它组成员
  // （settings / getVersionLabel / showMain / his ...）。settings 用真实对象。
  const caTarget = {};
  Object.defineProperty(caTarget, 'settings', {
    value: {}, writable: true, enumerable: false, configurable: true,
  });
  sandbox.CA = new Proxy(caTarget, {
    get(target, p) {
      if (p in target) return target[p];
      if (p === Symbol.toPrimitive) return () => 0;
      if (p === Symbol.iterator) return function* () {};
      return magic();
    },
    set(target, p, v) { target[p] = v; return true; },
    has() { return true; },
    ownKeys(target) { return Reflect.ownKeys(target); },
    getOwnPropertyDescriptor(target, p) {
      return { value: target[p], writable: true, enumerable: true, configurable: true };
    },
  });
  const ctx = vm.createContext(sandbox);
  const stdlib = fs.readFileSync(SMOKE_STDLIB, 'utf8');
  vm.runInContext(
    '(function(){var module={exports:{}};var exports=module.exports;\n' + stdlib +
    "\n;globalThis['kotlin-kotlin-stdlib']=module.exports;})()",
    ctx,
    { filename: 'shared-stdlib.js', timeout: 20000 },
  );
  return { sandbox, ctx };
}

function artifactPath(opts, name) {
  const dir = opts.deliver || opts.out;
  return path.join(dir, name, `${name}.js`);
}

function smokeCheck(state, name, fn) {
  try {
    const detail = fn();
    console.log(`PASS  ${name}${detail ? ' — ' + detail : ''}`);
    return true;
  } catch (e) {
    console.log(`FAIL  ${name} — ${(e && e.message) || e}`);
    state.ok = false;
    return false;
  }
}

function runSmoke(opts) {
  console.log('\n══ 跨块冒烟（Node vm，模拟 native 加载顺序）══════════════════════');
  if (!fs.existsSync(SMOKE_STDLIB)) {
    throw new Error(`缺少共享 stdlib：${SMOKE_STDLIB}；先跑一次主构建`);
  }
  const state = { ok: true };
  const load = (ctx, part) => {
    const name = `settings-${part}`;
    const file = artifactPath(opts, name);
    if (!fs.existsSync(file)) throw new Error(`缺少产物 ${file}（先构建全部七块）`);
    vm.runInContext(fs.readFileSync(file, 'utf8'), ctx, { filename: `${name}.js`, timeout: 30000 });
  };
  const parts = CHUNKS.map((c) => c.part);
  const isArr = Array.isArray;

  // 1) 全量加载：API 占位/覆盖 + 注册表 + 根页分派
  {
    const { sandbox, ctx } = makeSmokeSandbox();
    for (const p of parts) load(ctx, p);
    const api = sandbox.CA;
    const apiKeys = () => Object.keys(api).filter((k) => k !== 'settings');
    smokeCheck(state, 'CA 上安装 15 个成员', () => {
      const keys = apiKeys();
      if (keys.length !== 15) throw new Error(`实际 ${keys.length}: ${keys.join(',')}`);
      return keys.join(',');
    });
    smokeCheck(state, '页面注册表 5 项', () => {
      const pages = sandbox.CaSettings && sandbox.CaSettings.pages;
      if (!pages) throw new Error('CaSettings.pages 不存在');
      const want = ['about', 'appearance', 'intellisense', 'performance', 'userdata'];
      const keys = Object.keys(pages).sort();
      if (keys.join(',') !== want.join(',')) throw new Error(`实际 ${keys.join(',')}`);
      return keys.join(',');
    });
    smokeCheck(state, '15 个 API 均为函数、arity/self 语义保留', () => {
      const fns = ['showSettings', 'importSettings', 'exportSettings', 'manageErrors', 'listErrors',
        'resetGUI', 'showFCS', 'hideFCS', 'showCustomExpression', 'showCustomExpEdit',
        'isMinecraftTextbox', 'performPaste', 'showPaste', 'hidePaste', 'showPasteDelaySet'];
      const bad = fns.filter((k) => typeof api[k] !== 'function');
      if (bad.length) throw new Error('非函数: ' + bad.join(','));
      for (const k of ['showPaste', 'showFCS', 'showCustomExpEdit', 'showSettings']) {
        if (api[k].name !== 'self') throw new Error(`${k}.name=${api[k].name}`);
      }
      if (api.showFCS.length !== 1 || api.showPaste.length !== 0) throw new Error('arity 不对');
      return '15/15';
    });
    smokeCheck(state, 'isMinecraftTextbox 走真实实现（覆盖生效）', () => {
      for (const pkg of ['net.zhuoweizhang.mcpelauncher.pro', 'net.zhuoweizhang.mcpelauncher']) {
        if (api.isMinecraftTextbox(pkg) !== true) throw new Error(`${pkg} 应为 true`);
      }
      return '真机包名命中';
    });
    smokeCheck(state, 'showSettings() 构建根页 + 五张子页（跨块分派）', () => {
      api.showSettings();
      const self = api.showSettings;
      if (!isArr(self.root) || self.root.length === 0) throw new Error('root 不是非空数组');
      const sizes = {};
      for (const k of ['performance', 'about', 'appearance', 'intellisense', 'userdata']) {
        if (!isArr(self[k])) throw new Error(`showSettings.${k} 不是数组`);
        if (self[k].length === 0) throw new Error(`showSettings.${k} 为空`);
        sizes[k] = self[k].length;
      }
      return `root=${self.root.length}, ` + Object.entries(sizes).map(([k, v]) => `${k}=${v}`).join(', ');
    });
    smokeCheck(state, 'resetGUI 可调用（core 真实实现）', () => { api.resetGUI(); return 'ok'; });
  }

  // 2) 只加载 core：缺块降级
  {
    const { sandbox, ctx } = makeSmokeSandbox();
    load(ctx, 'core');
    const api = sandbox.CA;
    smokeCheck(state, '仅 core：15 个成员仍齐全、占位不抛错', () => {
      const n = Object.keys(api).filter((k) => k !== 'settings').length;
      if (n !== 15) throw new Error('成员数 ' + n);
      api.importSettings(() => {});
      api.exportSettings();
      api.manageErrors();
      api.showFCS('x', 1);
      api.hidePaste();
      api.showPasteDelaySet(() => {});
      if (api.isMinecraftTextbox('net.zhuoweizhang.mcpelauncher') !== false) {
        throw new Error('占位应返回 false');
      }
      const errs = (sandbox.__errors || []).filter((m) => m.includes('settings chunk not loaded'));
      if (errs.length === 0) throw new Error('缺块调用没有记录 erp 日志');
      return `占位调用均记录日志（${errs.length} 次）`;
    });
    smokeCheck(state, '仅 core：showSettings() 页面退化为空页，不抛错', () => {
      api.showSettings();
      const self = api.showSettings;
      for (const k of ['performance', 'about', 'appearance', 'userdata']) {
        if (!isArr(self[k]) || self[k].length !== 0) throw new Error(`${k} 应为空页`);
      }
      // 根页总会把 intellisense 包装成 1 个 dynamic parser 区（方案 §4.3 保留的分派逻辑）
      if (!isArr(self.intellisense) || self.intellisense.length > 1) {
        throw new Error(`intellisense 只应有 parser 动态区，实际 ${self.intellisense && self.intellisense.length}`);
      }
      return '性能/关于/外观/用户数据空页，intellisense 仅 parser 动态区';
    });
  }

  // 3) 缺 about：其它页正常
  {
    const { sandbox, ctx } = makeSmokeSandbox();
    for (const p of parts) if (p !== 'about') load(ctx, p);
    smokeCheck(state, '缺 about：设置仍可打开，只有 about 空页', () => {
      const api = sandbox.CA;
      api.showSettings();
      const self = api.showSettings;
      if (self.about.length !== 0) throw new Error('about 应空页');
      for (const k of ['performance', 'appearance', 'intellisense', 'userdata']) {
        if (self[k].length === 0) throw new Error(`${k} 不应为空`);
      }
      return 'ok';
    });
  }

  console.log(state.ok ? '跨块冒烟：全部通过' : '跨块冒烟：存在失败项');
  return state.ok;
}

function main() {
  const opts = parseArgs(process.argv.slice(2));
  let chunks = CHUNKS;
  if (opts.only) {
    const known = new Set(CHUNKS.map((c) => c.part));
    const unknown = opts.only.filter((p) => !known.has(p));
    if (unknown.length) throw new Error(`未知的块：${unknown.join(', ')}\n可用：${[...known].join(', ')}`);
    chunks = CHUNKS.filter((c) => opts.only.includes(c.part));
  }
  if (!fs.existsSync(path.join(REPO_ROOT, 'build/ca-kotlin/js/packages/ca-kotlin/kotlin/kotlin-kotlin-stdlib.js'))) {
    console.warn(
      'warning  共享 stdlib 不存在；build-lazy-umd 会回退到 compileSync 产物路径，' +
      '若仍失败请先跑一次主构建（node ./tools/main.mjs shellBuildDebug）。',
    );
  }

  const results = [];
  if (!opts.smokeOnly) {
    for (const chunk of chunks) {
      const result = runChunk(chunk, opts);
      results.push(result);
      if (!result.ok && !opts.keepGoing) {
        printSummary(results);
        process.exit(1);
      }
    }
    printSummary(results);
  }
  let smokeOk = true;
  if (opts.smoke) {
    smokeOk = runSmoke(opts);
  }
  const buildOk = results.every((r) => r.ok);
  process.exit(buildOk && smokeOk ? 0 : 1);
}

try {
  main();
} catch (err) {
  console.error(`\nerror: ${err && err.message ? err.message : err}`);
  process.exit(2);
}
