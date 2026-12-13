# CA AAR consumer 保护规则（打包进 AAR 根部的 proguard.txt）。
#
# cadroid 等消费方通过反射查找 com.xero.ca.aar.CaAarStartup、并用动态代理实现
# CaAarStartup$Host。这两个类没有任何编译期引用，R8 会当成不可达代码删掉，
# 所以必须由 AAR 自己带 keep 规则（consumer rules），不能依赖消费方记得加。
#
# 保持范围只到 com.xero.ca.aar 包：AAR 里的脚本资产 / libs jar 不需要 keep。
-keep class com.xero.ca.aar.CaAarStartup { public *; }
-keep interface com.xero.ca.aar.CaAarStartup$Host { *; }
-keep class com.xero.ca.aar.CaAarStartup$* { *; }
