# CA dex 化失败报告

> 日期：2026-12-12 / 2026-12-13
> 结论：**在 Rhino 1.9.2 + Android 的组合下，ClassCompiler → jar → dex 不能作为启动核心的载体。**
> 当前决策：保留 Rhino 解释模式，改用「多文件 JS + AAR Java 启动调度」，并为未来 dex 预编译保持每个可调度 chunk ≤ 64 KiB。

## 1. 目标

原本想做的链路：

```text
Kotlin/JS
  → ClassCompiler
  → jar（每个 chunk ≤ 64 KiB）
  → D8
  → dex
  → Android InMemoryDexClassLoader
  → Rhino 执行，绕过启动期 JS 解析
```

目标不是替换整个 JS 运行时，而是让启动核心走 dex、lazy 仍可与 JS 热更新共存。

## 2. 实际验证结果

| 步骤 | 结果 |
|---|---|
| jar → D8 → dex | 通过 |
| `InMemoryDexClassLoader` 加载 | 通过 |
| `Class.forName` 生成类 | 通过（约 340 ms） |
| `_descriptors` 静态初始化 | 通过（211 个） |
| 反射 `exec(Context, Scriptable)` | **失败** |

失败异常：

```text
java.lang.NoClassDefFoundError:
Failed resolution of: Ljdk/dynalink/DynamicLinkerFactory;

at org.mozilla.javascript.optimizer.Bootstrapper.<clinit>(Bootstrapper.java:49)
at ca.generated.AgreementMain._c_anonymous_1(agreement.js:2)
...
```

这不是 dex、反射、scope 或 classloader 的问题：

```text
先 delete CA.showAgreement
→ 执行 dex
→ CA.showAgreement 仍是 NOT_FOUND
→ 再走 JS 路径
→ CA.showAgreement 恢复 function
```

说明加载链本身是通的，失败点只在 Rhino 生成类内部。

## 3. 根因

Rhino 从 `776fdb383`（2024-10-05，*Begin to use invokedynamic in the bytecode*）开始，编译模式改用 `invokedynamic` + Dynalink 做属性访问和函数调用。

```text
JS 属性访问 / 函数调用
  → invokedynamic
  → Bootstrapper.bootstrap(...)
  → DynamicLinkerFactory / DynamicLinker
  → jdk.dynalink
```

`jdk.dynalink` 是 JDK 9+ 的标准模块，不是普通 Maven 依赖；Android 运行时没有这个模块。

Rhino 源码里的注释也写得很明确：

```text
We will never go down this entire code path on Android
because we do not support bytecode generation there.
```

解释模式（`optimizationLevel = -1`）不生成字节码，也不会加载 `Bootstrapper`，所以一直稳定。

## 4. 不是「每个 jar 都自带 dynalink」

jar 里没有 `jdk.dynalink`，只有对 `Bootstrapper` 的引用。

触发条件：

```text
执行到第一个 invokedynamic 调用点
→ 加载 Bootstrapper
→ Bootstrapper.<clinit> 构造 DynamicLinkerFactory
→ Android 报 NoClassDefFoundError
```

抽查结果：

```text
agreement.jar          1496 个 invokedynamic
idlist.jar             2565 个 invokedynamic
intellisense-core.jar  2479 个 invokedynamic
```

所以理论上「没有动态调用点的 class」可以不触发，但正常 JS 几乎必然生成动态调用；现有 chunk 只要走 dex，基本都绕不开。

## 5. 其他尝试

### 5.1 Rhino 1.7.x 的直接调用 codegen

Rhino 1.7.14 / 1.7.15 还没有 `Bootstrapper`，codegen 直接调用 `ScriptRuntime`，生成类只有 `exec(Context, Scriptable)`，不含 invokedynamic。

实测：

```text
rhino-1.7.14.jar 编译 agreement.js
→ Agreement.class 158 KB
→ 没有 _descriptors，没有 Bootstrapper
```

但拿到 1.9.2 运行时执行：

```text
NoSuchMethodError:
ScriptRuntime.initScript(
  NativeFunction, Scriptable, Context, Scriptable, boolean)
```

1.9.2 已把参数改为 `ScriptOrFn / VarScope`，旧生成类和 1.9.2 运行时不二进制兼容。

