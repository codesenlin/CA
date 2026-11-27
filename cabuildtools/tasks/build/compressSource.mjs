//noinspection JSCheckFunctionSignatures
import zlib from "node:zlib";
export default function (context, args) {
	let b = Buffer.from(args[0]);
	b = zlib.gzipSync(b); //GZIP压缩
	return '"ui";\nvar a=new java.io.BufferedReader(new java.io.InputStreamReader(new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(android.util.Base64.decode("' + b.toString("base64") + '",2))))),b=[],c;while(c=a.readLine())b.push(c);a.close();eval(b.join("\\n"));';
}