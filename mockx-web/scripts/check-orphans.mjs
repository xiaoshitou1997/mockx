// 孤儿类型体扫描（2026-12-22 两次线上事故的病灶门）：
// 批量编辑误删接口声明头后，残留 `{ field: string; ... }` 单行体是合法 JS 语法（块+标签语句），
// esbuild/tsc 均不报错，运行时才炸（boolean is not defined）。本门以结构特征扫描：行以 { 开头 } 结尾
// 且体内含基础类型注解（: string|number|boolean 后跟 ; 或 ,）——正常代码不会出现此形态。
import fs from "node:fs";
import path from "node:path";

const ROOT = path.resolve(process.argv[2] ?? "src");
const hits = [];

function walk(dir) {
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, e.name);
    if (e.isDirectory()) walk(full);
    else if (/\.(tsx?|jsx?)$/.test(e.name)) scan(full);
  }
}

function scan(file) {
  const lines = fs.readFileSync(file, "utf8").split("\n");
  lines.forEach((line, i) => {
    const s = line.trim();
    if (s.startsWith("{") && s.endsWith("}") && /:\s*(string|number|boolean)\s*[;,]/.test(s)) {
      hits.push(`${file}:${i + 1}: ${s.slice(0, 110)}`);
    }
  });
}

walk(ROOT);
if (hits.length) {
  console.error(`✗ orphan type-body suspects (${hits.length}):`);
  for (const h of hits) console.error("  " + h);
  process.exit(1);
}
console.log("OK orphan-type gate — no orphan type bodies");
