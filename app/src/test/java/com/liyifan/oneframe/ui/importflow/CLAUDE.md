module: test/ui/importflow/
level: L2
parent: ../CLAUDE.md
members:
  ImportScrollPolicyTest.kt: 导入滚动恢复纯规则与源码门禁（仅 currentPath 变化时滚到首项、rememberSaveable 保留上次路径，2 个用例）
  ImportScreenSemanticsTest.kt: 导入页文件夹行无障碍状态描述映射测试（未选中/已选中/已包含在上级文件夹中 3 个用例）、系统返回优先关闭搜索的 importBackAction 纯规则与搜索框接入 AppSearchField 源码门禁（1 个用例）、权限快照编解码与 rememberSaveable 恢复（2 个用例）、PermissionContent safeDrawing/可滚动空态不重复叠加 IME padding、空态单一主操作与受限空态主操作加次级链接、扫描失败条对称 16dp 栅格、首次扫描取消按钮承接 TV 初始焦点、扫描进度与中英资源、受限横幅 AppStatusBanner 警告档 + FlowRow 双动作、当前文件夹 title 字阶与 Motion spring 与 SELECT 触觉、文件夹行 item/caption 字阶与 TAP 触觉、底栏单行摘要等宽数字、导入跳过单复数文案、错误语义 AppStatusBanner Error 档且无中性旧提示、文件夹主点击行共享焦点环、AppTextButton 继承共享样式与搜索无结果 SearchOff 源码门禁（合计 21 个用例）
  ImportModernizationGateTest.kt: 导入页现代化组件与 ViewModel 接线源码门禁（全局提示通道无自建 Snackbar、已选清单 AppBottomSheet、AppSearchField 与 AppIconButton 必填说明及 AppSpinner、扫描取消空态中性信息图标、AppStatusBanner 语义档与 AppIconSize 四档、ImportViewModel 导入进度与取消接线，5 个用例）
  ImportSelectedFoldersTest.kt: 已选文件夹相对根路径展示纯规则（本地化分隔符由调用方传入）与已选清单底部弹层两行省略、移除读屏描述与不再展示底栏名称预览源码门禁（2 个用例）
  ImportBrowseStateCodecTest.kt: 导入浏览状态编解码测试：round-trip、根路径与勾选、特殊字符转义、坏数据回退、500 条/64KB 截断与去重（10 个用例）
  ImportBrowseRestorePolicyTest.kt: 导入浏览状态恢复纯规则测试：路径缺失回落根、部分失效丢弃、父子归一化、根目录选择与 restoreWithReport 失效计数（8 个用例）
  ImportViewModelTest.kt: 导入状态模型单测：当前节点解析、搜索激活、嵌套选中归一化计数、选中媒体数与预计占用大小、空树/失效路径回退、错误模型、强制重扫启动决策、导入完成/进行中/取消终态归约、导入进度比例夹取、通知语气与稳定去重 id、底栏与顶栏刷新显示规则、权限申请前后快照判定（受限访问一律重扫，仅非受限且快照不变才 NO_CHANGE，拒绝/永久拒绝）、永久拒绝安全读取、初始焦点 key 优先级、搜索按钮归还与权限级别纯规则、路由搜索状态与导入内容动作载体（16 个用例；ImportViewModel 依赖 Application/MediaStoreScanner 无法在纯 JVM 实例化）
  ImportTaskSelectionTest.kt: 后台导入结果相关纯逻辑测试（导入成功后仅移除已导入来源路径并保留新选择、路径归一化、ImportNotice 结果与取消模型）
  ImportFolderStatusTest.kt: 预归一化已导入路径的精确/祖先/相似前缀/根导入判定测试（2 个用例）
  ImportRound18GateTest.kt: 第十八轮导入页验收门禁：搜索自动聚焦纯规则与一次性 rememberSaveable 标记源码门禁（搜索框已改走 W0 AppSearchField）、媒体权限请求（结果型默认 suppressPause）与系统设置单向跳转（suppressPause=false）经 markAppInitiatedExternalIntent 与 launchAppInitiatedExternalActivity 守卫门禁、PredictiveBackHandler 返回优先级门禁、浏览状态存储经 AppPreferences 惰性读写并在 IO 首次读取门禁（5 个用例）
protocol: 变更时更新此头部，然后检查 CLAUDE.md
