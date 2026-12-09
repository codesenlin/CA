/**
 * 脚本打包：直接输出明文，不再异或、不再 GZIP。
 *
 * dex 主路径下，JS 只承担兜底与热更新；明文可省掉构建压缩和运行时解压。
 * 热更新签名仍然覆盖最终产物，完整性由 APK 签名 / core.sign 保证。
 *
 * 保留 signPath 参数以兼容现有构建任务签名。
 */
const HEADER = "//CA-PLAIN-1\n";

export default function (source, _signPath, _targetPath) {
	return Buffer.concat([Buffer.from(HEADER), Buffer.from(source)]);
}
