import fs from "node:fs";
import zlib from "node:zlib";
export default function (source, signPath, targetPath) {
	const srcbuf = zlib.gzipSync(Buffer.from(source));
	const sgnbuf = fs.readFileSync(signPath);
	let i;
	const srcsize = srcbuf.length, sgnsize = sgnbuf.length;
	for (i = 0; i < srcsize; i++) {
		srcbuf[i] ^= sgnbuf[i % sgnsize];
	}
	return srcbuf;
}