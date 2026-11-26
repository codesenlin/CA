import fs from "node:fs";
function escapeRegExp(str) {
	return str.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")
}
function searchClasses(src, scopeName) {
	const regex = new RegExp("\\W" + escapeRegExp(scopeName) + "\\.(\\w+)", "g");
	const r = [];
	let match;
	while (match = regex.exec(src)) {
		if (r.indexOf(match[1]) < 0) r.push(match[1]);
	}
	return r;
}
function peekClass(name, classes, packages) {
	let i, path;
	for (i = 0; i < packages.length; i++) {
		path = packages[i] + "." + name;
		if (classes.indexOf(path) >= 0) return path;
	}
	return null;
}
function locateClasses(names, classes, packages) {
	let i;
	const r = {};
	names.forEach(e => {
		r[e] = peekClass(e, classes, packages);
	});
	return r;
}
export default function (context, args) {
	const param = args[1];
	let target = fs.readFileSync(param.target, "utf-8");
	let names = searchClasses(args[0], param.scopeName);
	const classes = locateClasses(names, param.classes, param.packages);
	names = names.filter(e => {
		if (classes[e] != null) {
			return true;
		} else {
			console.log("Unknown class: " + param.scopeName + "." + e);
			return false;
		}
	});
	names.sort();
	names = names.map(e => "\t" + e + ": " + classes[e]);
	target = target.replace(/\/\/IMPORTS_BEGIN\n([^]*?)\n\/\/IMPORTS_END/, "//IMPORTS_BEGIN\n" + names.join(",\n") + "\n//IMPORTS_END");
	fs.writeFileSync(param.target, target);
}