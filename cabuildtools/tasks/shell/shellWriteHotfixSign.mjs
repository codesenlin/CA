import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
export default function (context, args) {
	const pkPath = path.resolve(context.shellConfig.shellPath, context.shellConfig.hotfixPrivateKey);
	const signature = crypto.createSign("RSA-SHA256");
	signature.update(args[0]);
	const signBytes = signature.sign(fs.readFileSync(pkPath, "utf-8"));
	const versionBytes = Buffer.alloc(4);
	versionBytes.writeInt32LE(context.gradleConfig.versionCode, 0);
	fs.writeFileSync("./build/outputs/hotfix/release.sign", Buffer.concat([versionBytes, signBytes]));
	return args[0];
}