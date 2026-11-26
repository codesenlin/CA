import fs from "node:fs";
import path from "node:path";
import publish from "../../lib/publish.mjs";

export default function (context, args) {
	const operations = prepareUpload([], args[1].localPath, args[1].remotePath);
	return publish.uploadOperations(context, args[0], operations);
}

// fs.globSync（Node 22+）一次列出一层下的所有条目，省掉手写递归。
// 用 {*,.*} 是因为 glob 默认跳过以点开头的条目；但 ** 不会深入隐藏目录，
// 所以遇到隐藏目录再单独递归进去（构建产物里一般没有，兜底用）。
function prepareUpload(operations, localPath, remotePath) {
	const seen = Object.create(null);

	function addFile(entry) {
		const absolute = path.join(entry.parentPath, entry.name);
		const relative = path.relative(localPath, absolute);
		// 隐藏目录靠递归兜底时会和通配结果重叠，这里按相对路径去重
		if (seen[relative]) return;
		seen[relative] = true;
		operations.push({
			localPath: absolute,
			remotePath: remotePath + "/" + relative.split(path.sep).join("/")
		});
	}
	function collect(dir) {
		fs.globSync("**/{*,.*}", { cwd: dir, withFileTypes: true }).forEach(function (entry) {
			if (!entry.isDirectory()) {
				addFile(entry);
			} else if (entry.name.charAt(0) === ".") {
				collect(path.join(entry.parentPath, entry.name));
			}
		});
	}
	collect(localPath);
	return operations;
}
