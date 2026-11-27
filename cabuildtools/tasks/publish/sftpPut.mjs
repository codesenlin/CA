// @ts-nocheck
//noinspection JSReferencedUmdGlobalVariable
export default function (context, args) {
	return new Promise(function (resolve, reject) {
		const sftp = args.session.sftp;
		sftp.fastPut(args.localPath, args.remotePath, function (err) {
			if (err) {
				reject(err);
				return;
			}
			resolve();
		});
	});
}