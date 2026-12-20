module: androidTest/ui/settings/
level: L2
parent: ../CLAUDE.md
members:
  SettingsScreenTest.kt: ComponentActivity 宿主设置页外观切换与大字号回归仪器测试（按 testTag 操作 appearance_mode_system/light/dark/black 四档模式与 appearance_accent_amber/moss/berry 三档强调色，验证模式与强调色各自独立选择、互不联动、SharedPreferences 持久化且新仓库实例可读回；1.5×/2.0× 字号与 320dp 小屏横屏最大字号下模式区块与滚动可达的强调色区块可见；模式与强调色说明文案常显；测试前后备份/恢复 app_settings）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
