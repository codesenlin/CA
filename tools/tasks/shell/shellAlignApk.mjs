import path from "node:path";
export default function (context, args) {
	const zipalignPath = path.resolve(context.shellConfig.shellPath, context.shellConfig.buildToolPath, "zipalign");
	const unalignedPath = path.resolve(context.shellConfig.shellPath, "./app/build/outputs/apk/release/app-release-unsigned.apk");
	const outPath = path.resolve(context.shellConfig.shellPath, "./app/build/outputs/apk/release/app-release.apk");
	return context.execute("execProcess", {
		command: zipalignPath,
		args: [
			"-f", "4", "-P", "16",
			unalignedPath,
			outPath
		],
		cwd: context.shellConfig.shellPath,
		stdio: "inherit",
		shell: true
	});
}