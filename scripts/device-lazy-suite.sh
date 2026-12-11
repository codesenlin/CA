#!/usr/bin/env bash
#
# device-lazy-suite.sh —— CA lazy chunk 真机冷启动冒烟
#
# 与 device-lazy-test.sh（单 chunk）互补：本脚本直接验证主资源里的
# assets/script.manifest.json 与 assets/split/<全部块>.js，不会注入 debug 覆盖层；
# 如果发现上次测试留下的 debug manifest，会先改名备份，避免它盖住主 manifest。
#
# 用法：
#   scripts/device-lazy-suite.sh [选项]
#
# 选项：
#   --no-build        跳过 shellBuildDebug，直接用现有 APK（仍会校验 APK 内容）
#   --serial <设备>   指定 adb 序列号；默认只接受一台在线设备
#   --timeout <秒>    等待全部块加载完成的超时，默认 180，最小 30
#   --keep-debug      不处理 cadroid/app/src/debug/assets/script.manifest.json
#   -h, --help        显示帮助
#
# 退出码：0 全部块加载成功且无崩溃；1 本地/构建/APK 校验问题；2 无设备或安装失败；
#         3 设备侧 lazy 失败/超时/崩溃。
#
# 约束：不改 cadroid 的 gradle 文件；不做 git 操作；日志写到 CA/build/logs/。

set -euo pipefail

PKG="com.xero.ca.debug"
ACTIVITY_CLASS="com.xero.ca.MainActivity"
APK_REL="build/outputs/debugApk/app-debug.apk"
DEFAULT_ANDROID_HOME="/home/forest/Android/Sdk"
DEFAULT_JAVA_HOME="/usr/lib/jvm/java-25-openjdk-amd64"

CA_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SKIP_BUILD=0
KEEP_DEBUG=0
SERIAL="${ANDROID_SERIAL:-}"
WAIT_TIMEOUT=180
LOG_START_EPOCH=0

info() { printf '[INFO] %s\n' "$*"; }
ok() { printf '[ OK ] %s\n' "$*"; }
warn() { printf '[WARN] %s\n' "$*"; }
die() { printf '[FAIL] %s\n' "$*" >&2; exit 1; }
die_nodev() { printf '[FAIL] %s\n' "$*" >&2; exit 2; }
die_device() { printf '[FAIL] %s\n' "$*" >&2; exit 3; }

usage() {
	sed -n '2,22p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
}

