//noinspection DuplicatedCode
/**
 * postprocess 回归测试
 * 运行: node tests/postprocess.test.mjs
 *
 * 重点：release/dev/canary 的压缩曾经用 jsmin，遇到 `/^\//` 这类正则字面量
 * 会静默截断产物（后面的启动调用全部丢失）。这里锁住“压缩后尾部仍在、
 * 标识符不被改名、占位符按 variant 替换”这几条。
 */

import assert from "node:assert";
import process from "node:process";
import { parse as parseSource } from "@babel/parser";
import postprocess from "../lib/postprocess.mjs";

// 正则字面量后面必须还有代码；/^\// 是当初 jsmin 截断的触发点
const RAW = `"ui";
let leadingSlash = /^\\//.test("/a");
function namedHook(attacker, victim) { return attacker + victim; }
var hookArity = namedHook.length;
var version = "{DATE}";
var marker = "END-MARKER";
`;

function parses(source) {
	parseSource(source, { sourceType: "script", allowReturnOutsideFunction: true });
}

function testRelease() {
	const out = postprocess(RAW, { variants: "release", date: "20261211" });
	assert(out.includes('"END-MARKER"'), "release 压缩截断了尾部代码");
	assert(out.includes("/^\\//"), "release 压缩改写了正则字面量");
	assert(out.includes("namedHook"), "release 压缩重命名了函数，Rhino eval/toString 可能受影响");
	assert(out.includes("20261211"), "release 没有替换 {DATE}");
	assert(!out.includes("{DATE}"), "release 残留 {DATE}");
	assert(!out.startsWith('"ui"'), "release 应去掉 ui 指令");
	parses(out);
	console.log("  ✓ release: 尾部保留、正则/函数名未改、{DATE} 已替换");
}

function testChannel() {
	const out = postprocess(RAW, { variants: "canary", date: "20261211" });
	assert(out.includes('"END-MARKER"'), "canary 压缩截断了尾部代码");
	assert(out.startsWith('"ui"'), "canary 应保留 ui 指令");
	assert(out.includes("20261211"), "canary 没有替换 {DATE}");
	parses(out);
	console.log("  ✓ canary/beta/dev: 同样走 terser，尾部保留");
}

function testSnapshot() {
	const out = postprocess(RAW, { variants: "snapshot", date: "20261211" });
	assert(out.includes("END-MARKER"), "snapshot 不应压缩/截断");
	assert(out.includes('"S20261211"'), "snapshot 的 {DATE} 应替换成 S 前缀");
	assert(out.startsWith('"ui";'), "snapshot 应保留原始排版");
	parses(out);
	console.log("  ✓ snapshot: 只替换 {DATE}，不压缩");
}

function testDebug() {
	const out = postprocess(RAW, { variants: "debug", date: "20261211" });
	assert(out.includes("namedHook"), "debug 不应压缩");
	assert(out.includes("20261211"), "debug 没有替换 {DATE}");
	parses(out);
	console.log("  ✓ debug: 只替换 {DATE}");
}

console.log("=".repeat(50));
console.log("postprocess 测试套件");
console.log("=".repeat(50));
console.log();

let passed = 0;
let failed = 0;
for (const [name, fn] of Object.entries({ testRelease, testChannel, testSnapshot, testDebug })) {
	try {
		fn();
		passed++;
	} catch (e) {
		console.log(`  ✗ ${name} 失败: ${e.message}`);
		failed++;
	}
}

console.log();
console.log("=".repeat(50));
console.log(`测试结果: ${passed} 通过, ${failed} 失败`);
console.log("=".repeat(50));

process.exit(failed > 0 ? 1 : 0);