### 5.2 给 1.9.2 加兼容重载

尝试在 1.9.2 `ScriptRuntime` 加：

```java
public static void initScript(
    NativeFunction execObj, Scriptable thisObj, Context cx,
    Scriptable scope, boolean evalScript)
```

编译失败：

```text
ScriptRuntime.java:5083: 错误:
不兼容的类型: Scriptable无法转换为VarScope
```

`VarScope` 和 `Scriptable` 是两个独立接口，不能直接强转；要真正兼容，得重新实现旧版 `initScript` 语义（const/var、NativeWith、全局声明），后面还可能有一串旧 API 差异。

结论：补 1.9.2 兼容层约等于维护一个 Rhino fork，不建议。

### 5.3 D8 min-api 21

`--min-api 21` 无法 desugar invoke-custom：

```text
169 处 Instruction is unrepresentable in DEX V35: invoke-dynamic
```

产物运行时必抛，dex 必须 `--min-api 26`；这意味着 Android 21–25 也只能回退 JS。

## 6. Rhino 发行包对比

| 包 | 直接调用 codegen | 适合 dex | 备注 |
|---|---|---|---|
| `org.mozilla:rhino-runtime:1.7.15` | 是 | 是 | 无 `Bootstrapper`；runtime-only，1.2 MB |
| `org.mozilla:rhino:1.7.15.1` | 是 | 构建期编译器 | 含 tools/jsc |
| `org.mozilla:rhino-runtime:1.9.x` | 否 | 否 | 含 Bootstrapper/dynalink 路径 |
| `org.mozilla:rhino-engine` | — | 否 | JSR-223 包装，对 dex 无帮助 |
| `org.mozilla:rhino-kotlin` | — | 否 | 1.9.x 才有的 Kotlin 扩展 |

1.7.15 也不是 drop-in：

```text
没有 org.mozilla.javascript.lc.type.TypeInfoFactory
NativeJavaObject 构造是旧签名 (Scriptable, Object, Class<?>)
```

cadroid 的 `RhinoEngine.wrapAsScriptable` 需要适配，其他 API 差异要编译后逐个处理。

## 7. 当前决策

```text
1. 接受 JS 解释模式作为启动路径
2. AAR 提供可选 Java 启动调度接口
   - cadroid 反射检测
   - 有接口：由 CA Java 读 manifest、调度 stdlib/core/lazy
   - 无接口/失败：回退默认 JS 启动
3. buildJs 默认多文件，单文件只作为源码/调试产物
4. 每个可调度 chunk 保持 ≤ 64 KiB
   - 为未来 Rhino 1.7.15 dex 预编译留路
   - 2026-12-13 实测 24 块最大 59,901 B，无超限
```

解释模式的现状：

```text
24 块 lazy
真机 24/24
无 dynalink
冷启动约 12–15s
```

## 8. 未来可选路线

```text
A. Rhino 1.7.15 runtime + 1.7.15 build compiler
   最现实；需要适配 TypeInfoFactory/NativeJavaObject 等 API

B. Fork Rhino 1.9.2，增加 direct-call codegen 模式
   工作量大；需要把 41 个 addDynamicInvoke 调用点改回直接调用

C. 构建期 iCode / script.obj 预编译镜像
   不走 dex，保留解释执行，只省 parse/compile

D. 换启动核心引擎
   QuickJS / 自研 bytecode，Rhino 退兼容层
```

当前不启动 A/B，只保持解释模式和多文件 ≤64 KiB 的约束。

## 9. 复现资料

- 设计稿：[startup-dex-plan.md](archive/startup-dex-plan.md) §14
- 构建脚本：`tools/tasks/build/buildDex.mjs`（实验性，未提交）
- D8：Android build-tools 37.0.0，`--min-api 26`
- 真机：PERM10 / Android 14 / API 34
- 关键日志：`build/logs/dex-poc-device-20261212-221859.log`
- 摘要：`build/logs/dex-poc-device-summary.log`
- 对照 jar：`agreement.jar` 171,169 B / 213 class → dex 241,260 B（1.41×）

## 10. 一句话

**dex 化不是封装问题，是 Rhino 1.9 的编译产物整体依赖 Android 不存在的 `jdk.dynalink`；解释模式是目前唯一稳定的启动路径。**
