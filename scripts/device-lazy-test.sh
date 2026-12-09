#!/usr/bin/env bash
#
# device-lazy-test.sh — CA 真机 lazy chunk 冒烟测试
#
# 把任意一个已编译好的 lazy chunk 塞进 cadroid 的 debug 资源覆盖层，重新打一个
# debug APK，装到真机上冷启动，再抓 logcat 确认「shared stdlib / lazy chunk」这两步。
# 设备离线、Activity 起不来、chunk 报错都会明确失败，不会无限等待。
#
# 用法：
#   scripts/device-lazy-test.sh <lazy.js | lazy 名称> [选项]
#
#   例子：
#     scripts/device-lazy-test.sh /tmp/lazy-idlist/build/js/packages/lazy-idlist/kotlin/lazy-idlist.js
#     scripts/device-lazy-test.sh idlist --no-build
#     scripts/device-lazy-test.sh --list          # 看看有哪些现成的 chunk
#     scripts/device-lazy-test.sh --list idlist
#
# 选项：
#   --no-build         跳过 shellBuildDebug，直接用现有 APK（会校验 APK 里确实有这个 chunk）
#   --serial <设备>    指定 adb 序列号（多设备时必需；也可用 ANDROID_SERIAL 环境变量）
#   --timeout <秒>     等 lazy chunk 日志的超时，默认 90，最小 10
#   --search-dir <目录> 额外搜索目录（可重复；递归找 <name>.js / lazy-<name>.js / *-<name>.js）
#   --list             只列出候选 chunk，不做任何改动
#   -h, --help         显示帮助
#
# 环境变量（都有本机默认值）：
#   JAVA_HOME     默认 /usr/lib/jvm/java-25-openjdk-amd64
#   ANDROID_HOME  默认 /home/forest/Android/Sdk
#   CADROID_DIR   默认从 CA/build/generated/shellConfig.json 的 shellPath 读，再退到同级 cadroid
#   ADB           adb 可执行文件（默认 $ANDROID_HOME/platform-tools/adb 或 PATH 里的 adb）
#   LOG_DIR       构建日志 / logcat 输出目录，默认 CA/build/logs
#
# 流程：
#   1. 解析 lazy 参数（显式路径 > CA/split > build/dist > 搜索目录）
#   2. 检查 adb 设备（早失败，免得白构建）
#   3. 复制到 <cadroid>/app/src/debug/assets/split/<name>.js
#   4. 写 debug 覆盖层的 assets/script.manifest.json
#      {"core":"script.cjs","stdlib":"script-stdlib.js","lazy":["split/<name>.js"]}
#   5. cd CA && node ./cabuildtools/main.mjs shellBuildDebug
#   6. 校验 APK 里真的有 assets/split/<name>.js 和对应 manifest（防 --no-build 用旧包）
#   7. adb install -r -d → force-stop → 冷启动 com.xero.ca.debug/com.xero.ca.MainActivity
#   8. 轮询 logcat，抓 shared stdlib / lazy chunk / 脚本错误 / 崩溃
#
# 退出码：
#   0  lazy chunk 加载成功
#   1  本地问题（参数、lazy 文件、注入、构建、APK 校验）
#   2  没有可用 adb 设备（离线/未授权/多设备没指定 --serial）
#   3  设备侧失败（安装、启动、等待超时、lazy chunk failed、崩溃）
#
# 约束：不修改 cadroid 的 gradle 文件，也不做任何 git 操作。debug 覆盖层会保留，
#       方便你重复测试；换 chunk 再跑一次即可，不会污染 main 资源。
#
set -euo pipefail

# ---------- 常量 ----------
PKG="com.xero.ca.debug"
ACTIVITY_CLASS="com.xero.ca.MainActivity"
APK_REL="build/outputs/debugApk/app-debug.apk"
DEFAULT_JAVA_HOME="/usr/lib/jvm/java-25-openjdk-amd64"
DEFAULT_ANDROID_HOME="/home/forest/Android/Sdk"

CA_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ADB="${ADB:-}"
LOG_START_EPOCH=0

# ---------- 输出助手 ----------
info() { printf '[INFO] %s\n' "$*"; }
ok() { printf '[ OK ] %s\n' "$*"; }
warn() { printf '[WARN] %s\n' "$*"; }
die() {
	printf '[FAIL] %s\n' "$*" >&2
	exit 1
}
die_nodev() {
	printf '[FAIL] %s\n' "$*" >&2
	exit 2
}
die_device() {
	printf '[FAIL] %s\n' "$*" >&2
	exit 3
}

