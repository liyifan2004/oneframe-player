module: test/i18n/
level: L2
parent: ../../../../../../../../CLAUDE.md
members:
  StringResourceParityTest.kt: 全项目 values/values-en 字符串资源一致性门禁测试（键集双向一致、重复键、printf 占位符多重集合、非空、XML 良构、资源目录可发现性、禁止大写 \U 转义与英文导入分隔符转义，9 个用例）
  AppLocalePropagationTest.kt: 多上下文应用语言传播源码门禁（AppLocale 使用 AppLanguageStore 与系统基准 Locale + resolveResourceLocaleOverride + 仅 Locale 增量 Configuration + createConfigurationContext、Application/MainActivity/PlaybackService/ScreenRecordingService/PlaybackTileService attachBaseContext 经 withAppLocale 接线、更新通知/播放与录屏渠道/录屏入库文件夹名/挂件/磁贴/M3U/Home 实时 provider 与语言切换刷新/Import/SettingsBackup/SettingsMissingMedia/SettingsCache/SettingsReset/PlayerScreenEffects/PlayerCapture 本地化上下文读取，3 个用例）
  DomainI18nGateTest.kt: 领域层 i18n 门禁（domain/data 面向用户硬编码中文扫描，放行内部解析关键词/旧存储语言前缀/内部日志异常调用/撤销载荷解析异常与仓库内部回退原因；DomainStringKey/DomainPluralKey 在 values 与 values-en 资源存在性、AndroidUserFacingStrings 映射与 domain 键 resourceName 一致及 AppLanguageStore 注入接线，3 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
