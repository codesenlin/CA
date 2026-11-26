import fs from "node:fs";
import path from "node:path";
export default function (context, args) {
	const root = path.resolve(context.shellConfig.shellPath, "./app");
	let gradle = path.resolve(root, "build.gradle.kts");
	const versionFile = path.resolve(root, "version.json"),
		gradleConfig = context.gradleConfig = {};
	if (!fs.existsSync(gradle)) gradle = path.resolve(root, "build.gradle");
	const isKts = /\.kts$/.test(gradle);
	const s = fs.readFileSync(gradle, "utf-8");
	gradleConfig.versionCode = Math.floor(Date.parse(context.buildConfig.date) / 86400000);
	// 手动提升过的 versionCode 不能被日期算出的旧值覆盖。
	try {
		const previous = JSON.parse(fs.readFileSync(versionFile, "utf-8"));
		if (previous.versionCode > gradleConfig.versionCode) gradleConfig.versionCode = previous.versionCode;
	} catch (e) {
		// 第一次构建或文件损坏：直接用日期值
	}
	gradleConfig.versionName = context.buildConfig.version;
	gradleConfig.minSdkVersion = parseInt((s.match(/minSdk(?:Version)?\s*=?\s*(\d+)/) || [undefined, 1])[1]);
	gradleConfig.shellVersion = parseInt((s.match(/SHELL_VERSION[^\d]*(\d+)/) || [undefined, 0])[1]);
	// 版本号只写 app/version.json；app/build.gradle.kts 从该文件读取。
	fs.writeFileSync(versionFile, JSON.stringify({
		version: gradleConfig.versionName,
		versionCode: gradleConfig.versionCode
	}, null, "\t") + "\n");
	fs.writeFileSync(gradle, s);
}