usage() {
	cat <<'EOF'
CA 真机 lazy chunk 测试

用法:
  scripts/device-lazy-test.sh <lazy.js | lazy 名称> [选项]
  scripts/device-lazy-test.sh --list [过滤词]

选项:
  --no-build          跳过 shellBuildDebug，直接用现有 APK（会校验 APK 里确实有这个 chunk）
  --serial <设备>     指定 adb 序列号（多设备时必需；也可用 ANDROID_SERIAL）
  --timeout <秒>      等 lazy chunk 日志的超时，默认 90，最小 10
  --search-dir <目录> 额外搜索目录（可重复）
  --list              只列出候选 chunk，不做任何改动
  -h, --help          显示本帮助

lazy 参数:
  1) 直接给 .js 路径: /tmp/lazy-idlist/build/js/packages/lazy-idlist/kotlin/lazy-idlist.js
  2) 给名字（自动在 CA/split、CA/build/dist、CA/build/outputs、CA/build/ca-kotlin/js/packages
     以及 --search-dir 里找 <name>.js / lazy-<name>.js / *-<name>.js）: idlist

流程:
  注入 debug assets → shellBuildDebug → 校验 APK → adb install → 冷启动 → 抓 logcat

退出码: 0 成功 / 1 本地问题 / 2 无设备 / 3 设备侧失败
EOF
}

# ---------- 参数 ----------
LAZY_ARG=""
SKIP_BUILD=0
LIST_ONLY=0
SERIAL="${ANDROID_SERIAL:-}"
WAIT_TIMEOUT=90

declare -a SEARCH_DIRS=(
	"$CA_DIR/split"
	"$CA_DIR/build/dist"
	"$CA_DIR/build/outputs"
	"$CA_DIR/build/ca-kotlin/js/packages"
)

