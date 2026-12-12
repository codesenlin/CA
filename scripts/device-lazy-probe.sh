#!/usr/bin/env bash
#
# device-lazy-probe.sh —— CA lazy chunk 真机 UI API 探针
#
# 在 debug 覆盖层里追加一块 zz-lazy-ui-probe.js，让它排在 24 块 lazy chunk 之后
# （manifest 顺序即加载顺序）。全部块加载完后，探针检查：
#   - UI API 是 function（showSourceMan / showLibraryMan / showOnlineLib / ...）
#   - CA.Library.__lazy = menus + donate，menus 五个入口，donate 是 function
#   - CA.Library 的 manager（initLibrary / checkPackVer / ...）仍是 function
#   - CA.Icon / CA.Features / CA.checkFeatures / CA.hasFeature 齐全
#   - 设置子页注册表 CaSettings.pages
# 结果用 android.util.Log.i("CA_UI_PROBE", ...) 打到 logcat，本脚本解析并断言。
#
# 用法：
#   scripts/device-lazy-probe.sh [选项]
#
# 选项：
#   --serial <设备>     指定 adb 序列号；默认只接受一台在线设备
#   --timeout <秒>      等待探针结果的超时，默认 180，最小 30
#   --keep-assets       保留 debug 覆盖层（默认跑完清理并重建无探针 APK）
#   --no-clean-build    清理 debug 文件后不重建/重装 APK（只清源码树）
#   -h, --help          显示帮助
#
# 退出码：0 探针全部通过；1 本地/构建/APK 问题；2 无设备或安装失败；
#         3 设备侧失败（启动崩溃 / 探针失败 / 超时）。
#
# 约束：不改 cadroid 的 gradle；不做 git 操作；日志写到 CA/build/logs/。
#       探针文件只在 cadroid/app/src/debug/assets/ 下，退出时默认清理干净。
#
set -euo pipefail

PKG="com.xero.ca.debug"
ACTIVITY_CLASS="com.xero.ca.MainActivity"
APK_REL="build/outputs/debugApk/app-debug.apk"
DEFAULT_JAVA_HOME="/usr/lib/jvm/java-25-openjdk-amd64"
DEFAULT_ANDROID_HOME="/home/forest/Android/Sdk"
PROBE_NAME="zz-lazy-ui-probe"
PROBE_ASSET="split/$PROBE_NAME.js"
MARKER="CA_UI_PROBE"

CA_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SERIAL="${ANDROID_SERIAL:-}"
WAIT_TIMEOUT=180
KEEP_ASSETS=0
CLEAN_BUILD=1
LOG_START_EPOCH=0
CLEANED=0
INJECTED=0
MANIFEST_BACKUP=""

info() { printf '[INFO] %s\n' "$*"; }
ok() { printf '[ OK ] %s\n' "$*"; }
warn() { printf '[WARN] %s\n' "$*"; }
die() { printf '[FAIL] %s\n' "$*" >&2; exit 1; }
die_nodev() { printf '[FAIL] %s\n' "$*" >&2; exit 2; }
die_device() { printf '[FAIL] %s\n' "$*" >&2; exit 3; }

usage() {
	sed -n '2,32p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
}

while [[ $# -gt 0 ]]; do
	case "$1" in
		-h|--help) usage; exit 0 ;;
		--keep-assets) KEEP_ASSETS=1; shift ;;
		--no-clean-build) CLEAN_BUILD=0; shift ;;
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
[[ -f "$CADROID_DIR/app/src/main/AndroidManifest.xml" ]] || die "cadroid 目录不像 cadroid 工程: $CADROID_DIR"

APK="$CA_DIR/$APK_REL"
LOG_DIR="$CA_DIR/build/logs"
mkdir -p "$LOG_DIR"
STAMP="$(date +%Y%m%d-%H%M%S)"
BUILD_LOG="$LOG_DIR/device-lazy-probe-build-$STAMP.log"
LOGCAT_LOG="$LOG_DIR/device-lazy-probe-$STAMP.log"
DBG_ASSETS="$CADROID_DIR/app/src/debug/assets"
DBG_MANIFEST="$DBG_ASSETS/script.manifest.json"
PROBE_PATH="$DBG_ASSETS/$PROBE_ASSET"

