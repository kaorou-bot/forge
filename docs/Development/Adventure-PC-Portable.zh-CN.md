# Windows 独立冒险便携测试包

## cn1127 更新（2026-11-27）

本轮目标为 Windows x64 独立冒险完整便携测试包，随包附带 0.2 存档修改器。
基线为已发布的 `d4a43563c203981bbc96199386141aa1f095423e`（cn1127），
复用固定开发树与缓存，保留未提交的独立客户端修复，不正式发布。

- 合并新版 GameStage 的对话操作与 MapStageDialog 的窗口约束：正文使用外层滚动区，
  避免嵌套滚动；保留肖像的宽度预算、长选项滚动和鼠标焦点。正文翻到边界后，
  上下键可继续切换选项。实际窗口和设备行为仍须人工体验。
- 修改器构建明确要求配套游戏目录，从唯一游戏 JAR 生成启动脚本和版本记录，
  不再固定引用 cn1103r2；继续保留自动备份、原子替换、过期快照和游戏进程保护。
- 新包内置当前卡库、译文、Java 21、中文字体及修改器。旧包和真实存档不作为测试写入对象。
  旧版存档的读写兼容性以本轮独立测试报告为准，完整游戏读档玩法不在自动化覆盖范围内。

基线更新前的本地改动保留在 stash `23513dd99097d029239956e0b5bf0a5b5e8ac884`；
迁移记录位于主工作区 `dist/adventure-update-cn1127`。与本轮无关的发布脚本修改、
`forge-card-api`、主工作区历史冲突均保留。

2026-11-03；开发任务 `01a1a189-b429-70d0-ac14-18abc574060f`。

基线 `f3760bc94ebbd367ebcd85803f63fadb734fe77a`，固定开发树
`C:/Users/Administrator/Documents/ChatGPT/mtg forge 汉化-android-language-fix-20261008`，
分支 `codex/android-language-stability-20261008`。本轮以未提交变更开发，未改变根项目版号。

## 范围

独立 `forge-gui-mobile-dev` / `forge.app.Main` / LWJGL3 冒险客户端，复用 cn1103r2
的移动端、Adventure 代码和全部共用资源。不是普通 Swing 桌面版的 Quest 冒险之旅。
本轮只提供 Windows x64 便携测试 ZIP，不制作安装器、不提交或推送、不发布或部署。

- EXE 固定以所在目录为工作目录，寻找包内 runtime，要求 64 位 Java；CMD 使用同一
  runtime、透传窗口参数并返回 Java 退出码。EXE 版本信息采用当前项目版本。
- 包内 Java 21 由 Windows x64 JDK 的 jlink 生成，无需系统 Java 或开发工具。
- 打包完整 res，保持现有中文译表来源、地图、卡牌规则及 tokens 不变。
- forge.profile.properties 将用户数据与缓存定向到包内 data/cache；初始配置为 zh-CN、Adventure。
- cache/fonts 附带 Android 同源的 SourceHanSansCN.ttf，初始 UI_CJK_FONT 为 SourceHanSansCN；
  许可证复用像素字体许可目录内含真实 Adobe 版权信息的 Source-Han-Sans-OFL.txt。
  TTF SHA-256：786714cef32ef795bdc3342b58ad887a46d7dfb89722fc18e00186dbf33668c0。
- 独立 Main 标记 forge.adventure.standalone；AssetsDownloader 对非 Android 且带该标记的
  进程跳过程序/资源更新并继续启动。当前更新清单的 desktop 指向另一种客户端，不能使用。
  不改变 Android 或普通桌面启动器的更新渠道，不影响原有卡图下载。
- 新包解压到新目录使用，避免覆盖初始配置。存档迁移前备份，整包搬动保留相对目录。

## 构建

先遵守主工作区 AGENTS.md 和 Workspace-Maintenance.zh-CN.md，确认固定开发树/缓存无人占用。
在固定开发树运行 PowerShell 7：

```powershell
./deploy/build-adventure-portable.ps1 `
  -Maven 'C:/Users/Administrator/Documents/ChatGPT/mtg forge 汉化/.tools/apache-maven-3.9.12/bin/mvn.cmd' `
  -TestId test01
```

默认输出到固定开发树 dist/adventure-portable。脚本借用空闲 ASCII 盘符构建，结束回收自身
映射并恢复环境变量。复用已有 Maven 缓存，不执行 clean、不删除现有输出；已有同名包时拒绝
覆盖，修复后使用新的 TestId。Maven 构建执行 Checkstyle，跳过测试执行，由独立测试任务验收。

完成后将候选 ZIP、SHA-256 和验证记录集中归档到主工作区 dist/releases 下的冒险测试目录。
目录名含 test，不能据此视为已经正式发布。保留现有其他平台安装包与资源归档。