while [[ $# -gt 0 ]]; do
	case "$1" in
		-h|--help)
			usage
			exit 0
			;;
		--no-build)
			SKIP_BUILD=1
			shift
			;;
		--list)
			LIST_ONLY=1
			shift
			;;
		--serial)
			[[ $# -ge 2 ]] || die "--serial 缺少参数"
			SERIAL="$2"
			shift 2
			;;
		--timeout)
			[[ $# -ge 2 ]] || die "--timeout 缺少参数"
			WAIT_TIMEOUT="$2"
			shift 2
			;;
		--search-dir)
			[[ $# -ge 2 ]] || die "--search-dir 缺少参数"
			SEARCH_DIRS+=("$2")
			shift 2
			;;
		--)
			shift
			break
			;;
		-*)
			die "未知选项: $1（--help 查看用法）"
			;;
		*)
			[[ -z "$LAZY_ARG" ]] || die "只接受一个 lazy 参数（已有: $LAZY_ARG）"
			LAZY_ARG="$1"
			shift
			;;
	esac
done
[[ $# -eq 0 ]] || die "多余的参数: $*"
[[ "$WAIT_TIMEOUT" =~ ^[0-9]+$ ]] || die "--timeout 需要整数秒: $WAIT_TIMEOUT"
(( WAIT_TIMEOUT >= 10 )) || die "--timeout 最小 10 秒"

# ---------- lazy 解析 ----------
# 名字统一成「去掉 .js 的基名」，注入后固定叫 split/<name>.js（manifest 里也这么写）。
normalize_name() {
	local n
	n="$(basename "$1")"
	printf '%s\n' "${n%.js}"
}

validate_name() {
	[[ "$1" =~ ^[A-Za-z0-9][A-Za-z0-9._-]*$ ]] ||
		die "lazy 名称不合法: '$1'（只允许字母、数字、点、下划线、连字符，且不能以符号开头）"
}

find_by_name() {
	local name="$1" dir pattern hit
	for pattern in "$name.js" "lazy-$name.js" "*-$name.js"; do
		for dir in "${SEARCH_DIRS[@]}"; do
			[[ -d "$dir" ]] || continue
			hit="$(find "$dir" -maxdepth 7 \
				\( -name node_modules -o -name .gradle -o -name .kotlin -o -name kotlin-js-store \) -prune -o \
				-type f -name "$pattern" -print -quit 2>/dev/null || true)"
			if [[ -n "$hit" ]]; then
				printf '%s\n' "$hit"
				return 0
			fi
		done
	done
	return 1
}

resolve_lazy() {
	local arg="$1" name explicit
	if [[ -f "$arg" ]]; then
		explicit="$arg"
	elif [[ -f "$CA_DIR/$arg" ]]; then
		explicit="$CA_DIR/$arg"
	else
		explicit=""
	fi

	if [[ -n "$explicit" ]]; then
		[[ "$explicit" == *.js ]] || die "lazy chunk 必须是 .js 文件: $explicit"
		name="$(normalize_name "$explicit")"
		SRC="$(cd "$(dirname "$explicit")" && pwd)/$(basename "$explicit")"
	else
		name="$(normalize_name "$arg")"
		SRC="$(find_by_name "$name" || true)"
		[[ -n "$SRC" ]] || {
			echo "在下面这些目录里没找到 '$name' 对应的 lazy chunk:" >&2
			for d in "${SEARCH_DIRS[@]}"; do echo "  $d" >&2; done
			echo >&2
			echo "可以直接传 .js 路径，或用 --search-dir 指定目录，例如:" >&2
			echo "  $0 /tmp/lazy-idlist/build/js/packages/lazy-idlist/kotlin/lazy-idlist.js" >&2
			exit 1
		}
	fi
	validate_name "$name"
	LAZY_NAME="$name"
	LAZY_ASSET="split/$name.js"
}

# ---------- 候选列表 ----------
list_candidates() {
	local filter="${1:-}" dir f size
	local -a found=() rows=()
	declare -A seen=()

	if [[ -n "$filter" ]]; then
		filter="$(normalize_name "$filter")"
	fi

	echo "搜索目录:"
	for dir in "${SEARCH_DIRS[@]}"; do echo "  $dir"; done
	echo

	for dir in "${SEARCH_DIRS[@]}"; do
		[[ -d "$dir" ]] || continue
		while IFS= read -r f; do
			found+=("$f")
		done < <(find "$dir" -maxdepth 7 \
			\( -name node_modules -o -name .gradle -o -name .kotlin -o -name kotlin-js-store \) -prune -o \
			-type f -name '*.js' -print 2>/dev/null || true)
	done

	for f in "${found[@]}"; do
		f="$(readlink -f "$f" 2>/dev/null || printf '%s' "$f")"
		[[ -n "${seen[$f]:-}" ]] && continue
		seen["$f"]=1
		case "$f" in
			*/kotlin-kotlin-stdlib.js|*/kotlin_org_jetbrains_kotlin_kotlin_dom_api_compat.js) continue ;;
			*/webpack.config.js|*/ca-kotlin.js) continue ;;
		esac
		if [[ -n "$filter" && "$(basename "$f")" != *"$filter"* ]]; then
			continue
		fi
		rows+=("$f")
	done

	if (( ${#rows[@]} == 0 )); then
		echo "没有找到候选 lazy chunk${filter:+（过滤词: $filter）}。"
		echo "直接传 .js 路径也可以，例如:"
		echo "  $0 /tmp/lazy-idlist/build/js/packages/lazy-idlist/kotlin/lazy-idlist.js"
		return 0
	fi

	printf '%-6s  %s\n' "SIZE" "PATH"
	while IFS= read -r f; do
		[[ -n "$f" ]] || continue
		size="$(du -h "$f" 2>/dev/null | cut -f1)"
		printf '%-6s  %s\n' "${size:-?}" "$f"
	done < <(printf '%s\n' "${rows[@]}" | sort)

	echo
	echo "用法: $0 <上面的路径或名字> [--no-build]"
	return 0
}

if (( LIST_ONLY )); then
	list_candidates "$LAZY_ARG"
	exit 0
fi
[[ -n "$LAZY_ARG" ]] || {
	usage >&2
	die "缺少 lazy 参数"
}

# ---------- 环境 ----------
CADROID_DIR="${CADROID_DIR:-}"
if [[ -z "$CADROID_DIR" && -f "$CA_DIR/build/generated/shellConfig.json" ]]; then
	CADROID_DIR="$(node -e '
		try {
			const c = JSON.parse(require("fs").readFileSync(process.argv[1], "utf8"));
			if (c && c.shellPath) process.stdout.write(String(c.shellPath));
		} catch (e) {}
	' "$CA_DIR/build/generated/shellConfig.json" 2>/dev/null || true)"
fi
[[ -n "$CADROID_DIR" ]] || CADROID_DIR="$(dirname "$CA_DIR")/cadroid"
[[ -f "$CADROID_DIR/app/src/main/AndroidManifest.xml" ]] ||
	die "cadroid 目录不像 cadroid 工程: $CADROID_DIR（用 CADROID_DIR 指定）"

ASSETS_DIR="$CADROID_DIR/app/src/debug/assets"
APK="$CA_DIR/$APK_REL"
JAVA_HOME="${JAVA_HOME:-$DEFAULT_JAVA_HOME}"
ANDROID_HOME="${ANDROID_HOME:-$DEFAULT_ANDROID_HOME}"
[[ -x "$JAVA_HOME/bin/java" ]] || die "JAVA_HOME 不对，找不到 $JAVA_HOME/bin/java"
[[ -d "$ANDROID_HOME/build-tools" ]] || die "ANDROID_HOME 不对，找不到 $ANDROID_HOME/build-tools"

resolve_adb() {
	if [[ -n "$ADB" ]]; then
		if [[ -x "$ADB" ]]; then return 0; fi
		local p
		p="$(command -v "$ADB" 2>/dev/null || true)"
		if [[ -n "$p" ]]; then ADB="$p"; return 0; fi
		die "ADB 不可执行: $ADB"
	fi
	if [[ -x "$ANDROID_HOME/platform-tools/adb" ]]; then
		ADB="$ANDROID_HOME/platform-tools/adb"
	elif command -v adb >/dev/null 2>&1; then
		ADB="$(command -v adb)"
	else
		die "找不到 adb（检查 $ANDROID_HOME/platform-tools）"
	fi
}
resolve_adb

# ---------- lazy 定位（只读，先于任何写操作） ----------
resolve_lazy "$LAZY_ARG"

# ---------- 设备 ----------
resolve_device() {
	local out line serial state
	local -a ready=() others=()

	if ! out="$("$ADB" devices 2>&1)"; then
		printf '%s\n' "$out" >&2
		die_nodev "adb devices 执行失败（$ADB）。设备可能离线，或 adb server 没起来。"
	fi

	while IFS= read -r line; do
		serial="${line%%$'\t'*}"
		state="${line#*$'\t'}"
		[[ "$line" == *$'\t'* ]] || continue
		if [[ "$state" == device* ]]; then
			ready+=("$serial")
		else
			others+=("$serial ($state)")
		fi
	done < <(printf '%s\n' "$out" | tail -n +2)

	if [[ -n "$SERIAL" ]]; then
		local d found=0
		for d in "${ready[@]}"; do
			if [[ "$d" == "$SERIAL" ]]; then
				found=1
				break
			fi
		done
		if (( ! found )); then
			echo "当前 adb 设备:" >&2
			(( ${#ready[@]} )) && printf '  可用: %s\n' "${ready[@]}" >&2
			(( ${#others[@]} )) && printf '  不可用: %s\n' "${others[@]}" >&2
			(( ${#ready[@]} + ${#others[@]} )) || echo "  （一台都没有）" >&2
			die_nodev "指定设备 $SERIAL 不在线（状态不是 device）。"
		fi
		SELECTED="$SERIAL"
	else
		case ${#ready[@]} in
			0)
				echo "当前 adb 设备:" >&2
				(( ${#others[@]} )) && printf '  不可用: %s\n' "${others[@]}" >&2
				echo "提示: USB 调试是否打开、无线调试的 adb connect 是否还连着；" >&2
				echo "      也可以先跑 '$ADB devices -l' 看看，再确认设备解锁并授权本机。" >&2
				die_nodev "没有可用设备。"
				;;
			1)
				SELECTED="${ready[0]}"
				;;
			*)
				printf '  可用: %s\n' "${ready[@]}" >&2
				die_nodev "检测到多台设备，用 --serial <序列号> 指定。"
				;;
		esac
	fi
}
resolve_device

RUN_STAMP="$(date +%Y%m%d-%H%M%S)"
LOG_DIR="${LOG_DIR:-$CA_DIR/build/logs}"
BUILD_LOG="$LOG_DIR/device-lazy-build-$RUN_STAMP.log"
LOGCAT_LOG="$LOG_DIR/device-lazy-${LAZY_NAME}-$RUN_STAMP.log"
mkdir -p "$LOG_DIR"

echo
info "CA:      $CA_DIR"
info "cadroid: $CADROID_DIR"
info "设备:    $SELECTED"
info "lazy:    $SRC"
info "资源:    $ASSETS_DIR/$LAZY_ASSET"
echo

# ---------- 注入 debug 覆盖层 ----------
inject_assets() {
	mkdir -p "$ASSETS_DIR/split"
	# 源和目的一致时（比如直接传已注入的文件再 --no-build 复测）跳过复制
	if [[ "$(readlink -f "$SRC")" != "$(readlink -f "$ASSETS_DIR/$LAZY_ASSET" 2>/dev/null || true)" ]]; then
		cp -f "$SRC" "$ASSETS_DIR/$LAZY_ASSET"
	fi
	printf '{"core":"script.cjs","stdlib":"script-stdlib.js","lazy":["%s"]}\n' "$LAZY_ASSET" \
		> "$ASSETS_DIR/script.manifest.json"
	ok "已注入 $LAZY_ASSET（$(du -h "$SRC" 2>/dev/null | cut -f1)）"
	ok "manifest: $ASSETS_DIR/script.manifest.json → $LAZY_ASSET"
}

# ---------- 构建 ----------
run_build() {
	if (( SKIP_BUILD )); then
		warn "跳过构建（--no-build），将直接用现有 APK"
		return 0
	fi
	info "构建 debug APK（shellBuildDebug），日志: $BUILD_LOG"
	local rc=0
	set +e
	(
		cd "$CA_DIR"
		export JAVA_HOME ANDROID_HOME
		node ./cabuildtools/main.mjs shellBuildDebug
	) 2>&1 | tee "$BUILD_LOG"
	rc=${PIPESTATUS[0]}
	set -e
	if (( rc != 0 )); then
		echo >&2
		die "构建失败（exit=$rc），完整日志: $BUILD_LOG"
	fi
	ok "构建完成: $APK"
}

# ---------- APK 校验 ----------
verify_apk() {
	[[ -f "$APK" ]] || die "APK 不存在: $APK（去掉 --no-build 重新构建）"
	if ! command -v unzip >/dev/null 2>&1; then
		warn "没有 unzip，跳过 APK 内容校验"
		return 0
	fi
	local merged
	merged="$(unzip -p "$APK" assets/script.manifest.json 2>/dev/null || true)"
	[[ -n "$merged" ]] ||
		die "APK 里没有 assets/script.manifest.json，打包可能没把 debug 覆盖层带上（重跑构建，别用 --no-build）"
	if ! grep -qF "\"$LAZY_ASSET\"" <<<"$merged"; then
		echo "APK 里的 manifest 是:" >&2
		printf '%s\n' "$merged" | sed 's/^/  /' >&2
		die "APK 的 manifest 里没有 \"$LAZY_ASSET\"：debug 覆盖层没进包。请重跑构建（去掉 --no-build）。"
	fi
	if ! unzip -Z1 "$APK" 2>/dev/null | grep -qxF "assets/$LAZY_ASSET"; then
		die "APK 里缺少 assets/$LAZY_ASSET。请重跑构建（去掉 --no-build）。"
	fi
	ok "APK 已包含 assets/$LAZY_ASSET"
}

# ---------- 安装 / 启动 ----------
install_apk() {
	info "安装 APK: $APK"
	local out rc=0
	set +e
	out="$(timeout 300 "$ADB" -s "$SELECTED" install -r -d "$APK" 2>&1)"
	rc=$?
	set -e
	if (( rc != 0 )) || [[ "$out" != *Success* ]]; then
		printf '%s\n' "$out" >&2
		die_device "安装失败（exit=$rc）。检查设备在线状态、存储空间、签名冲突。"
	fi
	ok "安装完成"
}

launch_app() {
	"$ADB" -s "$SELECTED" shell am force-stop "$PKG" >/dev/null 2>&1 || true
	# 清 logcat，避免旧日志里的同名 chunk 造成误判；记录设备时间，后面只认这之后的日志
	if ! "$ADB" -s "$SELECTED" logcat -c >/dev/null 2>&1; then
		warn "logcat -c 失败（可能无日志权限），将按启动时间过滤旧日志"
	fi
	LOG_START_EPOCH="$("$ADB" -s "$SELECTED" shell date +%s 2>/dev/null | tr -d '\r' || true)"
	[[ "$LOG_START_EPOCH" =~ ^[0-9]+$ ]] || LOG_START_EPOCH="$(date +%s)"
	info "冷启动 $PKG/$ACTIVITY_CLASS（日志起点 $LOG_START_EPOCH）"
	local out rc=0
	set +e
	out="$(timeout 60 "$ADB" -s "$SELECTED" shell am start -W \
		-a android.intent.action.MAIN \
		-c android.intent.category.LAUNCHER \
		-n "$PKG/$ACTIVITY_CLASS" 2>&1)"
	rc=$?
	set -e
	printf '%s\n' "$out" | sed 's/^/  /'
	if (( rc != 0 )); then
		die_device "am start 失败（exit=$rc）"
	fi
	if grep -qiE '^[[:space:]]*(Error|Exception)' <<<"$out"; then
		printf '%s\n' "$out" | grep -iE '^[[:space:]]*(Error|Exception)' | head -3 >&2
		die_device "启动 Activity 失败（见上方），包可能没装上或 Activity 改名了。"
	fi
}

# ---------- 等待 lazy chunk ----------
# 抓 logcat 并只保留 LOG_START_EPOCH 之后的日志（-v epoch），
# 这样即使 logcat -c 失败，上一轮同名 chunk 的日志也不会被当成本轮成功。
logcat_since_start() {
	timeout 20 "$ADB" -s "$SELECTED" logcat -d -v epoch > "$LOGCAT_LOG.tmp" 2>/dev/null || true
	[[ -s "$LOGCAT_LOG.tmp" ]] || return 0
	awk -v s="$(( LOG_START_EPOCH - 5 ))" 'NF >= 2 && ($1 + 0) >= s { print }' \
		"$LOGCAT_LOG.tmp" > "$LOGCAT_LOG.tmp2" 2>/dev/null || true
	if [[ -s "$LOGCAT_LOG.tmp2" ]]; then
		mv -f "$LOGCAT_LOG.tmp2" "$LOGCAT_LOG"
	fi
	rm -f "$LOGCAT_LOG.tmp2"
}

wait_for_lazy() {
	local status="timeout" i
	: > "$LOGCAT_LOG"
	for (( i = 0; i < WAIT_TIMEOUT; i += 2 )); do
		sleep 2
		logcat_since_start
		if grep -qF "lazy chunk failed: $LAZY_ASSET" "$LOGCAT_LOG"; then
			status="failed"
			break
		fi
		if grep -qF "lazy chunk loaded: $LAZY_ASSET" "$LOGCAT_LOG"; then
			status="loaded"
			break
		fi
	done
	# 收尾再抓一次
	logcat_since_start
	rm -f "$LOGCAT_LOG.tmp"
	printf '%s\n' "$status"
}

# ---------- 报告 ----------
report() {
	local status="$1"
	echo
	echo "=== 关键日志（完整日志: $LOGCAT_LOG）==="
	if [[ -f "$LOGCAT_LOG" ]]; then
		grep -E 'script manifest|shared stdlib|Script Compiled|lazy chunk|脚本执行|脚本引擎|FATAL EXCEPTION|AndroidRuntime|E/Script|W/Script' \
			"$LOGCAT_LOG" | tail -40 || echo "（没有匹配到关键行）"
	else
		echo "（没有日志文件）"
	fi

	if [[ -f "$LOGCAT_LOG" ]] && grep -qF 'FATAL EXCEPTION' "$LOGCAT_LOG"; then
		local crash
		crash="$(grep -A 25 -F 'FATAL EXCEPTION' "$LOGCAT_LOG" | head -60)"
		if grep -qF 'com.xero.ca' <<<"$crash"; then
			echo
			echo "=== 崩溃片段 ==="
			printf '%s\n' "$crash"
			die_device "应用启动过程中崩溃，lazy chunk 没跑起来。"
		else
			warn "日志里有其他进程的 FATAL EXCEPTION，已忽略"
		fi
	fi

	case "$status" in
		loaded)
			echo
			ok "lazy chunk loaded: $LAZY_ASSET"
			ok "日志: $LOGCAT_LOG"
			exit 0
			;;
		failed)
			echo
			echo "=== lazy chunk 失败细节 ==="
			grep -A 10 -F "lazy chunk failed: $LAZY_ASSET" "$LOGCAT_LOG" | head -30
			die_device "lazy chunk failed: $LAZY_ASSET（看上面的异常栈）"
			;;
		*)
			echo
			warn "等待 ${WAIT_TIMEOUT}s 仍未看到 'lazy chunk loaded: $LAZY_ASSET'"
			echo "可能原因: 主脚本还在编译（先看有没有 'Script Compiled'）、manifest 没生效、"
			echo "          设备掉线/太慢，或应用根本没走到 onModulesReady。"
			die_device "超时，未确认 lazy chunk 加载。日志: $LOGCAT_LOG"
			;;
	esac
}

inject_assets
run_build
verify_apk
install_apk
launch_app
info "等待 lazy chunk 日志（最多 ${WAIT_TIMEOUT}s）..."
status="$(wait_for_lazy)"
report "$status"