# ---------- chunk 顺序：唯一来源 lazyAssets.mjs ----------
mapfile -t CHUNKS < <(node -e "import('$CA_DIR/cabuildtools/lib/lazyAssets.mjs').then(m=>console.log(m.LAZY_CHUNKS.join('\n')))")
[[ ${#CHUNKS[@]} -ge 1 ]] || die "chunk 清单为空"
for c in "${CHUNKS[@]}"; do
	[[ -f "$CA_DIR/split/$c/$c.js" ]] || die "缺少 chunk 产物: split/$c/$c.js（先跑 node scripts/build-lazy-all.mjs）"
done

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

# ---------- 清理 ----------
cleanup() {
	local rc=$?
	if (( CLEANED )); then return "$rc"; fi
	CLEANED=1
	if (( KEEP_ASSETS )); then
		warn "--keep-assets：保留 debug 覆盖层（$DBG_ASSETS）"
		return "$rc"
	fi
	if (( ! INJECTED )); then
		rm -f "$DBG_MANIFEST" 2>/dev/null || true
		return "$rc"
	fi
	set +e
	rm -f "$PROBE_PATH"
	if [[ -n "$MANIFEST_BACKUP" && -f "$MANIFEST_BACKUP" ]]; then
		mv -f "$MANIFEST_BACKUP" "$DBG_MANIFEST"
	else
		rm -f "$DBG_MANIFEST"
	fi
	if (( CLEAN_BUILD )); then
		info "清理：重建无探针的 debug APK"
		(cd "$CA_DIR" && node ./cabuildtools/main.mjs shellBuildDebug) > "$LOG_DIR/device-lazy-probe-clean-$STAMP.log" 2>&1
		if [[ $? -ne 0 ]]; then
			warn "清理构建失败（看 device-lazy-probe-clean-$STAMP.log）；源码树已清理，APK 可能仍含探针"
		else
			"$ADB" -s "$SELECTED" install -r -d "$APK" >/dev/null 2>&1 \
				&& ok "已重装无探针 APK" \
				|| warn "无探针 APK 重装失败（设备可能离线）"
		fi
	fi
	ok "debug 覆盖层已清理"
	return "$rc"
}
trap cleanup EXIT

# ---------- 注入 debug 覆盖层 ----------
mkdir -p "$DBG_ASSETS/split"
if [[ -f "$DBG_MANIFEST" ]]; then
	MANIFEST_BACKUP="$DBG_MANIFEST.probe-backup-$STAMP"
	mv -f "$DBG_MANIFEST" "$MANIFEST_BACKUP"
	warn "已备份现有 debug manifest → $(basename "$MANIFEST_BACKUP")"
fi

cat > "$PROBE_PATH" <<'PROBE_JS'
/* CA lazy chunk UI API probe —— 由 scripts/device-lazy-probe.sh 临时注入，不要提交。 */
(function () {
	var global = (typeof MapScript !== 'undefined' ? MapScript.global : globalThis);
	var CA = global.CA || {};
	var failures = [];
	function wantFn(name, value) {
		if (typeof value !== 'function') failures.push(name + ' expected function, got ' + (value === null ? 'null' : typeof value));
	}
	var uiApis = [
		'showSourceMan', 'showLibraryMan', 'showOnlineLib', 'showModeChooser',
		'showManageBgImage', 'showIconChooser', 'customIcon', 'drawQRCode',
		'showDonateDialog', 'showSettings', 'showFavoriteEdit', 'showIDList',
		'showBatchBuilder', 'showAgreement'
	];
	for (var i = 0; i < uiApis.length; i++) wantFn('CA.' + uiApis[i], CA[uiApis[i]]);

	var lib = CA.Library || {};
	['initLibrary', 'loadBuiltinLibraries', 'addLibrary', 'loadLibrary', 'checkPackVer']
		.forEach(function (k) { wantFn('CA.Library.' + k, lib[k]); });
	if (!CA.Library || typeof CA.Library !== 'object') failures.push('CA.Library expected object');
	var lazy = lib.__lazy || null;
	if (!lazy) failures.push('CA.Library.__lazy missing');
	if (lazy && !lazy.menus) failures.push('CA.Library.__lazy.menus missing');
	if (lazy && typeof lazy.donate !== 'function') failures.push('CA.Library.__lazy.donate expected function');
	var menuKeys = lazy && lazy.menus ? Object.keys(lazy.menus).sort() : [];
	var wantMenus = ['contextMenu', 'disabledMenu', 'enabledMenu', 'errMenu', 'itemMenu'];
	wantMenus.forEach(function (k) {
		if (menuKeys.indexOf(k) < 0 || typeof lazy.menus[k] !== 'function') failures.push('CA.Library.__lazy.menus.' + k);
	});

	if (!CA.Assist || typeof CA.Assist !== 'object') failures.push('CA.Assist missing');
	wantFn('CA.Assist.editParamDialog', CA.Assist && CA.Assist.editParamDialog);
	wantFn('CA.Assist.chooseCommand', CA.Assist && CA.Assist.chooseCommand);
	if (CA.Assist && typeof CA.Assist.active !== 'boolean') failures.push('CA.Assist.active expected boolean');

	wantFn('CA.IntelliSense.show', CA.IntelliSense && CA.IntelliSense.show);
	wantFn('CA.IntelliSense.proc', CA.IntelliSense && CA.IntelliSense.proc);
	wantFn('CA.IntelliSense.matchParam', CA.IntelliSense && CA.IntelliSense.matchParam);

	var icon = CA.Icon || {};
	wantFn('CA.Icon.default', icon.default);
	wantFn('CA.Icon.default_old', icon.default_old);
	var features = CA.Features && typeof CA.Features === 'object' ? Object.keys(CA.Features).sort() : [];
	['enableCommand', 'enableCommandBlock', 'enableLocalCoord', 'version_1_1'].forEach(function (k) {
		if (features.indexOf(k) < 0) failures.push('CA.Features.' + k);
	});
	wantFn('CA.checkFeatures', CA.checkFeatures);
	wantFn('CA.hasFeature', CA.hasFeature);

	var pages = (global.CaSettings && global.CaSettings.pages) || {};
	var pageKeys = Object.keys(pages).sort();
	['about', 'appearance', 'intellisense', 'performance', 'userdata'].forEach(function (p) {
		if (typeof pages[p] !== 'function') failures.push('CaSettings.pages.' + p);
	});

	var out = {
		marker: 'CA_UI_PROBE',
		ok: failures.length === 0,
		failures: failures,
		lazy: lazy ? Object.keys(lazy).sort().join(',') : '',
		menuKeys: menuKeys.join(','),
		donate: lazy ? typeof lazy.donate : 'missing',
		features: features.join(','),
		pages: pageKeys.join(','),
		uiApiCount: uiApis.length
	};
	var line = 'CA_UI_PROBE ' + JSON.stringify(out);
	try {
		android.util.Log.i('CA_UI_PROBE', line);
	} catch (e1) {
		try { Log.d(line); } catch (e2) { print(line); }
	}
})();
PROBE_JS
INJECTED=1
ok "已注入探针 $PROBE_ASSET"

node -e "
const fs = require('fs');
const chunks = process.argv[1].split('\n').filter(Boolean).map((n) => 'split/' + n + '.js');
const manifest = { core: 'script.cjs', stdlib: 'script-stdlib.js', lazy: chunks.concat(['$PROBE_ASSET']) };
fs.writeFileSync(process.argv[2], JSON.stringify(manifest, null, 2) + '\n');
" "$(printf '%s\n' "${CHUNKS[@]}")" "$DBG_MANIFEST"
ok "debug manifest: ${#CHUNKS[@]} 块 + 探针"

# ---------- 构建 ----------
info "构建 debug APK（shellBuildDebug），日志: $BUILD_LOG"
set +e
(cd "$CA_DIR" && node ./cabuildtools/main.mjs shellBuildDebug) 2>&1 | tee "$BUILD_LOG"
rc=${PIPESTATUS[0]}
set -e
(( rc == 0 )) || die "构建失败（exit=$rc），日志: $BUILD_LOG"
[[ -f "$APK" ]] || die "APK 不存在: $APK"

# ---------- APK 校验 ----------
unzip -Z1 "$APK" > "$LOG_DIR/apk-listing-probe-$STAMP.txt" 2>/dev/null || die "unzip 读取 APK 失败"
merged="$(unzip -p "$APK" assets/script.manifest.json 2>/dev/null || true)"
[[ -n "$merged" ]] || die "APK 里没有 assets/script.manifest.json"
grep -qxF "assets/$PROBE_ASSET" "$LOG_DIR/apk-listing-probe-$STAMP.txt" || die "APK 缺少 assets/$PROBE_ASSET（debug 覆盖层没进包）"
node -e "
const got = JSON.parse(process.argv[1]).lazy || [];
const want = process.argv[2].split('\n').filter(Boolean).map((n) => 'split/' + n + '.js').concat([process.argv[3]]);
if (JSON.stringify(got) !== JSON.stringify(want)) {
  console.error('manifest lazy 不匹配'); console.error('  期望 ' + JSON.stringify(want)); console.error('  实际 ' + JSON.stringify(got)); process.exit(1);
}
" "$merged" "$(printf '%s\n' "${CHUNKS[@]}")" "$PROBE_ASSET" || die "APK manifest 顺序不对"
ok "APK manifest 与 ${#CHUNKS[@]} 块 + 探针校验通过"

# ---------- 安装 / 启动 ----------
info "安装 APK: $APK"
set +e
out="$("$ADB" -s "$SELECTED" install -r -d "$APK" 2>&1)"
rc=$?
set -e
if (( rc != 0 )) || [[ "$out" != *Success* ]]; then
	printf '%s\n' "$out" >&2
	die_nodev "安装失败（exit=$rc）"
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

info "等待探针结果（最多 ${WAIT_TIMEOUT}s）…"
status="timeout"
for (( i = 0; i < WAIT_TIMEOUT; i += 2 )); do
	sleep 2
	logcat_since_start
	if grep -qF "$MARKER {" "$LOGCAT_LOG" 2>/dev/null; then
		status="done"
		break
	fi
	if grep -qF "lazy chunk failed: $PROBE_ASSET" "$LOGCAT_LOG" 2>/dev/null; then
		status="failed"
		break
	fi
	if grep -qF "FATAL EXCEPTION" "$LOGCAT_LOG" 2>/dev/null; then
		status="crash"
		break
	fi
done
logcat_since_start
rm -f "$LOGCAT_LOG.tmp"

echo
echo "=== 关键日志（完整: $LOGCAT_LOG）==="
grep -E 'script manifest|shared stdlib|lazy chunk|CA_UI_PROBE|FATAL EXCEPTION|AndroidRuntime|E/Script|W/Script' \
	"$LOGCAT_LOG" 2>/dev/null | tail -60 || echo "（没有匹配到关键行）"

case "$status" in
	done)
		probe_line="$(grep -F "$MARKER {" "$LOGCAT_LOG" | tail -1)"
		probe_json="${probe_line#*$MARKER }"
		probe_json="${probe_json%%$'\r'*}"
		set +e
		node -e '
			const data = JSON.parse(process.argv[1]);
			if (data.ok) {
				console.log("  probe: ok=true lazy=" + data.lazy + " menus=" + data.menuKeys + " donate=" + data.donate);
				console.log("  probe: features=" + data.features + " pages=" + data.pages + " uiApi=" + data.uiApiCount);
				process.exit(0);
			}
			console.error("  probe: ok=false");
			for (const f of data.failures) console.error("  - " + f);
			process.exit(1);
		' "$probe_json"
		probe_rc=$?
		set -e
		if (( probe_rc != 0 )); then
			die_device "UI API 探针有失败项（见上）"
		fi
		ok "UI API 探针通过：24 块加载后 Library/Icon/Features/manager/页面齐全"
		exit 0
		;;
	failed)
		echo
		grep -A 15 -F "lazy chunk failed: $PROBE_ASSET" "$LOGCAT_LOG" | head -40
		die_device "探针 chunk 执行失败（看上面的异常栈）"
		;;
	crash)
		echo
		grep -A 30 -F 'FATAL EXCEPTION' "$LOGCAT_LOG" | head -60
		die_device "启动过程崩溃"
		;;
	*)
		warn "等待 ${WAIT_TIMEOUT}s 仍未看到 $MARKER"
		die_device "超时：探针没执行（可能主脚本还在编译，或 lazy 加载中断）"
		;;
esac