## 验收与边界

必须独立验证当前源码编译、Adventure 本地化回归、实际 ZIP/资源逐项一致性、启动器 JAR
引用、Java x64 运行时、Windows 本地库、中文默认值、包内目录隔离、错误客户端更新保护。
默认不启动游戏 GUI、不执行模拟器或实机测试。仅 Java 命令行探针不等同于游戏启动通过。

界面排版、图形驱动兼容性、键鼠/手柄交互、全部玩法和完整历史存档端到端加载未覆盖。
保留旧资源限制 c_a_gold_draw 引用缺少 token 脚本。现有 Round43 是 Android/普通桌面版
验收，不能当作本轮独立冒险包已通过。

独立测试任务：01a1a197-08e4-7630-9936-dcc9122ebaca。
test01 的 10 模块编译/Checkstyle 与 92 项聚焦自动化通过；制品检查发现主界面/对局
缺 CJK TTF 且 UI_CJK_FONT 为空，实际皮肤字体缺汉字，因此 test01 不通过、不作为交付包。
上述字体打包及配置是 test02 修复，未更改字体渲染或其他产品源码。
test01 报告位于 dist/independent-network-tests/adventure-pc-test01/final-report.txt。
独立复测状态：test02 通过约定的编译、自动化、静态及非 GUI 制品检查，P1 字体问题关闭。
本轮重新执行 10 模块 package/Checkstyle 和 92 项测试，全部通过；不继承 test01 的测试次数。
57,007 个 ZIP 条目 CRC/路径校验、55,945 个 res 文件哈希和 3,472 个 Forge 类与独立重编译
一致性检查通过。候选字体经真实配置解析并由 AWT/FreeType 打开；9 份包内中文来源经现有
产品归一化后的 4,054 个可见字符无缺字。更新保护、目录隔离、运行时本地库和 CMD 探针通过。

最终 ZIP：主工作区 `dist/releases/adventure-cn1103r2-test02/Forge-Adventure-2.0.15-cn1103r2-Windows-x64-test02.zip`。
长度 314,069,716 字节，SHA-256 `f28baeb85d38a248902f3dcde8c4fd1a427a67b7204b6ba1aa75ebde9a413fe0`。
完整报告：固定开发树 `dist/independent-network-tests/adventure-pc-test02/final-report.txt`，
归档副本随包保存为 `independent-test-report.txt`，`records` 保存本轮源码快照和验证证据。

测试已归还源码/缓存，无运行中的测试进程。test01 临时 Q: 映射及只读链接曾被自动审批
策略阻止清理（未提供更具体原因），保持原样；本轮未重试，未触及链接目标。
开发复核后只补记本文和交付记录，没有改变受测产品代码或正式候选 ZIP。
源码改动尚未提交、推送或正式发布；上述未覆盖范围和旧资源限制继续有效。

## test03：用户冷启动反馈修复

用户运行 test02 后停在 Welcome to Forge。真实日志显示 Game BT0 在
AssetsDownloader.run 读取加载提示时，经 Localizer.lookup 抛出 ResourceBundle 空指针；
后台初始化回调尚未执行。现有非 GUI 更新保护探针模拟了 Localizer，遗漏这一冷启动状态。
日志副本为 dist/adventure-portable/startup-fix/user-test02-forge.log。

修复：独立 PC 入口在跳过更新、读取提示之前，按已选语言初始化真实语言资源。
Android 原有的语言初始化保留，退出路径仍直接返回。要求新增使用真实未初始化 Localizer
的回归测试，旧包复现异常、新包继续加载回调；界面和线程调度可隔离，不能模拟语言结果。

为减少资源管理器解压的路径长度，test03 起 ZIP 名为 ForgeAdventure-test03.zip 形式，
内部顶层固定 ForgeAdventure；完整版本身份仍记录在 package-info.json 与版本文件中。
构建解包目录为 dist/adventure-portable/<TestId>/ForgeAdventure，仍复用固定源码树和缓存。
独立复测沿用任务 01a1a197-08e4-7630-9936-dcc9122ebaca，结果通过：同一真实语言对象
冷启动探针在 test02 中文/英文均复现 NPE，test03 均显示正确提示、回调一次，另 6 个分支通过。
获授权新增 AssetsDownloaderColdStartTest.java，每个场景独立 JVM；最终重跑原 92 项与
新增 8 项，共 100 项零失败、零错误、零跳过，10 模块 package/Checkstyle 通过。
全部 55,945 个资源、3,472 个产品类、字体/运行时及短目录 ZIP 均通过本轮检查。