while [[ $# -gt 0 ]]; do
	case "$1" in
		-h|--help) usage; exit 0 ;;
		--no-build) SKIP_BUILD=1; shift ;;
		--keep-debug) KEEP_DEBUG=1; shift ;;
		--serial) [[ $# -ge 2 ]] || die "--serial 缺少参数"; SERIAL="$2"; shift 2 ;;
		--timeout) [[ $# -ge 2 ]] || die "--timeout 缺少参数"; WAIT_TIMEOUT="$2"; shift 2 ;;
		-*) die "未知选项: $1（--help 查看用法）" ;;
		*) die "多余的参数: $1" ;;
	esac
done
[[ "$WAIT_TIMEOUT" =~ ^[0-9]+$ ]] || die "--timeout 需要整数秒"
(( WAIT_TIMEOUT >= 30 )) || die "--timeout 最小 30 秒"

export JAVA_HOME="${JAVA_HOME:-$DEFAULT_JAVA_HOME}"
export ANDROID_HOME="${ANDROID_HOME:-$DEFAULT_ANDROID_HOME}"
ADB="${ADB:-$ANDROID_HOME/platform-tools/adb}"
[[ -x "$ADB" ]] || ADB="$(command -v adb || true)"
[[ -n "$ADB" ]] || die "找不到 adb（设 ANDROID_HOME 或 ADB）"

CADROID_DIR="${CADROID_DIR:-$(node -e "import('$CA_DIR/cabuildtools/lib/shellconfig.mjs').then(m=>console.log(m.default.shell('$CA_DIR').shellPath))" 2>/dev/null | tail -1)}"
[[ -n "$CADROID_DIR" && -d "$CADROID_DIR" ]] || die "解析不到 cadroid 目录（可设 CADROID_DIR）"
APK="$CA_DIR/$APK_REL"
LOG_DIR="$CA_DIR/build/logs"
mkdir -p "$LOG_DIR"
STAMP="$(date +%Y%m%d-%H%M%S)"
BUILD_LOG="$LOG_DIR/device-lazy-suite-build-$STAMP.log"
LOGCAT_LOG="$LOG_DIR/device-lazy-suite-$STAMP.log"
SHOT="$LOG_DIR/device-lazy-suite-start-$STAMP.png"

# ---------- chunk 顺序：唯一来源 lazyAssets.mjs ----------
mapfile -t CHUNKS < <(node -e "import('$CA_DIR/cabuildtools/lib/lazyAssets.mjs').then(m=>console.log(m.LAZY_CHUNKS.join('\n')))")
[[ ${#CHUNKS[@]} -ge 1 ]] || die "chunk 清单为空"

# ---------- 设备 ----------
mapfile -t DEVICES < <("$ADB" devices | awk 'NR>1 && $2=="device" {print $1}')
if [[ ${#DEVICES[@]} -eq 0 ]]; then
	"$ADB" devices -l
	die_nodev "没有在线设备"
elif [[ ${#DEVICES[@]} -gt 1 && -z "$SERIAL" ]]; then
	die "检测到多台设备，用 --serial 指定：${DEVICES[*]}"
fi
SELECTED="${SERIAL:-${DEVICES[0]}}"
info "设备: $SELECTED"

# ---------- debug 覆盖层：避免旧 manifest 盖住主 manifest ----------
if (( ! KEEP_DEBUG )); then
	DBG_MANIFEST="$CADROID_DIR/app/src/debug/assets/script.manifest.json"
	if [[ -f "$DBG_MANIFEST" ]]; then
		mv "$DBG_MANIFEST" "$DBG_MANIFEST.bak-$STAMP"
		warn "已移走 debug manifest（旧覆盖层）→ $(basename "$DBG_MANIFEST").bak-$STAMP"
	fi
fi

# ---------- 构建 ----------
if (( SKIP_BUILD )); then
	warn "跳过构建（--no-build），使用现有 APK"
else
	info "构建 debug APK（shellBuildDebug），日志: $BUILD_LOG"
	set +e
	(cd "$CA_DIR" && node ./cabuildtools/main.mjs shellBuildDebug) 2>&1 | tee "$BUILD_LOG"
	rc=${PIPESTATUS[0]}
	set -e
	(( rc == 0 )) || die "构建失败（exit=$rc），日志: $BUILD_LOG"
	ok "构建完成"
fi
[[ -f "$APK" ]] || die "APK 不存在: $APK"

# ---------- APK 内容校验 ----------
unzip -Z1 "$APK" > "$LOG_DIR/apk-listing-$STAMP.txt" 2>/dev/null || die "unzip 读取 APK 失败"
merged="$(unzip -p "$APK" assets/script.manifest.json 2>/dev/null || true)"
[[ -n "$merged" ]] || die "APK 里没有 assets/script.manifest.json"
node -e "
const want = process.argv[1].split('\n').map((n) => 'split/' + n + '.js');
const got = JSON.parse(process.argv[2]).lazy || [];
if (JSON.stringify(got) !== JSON.stringify(want)) {
  console.error('manifest lazy 不匹配：'); console.error('  期望 ' + JSON.stringify(want)); console.error('  实际 ' + JSON.stringify(got));
  process.exit(1);
}
" "$(printf '%s\n' "${CHUNKS[@]}")" "$merged" || die "APK manifest 的 lazy 顺序不对"
for c in "${CHUNKS[@]}"; do
	grep -qxF "assets/split/$c.js" "$LOG_DIR/apk-listing-$STAMP.txt" || die "APK 缺少 assets/split/$c.js"
done
ok "APK manifest 与 ${#CHUNKS[@]} 个 assets 校验通过"

# ---------- 安装 / 冷启动 ----------
info "安装 APK: $APK"
set +e
out="$("$ADB" -s "$SELECTED" install -r -d "$APK" 2>&1)"
rc=$?
set -e
if (( rc != 0 )) || [[ "$out" != *Success* ]]; then
	printf '%s\n' "$out" >&2
	die "安装失败（exit=$rc）"
fi
ok "安装完成"

"$ADB" -s "$SELECTED" shell am force-stop "$PKG" >/dev/null 2>&1 || true
"$ADB" -s "$SELECTED" logcat -c >/dev/null 2>&1 || true
LOG_START_EPOCH="$("$ADB" -s "$SELECTED" shell date +%s 2>/dev/null | tr -d '\r' || true)"
[[ "$LOG_START_EPOCH" =~ ^[0-9]+$ ]] || LOG_START_EPOCH="$(date +%s)"
info "冷启动 $PKG/$ACTIVITY_CLASS（日志起点 $LOG_START_EPOCH）"
set +e
out="$("$ADB" -s "$SELECTED" shell am start -W -a android.intent.action.MAIN \
	-c android.intent.category.LAUNCHER -n "$PKG/$ACTIVITY_CLASS" 2>&1)"
rc=$?
set -e
printf '%s\n' "$out" | sed 's/^/  /'
(( rc == 0 )) || die_device "am start 失败（exit=$rc）"

logcat_since_start() {
	timeout 20 "$ADB" -s "$SELECTED" logcat -d -v epoch > "$LOGCAT_LOG.tmp" 2>/dev/null || true
	[[ -s "$LOGCAT_LOG.tmp" ]] || return 0
	awk -v s="$(( LOG_START_EPOCH - 5 ))" 'NF >= 2 && ($1 + 0) >= s { print }' \
		"$LOGCAT_LOG.tmp" > "$LOGCAT_LOG.tmp2" 2>/dev/null || true
	[[ -s "$LOGCAT_LOG.tmp2" ]] && mv -f "$LOGCAT_LOG.tmp2" "$LOGCAT_LOG"
	rm -f "$LOGCAT_LOG.tmp2"
}

info "等待 ${#CHUNKS[@]} 块 lazy chunk（最多 ${WAIT_TIMEOUT}s）…"
status="timeout"
for (( i = 0; i < WAIT_TIMEOUT; i += 2 )); do
	sleep 2
	logcat_since_start
	if grep -qF "FATAL EXCEPTION" "$LOGCAT_LOG" 2>/dev/null; then
		status="crash"
		break
	fi
	if grep -q "lazy chunk failed: split/" "$LOGCAT_LOG" 2>/dev/null; then
		status="failed"
		break
	fi
	loaded="$(grep -c "lazy chunk loaded: split/" "$LOGCAT_LOG" 2>/dev/null || true)"
	if [[ "$loaded" -ge "${#CHUNKS[@]}" ]]; then
		status="loaded"
		break
	fi
done
logcat_since_start
rm -f "$LOGCAT_LOG.tmp"

# ---------- 截图 + 报告 ----------
"$ADB" -s "$SELECTED" exec-out screencap -p > "$SHOT" 2>/dev/null || warn "截图失败"

echo
echo "=== 关键日志（完整: $LOGCAT_LOG）==="
grep -E 'script manifest|shared stdlib|Script Compiled|脚本执行|lazy chunk|FATAL EXCEPTION|AndroidRuntime|E/Script|W/Script|CaKotlin|脚本引擎' \
	"$LOGCAT_LOG" 2>/dev/null | tail -80 || echo "（没有匹配到关键行）"
echo
echo "主包:"
ls -la "$CA_DIR/build/outputs/kotlin-js/ca-kotlin.cjs" "$CADROID_DIR/app/src/main/assets/script.cjs" "$APK" 2>/dev/null | sed 's/^/  /'
echo "截图: $SHOT"

case "$status" in
	loaded)
		for c in "${CHUNKS[@]}"; do
			grep -qF "lazy chunk loaded: split/$c.js" "$LOGCAT_LOG" || { warn "缺少 $c 的 loaded 日志"; status="failed"; }
		done
		;;
	crash)
		echo
		grep -A 30 -F 'FATAL EXCEPTION' "$LOGCAT_LOG" | head -60
		die_device "启动过程崩溃"
		;;
	failed)
		echo
		grep -A 12 "lazy chunk failed: split/" "$LOGCAT_LOG" | head -80
		die_device "有 lazy chunk 加载失败"
		;;
	*)
		warn "等待 ${WAIT_TIMEOUT}s 未看到全部 lazy chunk loaded"
		die_device "超时"
		;;
esac

if [[ "$status" == "loaded" ]]; then
	ok "${#CHUNKS[@]} 块 lazy chunk 全部加载：$(printf '%s ' "${CHUNKS[@]}")"
	ok "日志: $LOGCAT_LOG"
	exit 0
fi
die_device "lazy chunk 状态异常: $status"
