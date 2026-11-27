import fs from "node:fs";
import crypto from "node:crypto";
function digestSHA1(data) {
	const digest = crypto.createHash("sha1");
	digest.update(data);
	return digest.digest("base64");
}
export default function (context, args) {
	// 风味构建不写更新清单，避免覆盖正式版/快照版的更新源
	if (context.buildConfig.flavor && context.buildConfig.flavor !== "default") return;
	fs.writeFileSync("./build/outputs/hotfix/hotfix.json", JSON.stringify({
		"time": context.buildConfig.publishTime,
		"version": context.buildConfig.date,
		"belongs": context.buildConfig.version,
		"info": context.buildConfig.description,
		"downloads": context.updateConfig.downloadSource,
		"hotfix": {
			"url": context.updateConfig.remoteRoot + "hotfix/release.js",
			"sign": context.updateConfig.remoteRoot + "hotfix/release.sign",
			"shell": context.gradleConfig.shellVersion,
			"sha1": digestSHA1(fs.readFileSync("./build/outputs/hotfix/release.js"))
		},
		"requirements": [
			{
				"type": "minsdk",
				"value": context.gradleConfig.minSdkVersion
			}
		]
	}));
}