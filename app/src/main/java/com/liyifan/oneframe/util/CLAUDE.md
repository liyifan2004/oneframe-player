module: util/
level: L2
parent: ../CLAUDE.md
members:
  AppLog.kt: 统一日志门面（AppLog d/i/w/e/failure 与 AppLogLevel、AppLogWriter），标签统一加 OneFrame/ 前缀；DEBUG 构建才输出 d，w/e 始终输出，failure 记录操作名与关键上下文；支持 installWriterForTest 测试注入与 JVM 单测桩安全降级
  AppLocaleContext.kt: 应用语言上下文统一助手（AppLocale.localizedContext/localizedConfiguration/currentContext/systemBaseLocale/currentLanguage 与 Context.withAppLocale()）：从 AppLanguageStore.current 读取当前应用语言，以 API 33+ LocaleManager 系统每应用语言或 Resources.getSystem() 为基准调用 resolveResourceLocaleOverride，经 Configuration.setLocale + createConfigurationContext 返回本地化 Context，localizedConfiguration 在系统新配置上重放应用语言供 MainActivity.onConfigurationChanged 刷新包装资源，供 attachBaseContext、Service/Receiver/Widget/Tile/通知/ViewModel 等非 Compose 路径使用
protocol: 变更时更新此头部，然后检查 CLAUDE.md