最终 ZIP 归档：主工作区 dist/releases/adventure-cn1103r2-test03/ForgeAdventure-test03.zip，
311,731,243 字节，SHA-256 18b4ed7964efcaccdbf072812d21174f6d5ff37aa66061715e1b19d7dc36bbd8。
报告：dist/independent-network-tests/adventure-pc-test03/final-report.txt，随包留归档副本。
test02 的旧通过记录保留为历史证据，已标记存在真实冷启动缺陷，不再作为当前交付候选。

独立测试还在开发替换之前只读核验了用户 D 盘现有安装，56,152 个不可变文件全部一致，
确认并非解压缺文件导致这次卡住。开发在测试完成后备份旧 JAR、版本及说明文件，再从受测
test03 解包目录替换对应文件；旧文件保留在该安装目录 backup-before-test03，data/cache
共 5 个现有文件前后 SHA-256 不变。修复凭据为随包 records/user-repair-test03.json。
用户目录仍沿用原 test02 文件夹名，程序版本标记已更新为 test03。没有自动启动游戏窗口。

本轮验证关闭的是已确认的冷启动语言异常；完整欢迎页后 GUI 加载、真实关闭交互及全部玩法
仍未覆盖。开发复核后仅补记本文、归档报告及执行上述本机修复；未提交、推送或正式发布。

### test04 对话框越界修复（test04r3 独立验证通过）

用户截图对应城镇教程译文；真实皮肤和中文字库自动化复现旧 Dialog 高 309，
超过横屏 HUD 的 270 虚拟高度。新增 MapStageDialog，保留原正文、标题和按钮表，
限制窗口宽高，正文与选项分别滚动；普通继续按钮固定在底部，长选项区限高。
MapDialog、GameStage 与 MapStage 的固定文本/按钮宽度改为视口内动态宽度，
保留字体大小和中文换行。取消触摸焦点时不再触发跳字，键盘焦点滚动使用明确的顶部坐标。

test04 初候选未通过独立测试：正常竖屏仍有 24/30 的横向滚动范围，另有焦点滚动与
取消拖动误跳字问题。该候选不得作为交付包。最终 test04r3 复用同一独立测试任务，
最终编译、109 项回归与制品检查已通过，结果见下文。
新增测试 MapStageDialogTest.java 使用真实 Scene2d、皮肤几何和字体，只模拟平台/GPU边界；
不表示实际窗口交互或真实设备已验证。测试期间未操作用户游戏进程或存档。

test04r1 打包检查发现旧 POM 从模块根目录用 **/文件名收集资源，会再次收集
target/classes 内的副本；每次构建增加一层 target/classes。test04r2 改为精确列出
fallback_skin 的 8 个文件和 splash/logo.gif。已有 72 个生成副本已逐字节核对原始
资源后移至 dist/adventure-portable/dialog-fix/nested-resource-cache-before-test04r2 留存，
预览记录为同目录 cache-move-preview.json；未清除其他编译缓存。

test04r2 独立复测确认原 8 项布局及 8 项冷启动通过，但新增滚轮场景发现鼠标移至
选项后仍滚动正文。test04r3 为两处 ScrollPane 增加鼠标进入/移动时的滚动焦点更新，
保留触摸和点击事件；开发预检及独立针对最终成品的 9 项对话框测试全部通过。

最终结果（2026-11-04 复核收尾）：原 100 项加新 9 项共 109 项通过，无失败、错误或跳过；
10 模块 package/Checkstyle 通过，连续构建未增加资源；3,476 个产品类与候选逐字节一致。
正式 ZIP 的 CRC、安全路径、55,945 个资源、字体覆盖、runtime 和启动器均已核验。
forge-gui-mobile/pom.xml 补充同版本 gdx-platform:natives-desktop 的 test 依赖后，
普通 Maven 测试命令无需额外 classpath 参数即可通过。候选包生成于测试依赖补齐前，
与最终构建仅 build.txt 和嵌入 POM 的 test 依赖不同，全部运行代码和资源相同。

正式候选位于主工作区 dist/releases/adventure-cn1103r2-test04r3/ForgeAdventure-test04r3.zip，
308,202,599 字节，SHA-256 5e292fee43ef148d22a949f9783656de455851da1a4db6f884128ac663d0268a。
独立证据目录：dist/independent-network-tests/adventure-pc-test04r3。

在确认用户游戏关闭后，开发备份并替换原安装的 JAR、版本文件、包身份与使用说明；
备份位于该安装下 backup-before-test04r3。data/cache 共 29 个文件更新前后哈希一致，
未启动游戏窗口。修复凭据：dist/adventure-portable/dialog-fix/user-repair-test04r3.json。
仍是本地测试包，未正式发布、提交或推送；真实界面交互、设备兼容性和全部玩法未覆盖。
