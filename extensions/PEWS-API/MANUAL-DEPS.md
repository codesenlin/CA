# PEWS-API 手动依赖

[PEWS-API](build.gradle.kts) 以**普通 jar** 形式交付，不带 POM，也不带传递依赖。
使用方必须自己把这些依赖补进构建：

## 必需依赖

| 坐标 | 版本 | 作用 |
| --- | --- | --- |
| `com.google.code.gson:gson` | `2.15.0` | PEWS 消息 JSON 解析/序列化 |
| `org.java-websocket:Java-WebSocket` | `1.6.0` | WebSocket 传输层 |

Kotlin stdlib 由 App 本身提供，一般不需要重复声明。

## 构建 PEWS jar

```bash
cd CA/extensions/PEWS-API
./gradlew jar
```

产物：

```text
CA/build/extensions/PEWS-API/pews-api.jar
```

## cadroid 接入

把 jar 放到：

```text
cadroid/app/libs/pews-api.jar
```

在 `cadroid/app/build.gradle.kts` 里：

```kotlin
val pewsAvailable = file("libs/pews-api.jar").exists()

if (pewsAvailable) {
    implementation(files("libs/pews-api.jar"))
    implementation(libs.gson)
}

// RhinoWebSocketClientHelper 自己也用 Java-WebSocket，不能只靠 PEWS 条件依赖
implementation(libs.java.websocket)
```

`libs.gson` 和 `libs.java.websocket` 的版本来自
`cadroid/gradle/libs.versions.toml`，必须和
`extensions/PEWS-API/gradle/libs.versions.toml` 保持一致：

```toml
gson = "2.15.0"
java-websocket = "1.6.0"
```

## 没有 PEWS 时

`app/libs/pews-api.jar` 不存在时，cadroid 使用：

```text
app/src/stub/pews/com/xero/ca/script/PewsWebSocketBridge.kt
```

并令 `BuildConfig.PEWS_ENABLED=false`，不加载 `gson`，WebSocket 功能关闭。
