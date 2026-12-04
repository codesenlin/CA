# 冷启动：内置 dex + JS 回退方案

> 状态：设计稿，待 PoC
> 目标：默认冷启动不走 Rhino 解析，热更新仍保留 JS 通道
> 前提：主引擎仍是 Rhino；QuickJS 侧载不变

## 一、核心想法

APK 同时带两份脚本产物：

```text
bundled.dex   构建期由 Rhino ClassCompiler + D8 生成
bundled.cjs   原始 JS，兜底 + 热更新基础
```

启动时：

```text
没有合法热更新 → 加载 bundled.dex
有合法热更新 → 加载热更新 JS
dex 失败      → 回退 bundled.cjs
热更新失败    → 回退 bundled.dex
```

## 二、为什么不只带 dex

```text
dex 是 APK 的一部分，不能单独热更新
否则等于绕过 APK 签名

JS 仍是热更新通道
但走 JS 的启动会重新解析，慢
所以热更新是“临时体验”，不是长期路径

JS 还是 dex 加载失败时的兜底
```

## 三、构建产物

```text
assets/script/
  manifest.json
  bundled.dex
  bundled.cjs
```

manifest 示例：

```json
{
  "shell": 26,
  "rhino": "1.9.2",
  "revision": 20769,
  "mode": "dex",
  "dex": {
    "file": "bundled.dex",
    "sha256": "...",
    "mainClass": "com.xero.ca.script.generated.Script"
  },
  "js": {
    "file": "bundled.cjs",
    "sha256": "..."
  }
}
```

要求：

```text
dex 和 cjs 必须同源、同 revision
两边 hash 都写入 manifest
mainClass 由 ClassCompiler 实际返回，不能手填猜测
```

## 四、构建流程

```text
CA 源码
→ bundled.cjs
→ Rhino ClassCompiler
→ *.class
→ D8 --min-api 21
→ bundled.dex
→ 计算 hash
→ 生成 manifest
→ 打进 APK
```

关键约束：

```text
构建机 Rhino 版本必须和 APK 内 Rhino 完全一致
D8 后要保留 org.mozilla.javascript.**
生成类需要可被固定 mainClass 找到
ClassCompiler 失败时构建显式失败，不能悄悄退回纯 JS
```

## 五、启动决策

```text
1. 读取内置 manifest
2. 读取本地热更新 manifest（若有）
3. 校验热更新：
   - 签名
   - shell 版本
   - Rhino 版本
   - revision > bundled.revision
   - 文件 hash
4. 合法 → 加载热更新 JS
5. 不合法/不存在 → 加载 bundled.dex
6. dex 加载失败 → 加载 bundled.cjs
7. 热更新加载失败 → 回退 bundled.dex
```

启动时只读本地状态，不做网络检查。

```text
启动：本地决策
后台：检查/下载热更新
下次启动：生效
```

## 六、热更新规则

热更新目录：

```text
files/rhino/hotfix/
  manifest.json
  core.cjs
  lazy-*.cjs
  *.sig
```

必须满足：

```text
revision > 当前 bundled revision
shell == 当前壳版本
rhino == 当前 Rhino 版本
签名有效
每个 chunk hash 匹配
```

APK 升级后：

```text
bundled.revision >= hotfix.revision
→ 忽略并删除旧热更新
```

否则旧热更新会盖住新 APK 的 dex，这是最容易出事的点。

热更新不应无限续命：

```text
只对当前壳版本生效
新 APK 发布后自动作废
```

## 七、dex 加载

```text
API 26+   InMemoryDexClassLoader
API 21–25 DexClassLoader + 只读私有文件
Android 14+ 注意动态代码加载限制
```

调用：

```text
Class.forName(mainClass, false, loader)
→ getMethod("exec", Context, Scriptable)
→ invoke(null, cx, scope)
```

生成类仍需：

```text
Rhino 运行时
现有 scope
ScriptInterface / JavaBridge
R8 keep 规则
```

## 八、回退与错误

```text
dex 文件缺失/损坏/hash 不对
→ bundled.cjs

dex 类加载失败/exec 失败
→ bundled.cjs

热更新文件缺失/验签失败
→ bundled.dex

热更新 exec 失败
→ bundled.dex
```

每次回退都要打日志：

```text
Script: dex load failed, fallback to bundled.cjs
Script: hotfix invalid, fallback to bundled.dex
```

## 九、测试矩阵

```text
冷启动：dex 正常
冷启动：dex 损坏 → cjs
热更新：合法 → js
热更新：签名错误 → dex
热更新：revision 过低 → dex
APK 升级：旧热更新被清理
热更新 JS 执行失败 → dex
Android 14 动态代码加载
16KB 设备
低内存
```

## 十、风险

```text
P0  Rhino ClassCompiler 能否编译 CA 真实脚本
P0  生成 class 在 Android/D8 上语义是否一致
P1  旧热更新覆盖新 APK
P1  dex 体积和类数量
P1  动态代码加载政策
P2  构建时间、R8 keep、构建可复现
P2  热更新多文件 manifest/签名复杂度
```

最大生死线：

```text
Rhino 优化器对 CA 的 eval / 动态属性 / Java 桥是否兼容
```

如果 P0 不过，这条路线直接停，不要继续改主构建。

## 十一、实施顺序

```text
P0  最小 PoC：小 JS → class → dex → Android 加载执行
P1  CA 真实 bundle 编译测试
P2  双产物构建 + manifest
P3  启动 resolver + 回退
P4  热更新 revision/清理
P5  真机冷启动对比
```

## 十二、结论

```text
方向可行，但先证明 P0。
在 P0 通过前，不改主构建、不动热更新格式。
```

相关：

- [startup-performance.md](startup-performance.md)
- [startup-split-plan.md](startup-split-plan.md)
