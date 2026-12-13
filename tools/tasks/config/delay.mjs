// @ts-nocheck
//noinspection JSReferencedUmdGlobalVariable
export default function (context, args) {
	return new Promise(function (resolve, reject) {
		const ms = parseInt(Array.isArray(args) ? args[0] : args);
		if (ms > 0) {
			setTimeout(function () {
				resolve();
			}, ms);
		} else {
			reject(new Error("delay should not be " + ms));
		}
	});
}
export const input = "cli";