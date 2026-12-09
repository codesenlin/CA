import fs from "node:fs";
import path from "node:path";

const root = path.resolve("src");
const files = [];
function walk(dir) {
  for (const ent of fs.readdirSync(dir, { withFileTypes: true })) {
    const p = path.join(dir, ent.name);
    if (ent.isDirectory()) walk(p);
    else if (ent.name.endsWith(".kt")) files.push(p);
  }
}
walk(root);

const groups = new Map();
const imports = new Map();
for (const file of files) {
  const rel = path.relative(root, file).replace(/\\/g, "/");
  const group = rel.split("/")[0] || "(root)";
  const text = fs.readFileSync(file, "utf8");
  const lines = text.split(/\r?\n/).length;
  const bytes = Buffer.byteLength(text);
  const g = groups.get(group) || { files: 0, lines: 0, bytes: 0, packages: new Set() };
  g.files++; g.lines += lines; g.bytes += bytes;
  const pkg = /^package\s+([\w.]+)/m.exec(text)?.[1];
  if (pkg) g.packages.add(pkg);
  groups.set(group, g);

  for (const m of text.matchAll(/^import\s+([\w.*]+)/gm)) {
    const target = m[1];
    const targetGroup = target.startsWith("ca.kotlin.") ? target.split(".")[2] : "(other)";
    if (!targetGroup || targetGroup === group) continue;
    const key = `${group} -> ${targetGroup}`;
    imports.set(key, (imports.get(key) || 0) + 1);
  }
}

const rows = [...groups.entries()].sort((a, b) => b[1].bytes - a[1].bytes);
console.log("| 分组 | 文件 | 行数 | 字节 |");
console.log("|---|---:|---:|---:|");
for (const [name, g] of rows) {
  console.log(`| ${name} | ${g.files} | ${g.lines} | ${g.bytes} |`);
}
console.log("\n跨组 import：\n");
console.log("| 方向 | 次数 |");
console.log("|---|---:|");
for (const [k, n] of [...imports.entries()].sort((a, b) => b[1] - a[1])) {
  console.log(`| ${k} | ${n} |`);
}
