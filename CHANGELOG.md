# 更新日志

## v4.21.65 (2026-12-04)

**加载器界面放大 1.3 倍并修复放大后的点击与偏色；修复 1.8.9 开启破床后 ESP 不显示；ESP 3D+ 新增碰撞箱开关**

### 新增

- **ESP → 3D+ 碰撞箱**：新增「显示碰撞箱」「显示正常碰撞箱」两个开关（默认关闭）。勾选后绘制带 HitBoxes 模块扩张量的碰撞箱；再勾「显示正常碰撞箱」会用反色框标出原版尺寸做对照。3D 与 3D+ 现在共用同一套碰撞箱绘制逻辑。
- **加载器字体超采样**：字体按 1.3 倍烘焙后再按逻辑字号显示，放大窗口后文字不再发虚。

### 修复

- **加载器放大后右上 `-` / `×` 点不动**：ImGui 的悬停与命中判定用的是物理像素窗口尺寸，而界面按 824x484 逻辑画布绘制，右上按钮的物理坐标落在逻辑窗口之外。后端现在沿用宿主预设的 `DisplaySize` 并把光标坐标映射到逻辑空间，按钮、拖动、输入全部恢复。
- **加载器 logo 与浏览器页绿色偏黄**：纹理上传时把 GDI+ 的 BGRA 缓冲当 `GL_RGBA` 读取，红蓝通道互换；改用 `GL_BGRA` 上传。
- **1.8.9 开启「破床」后 ESP（3D / 2D / 3D+）全部消失**：破床在世界阶段调用 `GuiRenderPrimitives.Y()/D()`，legacy 分支的 `NativeBridge.rs` 不会恢复投影，绘制结束后世界投影停在 GUI 正交矩阵。现在 legacy 版本把破床指示器延后到 HUD 阶段绘制，并给状态清理加 `try/finally`。
- **1.8.9 ESP 2D 不显示**：`ESP2D.renderImpl3D` 在 1.8.9 调用 `updateProjectionMatrix` 时因缺少渲染信息映射抛 NPE，`pendingBounds` 恒为空；legacy 分支不再调用该方法（矩阵本来就由 `RenderUtil.WChecked` 直接读取）。

### 调整

- **加载器整体放大 1.3 倍**：窗口客户区变为 1071x629，内容仍按 824x484 逻辑布局绘制与命中。

## v4.21.64 (2026-12-04)

**重写加载器界面（参考 Vape GUI 预览工程），修复加载器点击无效；ESP 新增 3D+ 模式；杀戮光环/静默杀戮选项改名为「冷却攻击」**

### 新增

- **加载器界面重写**：ImGui 自绘的 824x484 无边框窗口（圆角、半透明外缘、右上 `-`/`×`），页面按参考稿重排：登录、浏览器登录、选择 Minecraft、注入进度、缓存提示、加载完成、启动器过期、错误。
- **ESP → 3D+**：新增第 5 种模式，按玩家/和平/中立/敌对分级染色，支持填充、透明度抖动、距离范围与数量上限。

### 修复

- **加载器界面点不动**：后端 `ImGui_ImplGlfwGL2_NewFrame()` 里已经调用过一次 `NewFrame()`，`renderFrame()` 又调了一次，第二次把鼠标点击边沿与悬停窗口全部重置。删掉重复调用后按钮、输入框、进程列表均正常响应。
- **错误页重复行**：红字只显示本地化说明，原始技术信息保留在底部灰字；「复制错误」现在同时包含退出代码与技术行。
- **加载器元素错位**：登录输入框、缓存页「是/否」、完成页「关闭窗口」以及各页文字统一对齐画布中线 412。

### 调整

- **移除「游戏启动时自动注入」开关与左侧设置抽屉**：加载器不再写 `.vapeclient/auto.preference`、不再生成 `auto-inject.log`，注入入口只剩登录后选择进程。
- **杀戮光环「完美挥击」→「冷却攻击」**：更新过期的提示文案；新增版本检测，1.8.9（无攻击冷却）上自动关闭并弹通知，选项在 1.7.10 隐藏。
- **静默杀戮「完美挥击」→「冷却攻击」**：仅改名，行为不变。
- 英/中/法/葡/西五语文案同步。

> 4.21.63 及更早版本的所有修复均保留。

## v4.21.63 (2026-11-30)

**修复：1.21.11 药水效果图标导致的驱动级崩溃；新增自瞄「始终运行」开关与脚本 onPostTick 回调；加载器自动注入默认关闭**

### 修复

- **1.21.11 崩溃（NVIDIA 驱动 `nvoglv64.dll` 访问越界）**：崩溃栈落在药水效果图标的离屏截图 `glReadPixels`。旧实现把图标画进 18x18 帧缓冲后读回像素判断是否画成功，这个读回在 1.21.11 的渲染管线上会让驱动越界写内存。现在不再做离屏截图，直接记录精灵所在图集的纹理与 UV 绘制，视觉一致且不再崩溃。
- **自瞄在界面打开时停止瞄准**：新增「始终运行」开关后可绕过界面/失焦判断（默认关闭，行为与之前一致）。

### 新增

- **AimAssist → 始终运行**（`Always run`，默认关闭）：打开背包、ESC 菜单等界面时仍然瞄准。英文与中/法/葡/西同步。
- **脚本事件 `onPostTick`**：在客户端 tick 结束后触发（此时位移与旋转包已经发出），脚本可以在这里攻击，避免「攻击包早于位移包」被判包序错误。`docs/scripting.md` 已补充。

### 调整

- **加载器「游戏启动时自动注入」默认关闭**：没有偏好文件时不再自动注入，需要手动打开开关或直接点进程注入；之前手动打开过的用户保持开启。

> 4.21.62 及更早版本的所有修复均保留。

## v4.21.62 (2026-11-29)

**修复：床板 ESP 被方块遮挡、每次重新注入自动关闭，破床进度框压住原版 GUI；躲猫猫介绍改为「显示躲起来的人」**

### 修复

- **床板 ESP 被方块遮挡**：使用批次渲染的版本（1.21.11 等）上，面板会随批次能力状态重新开启深度测试，被墙、地板挡住。现在绘制期间关闭深度测试与深度写入并在结束后恢复，信息框、物品图标与距离文字隔着方块也能看到。
- **床板 ESP 每次重新注入自动关闭**：`BedPlates` 在 `ModManager` 里被注册了两次（一次无约束、一次带 `≤1.20.4` 版本约束），带约束的实例覆盖了模块表，开关不写入档案，读档时又被 toggle 掉。删除重复注册后状态可以正常保存。
- **破床进度框压在原版 GUI 之上**：进度框改为在世界阶段冲刷（HUD 正交矩阵 + `flushGuiBatches`），打开背包、聊天等界面时会被游戏 GUI 正常盖住。

### 调整

- **躲猫猫（PropHunt）介绍**：由「显示所有隐藏道具的位置」改为「显示躲起来的人」，英文及法/葡/西同步。
- **长矛秒切（AutoLungeSwap）**：「Swap back delay」最小值由 0 改为 1 tick，避免出现 0 延迟的瞬间回切。

> 4.21.61 及更早版本的所有修复均保留。

## v4.21.61 (2026-11-28)

**新增：脚本 API 的视角/跳跃/滑翔操作与脚本自动重载；修复 NeoForge 1.21.11 透视不注入、脚本按键在聊天框误触发**

### 新增

- **脚本 API：视角与移动**：新增 `look(yaw, pitch)`（走客户端鼠标增量通道写朝向）、`lookSilent(yaw, pitch)` / `clearLook()`（静默旋转，仅改服务端朝向）、`input.jump(true/false)`（模拟跳跃键）、`player.gliding`（滑翔状态）。配合已有的物品栏/世界/攻击接口，可以纯脚本实现飞行/换甲一类逻辑。
- **脚本自动重载**：每秒检查一次 `.vapeclient/scripts` 的文件变动（文件名 + 大小 + 修改时间），改动后自动重新编译并弹通知「已自动重载 N 个脚本」。同时移除了扩展分类里的「重新加载脚本」选项——不再需要手动点。

### 修复

- **透视（Chams）在 1.21.11 NeoForge 上不生效**：三个渲染注入任务从 javassist 源码注入改为 ASM 直接改写字节码。NeoForge 下注入的类是按字节定义的，javassist 找不到 `ChamsRenderHooks`，注入会整体失败（日志 `no such class`）；现在不再依赖类名解析。
- **脚本按键在聊天框打字时触发**：`onKeyPress` 之前没有判断当前是否打开了界面，现在与模块绑定键一致——聊天、背包等任意界面打开时不派发按键事件。
- **控制台 Java 互操作**：新增 `jvm.type(name)` / `jvm.exit(status)` 桥接，绕开 Rhino 对 `Packages` 的惰性解析；Java 异常会解包后显示类名与栈帧；作用域初始化失败时不再留下半成品（否则后续所有 `java.*` 都提示未定义）。
- **格挡（BlockHit）版本限制**：移除 4.21.60 引入的「仅 1.8.9 及以下可用」限制，恢复为全版本显示。

### 调整

- **脚本控制台**：输入框去掉默认占位提示文本。

> 4.21.60 及更早版本的所有修复均保留。

## v4.21.60 (2026-11-27)

**新增：脚本控制台（扩展分类侧边栏）；脚本 API 补齐物品栏/装备/世界/动作；加载器改为无边框窗口**

### 新增

- **脚本控制台**：位于“扩展”分类下方的独立入口，点开后是“输出区 + 输入框”的面板：输入任意 JS 表达式回车执行，`↑`/`↓` 翻命令历史，`print()` / `console.log()` 直接打到面板上。作用域与脚本模块隔离，带 2000 万条指令预算，`while(true)` 之类会被中止；同时提供完整 Java 互操作（`java.*`、`javax.*`、`Packages`），可用来调用任意 JVM 代码。
- **脚本 API 扩展**：`inv` 现在覆盖全部 41 格（热栏 0–8 / 背包 9–35 / 装备 36–39 / 副手 40），新增 `inv.armor()`、`inv.offhand()`、`inv.find(id)`、`inv.count(id)`；`player` 增加 `entityId`、`fallDistance`，`entities()` 增加 `id`；新增 `world.time()`、`world.blockAt(x,y,z)`、`attack(target)`、`swing()`、`useItem()` 与 `util.*` 工具函数。
- **加载器无边框窗口**：去掉系统白色标题栏，改为自绘圆角窗口（透明外缘、深色面板）+ 右上 −/× 胶囊按钮，按住顶部区域可拖动；页面内容、页面流转与注入流程均未改动。

### 修复

- **`.vapeclient` 清理误删脚本**：启动时清理遗留文件的逻辑只保留 `cache` / `config.json` / `log`，会把用户放在 `.vapeclient/scripts` 里的脚本连同目录一起删掉；现在 `scripts` 已加入保留名单。

> 4.21.59 及更早版本的所有修复均保留。

## v4.21.59 (2026-11-27)

**新增：长矛秒切（AutoLungeSwap）模块；修复破床进度圆环、箭头不跟视角、自动丢珍珠远距离不触发、NeoForge 上透视注入跳过**

### 新增

- **长矛秒切（AutoLungeSwap）**：按住触发键时自动切到带“突进”附魔的长矛发动突进攻击，随后切回原物品；支持等待攻击冷却、按住连续触发、最低饥饿值与切回延迟，仅 1.21.11+ 可用（分类：战斗）。

### 修复

- **破床进度圆环**：断床进度指示圈之前用的是没有按帧刷新的相机投影矩阵，只有朝向 -Z 时位置才对；现在每帧都按当前视角刷新，转头时圆环始终套在床上。
- **箭头 / 指示器**：同一原因造成快速转头时箭头残留旧方向，已一并按帧刷新。
- **自动丢珍珠**：识别珍珠主人的范围从 10 格放宽到 128 格，远距离敌方投掷的珍珠不再因“认不出主人”而不触发。
- **透视（Chams）在 NeoForge 上不生效**：NeoForge 1.21.11 运行期用的是 mojmap 原名，注射阶段拿不到 RenderType 类名导致两个注入任务被跳过，现在会回退到映射表里的类。

### 调整

- **格挡（BlockHit）**：限制为 1.8.9 及以下版本（其他版本上格挡行为不可靠）。

## v4.21.58 (2026-11-25)

**修复：安装 WalksyLib 后 Vape 的 ClickGUI（以及 HUD）被整帧覆盖、右 Shift 后鼠标已释放但界面看不见**

### 新增

- **WalksyLib 兼容层**：WalksyLib 会在 `GuiRenderer.render()` 返回时注入自己的收尾合成（`MsdfGuiRendererMixin` → `WLRenderSystem.flushText` / `finishGuiFrame`，用自建管线重建顶部玻璃层与 MSDF 文字），把同一帧里画好的 Vape 界面整块覆盖掉。现在启动时探测 `main.walksy.lib.core.render.WLRenderSystem`，检测到 WalksyLib 时不再在 GUI 阶段绘制，改到原版把主渲染目标 blit到屏幕之后（`EventFramePresent`）再补画 HUD 与 GUI；绘制时临时把批次 framebuffer 覆盖为屏幕默认 framebuffer，确保补画的内容真正落在屏幕上。没有安装 WalksyLib 时该路径完全不生效，行为与之前一致。

### 说明

- 走兼容路径时 HUD 与 ClickGUI 一起延后到帧末，因此会盖在原版聊天栏 / 计分板 / Tab 列表之上。

## v4.21.57 (2026-11-22)

**新增：透视（Chams）支持 1.21.11 与 26.x 的「原版皮肤穿墙」；加载器注入改为后台线程执行，注入时窗口不再「未响应」；闪现回退分批放包改动**

### 新增

- **透视支持 1.21.11**：1.17 之后实体渲染改成按 `RenderType` 批处理、1.21.11 更进一步改成提交节点（submit node）架构，旧的「按实体改 GL 深度状态」做法不可能生效。新实现改为在每帧绘制玩家皮肤时给该玩家管线写入正向深度偏移（等价老版本的 `glPolygonOffset(1.0, -2500000)`），既保留原版皮肤、又只让玩家几何体提前于墙体通过深度测试，披风/外层皮肤/盔甲之间的遮挡关系保持正常。
- **透视支持 26.1.x**：26.x 把管线深度状态合并成 `DepthStencilState` 记录（`depthTest` / `writeDepth` / `depthBias*`），已按新结构适配，26.1.2 实测通过。
- **加载器后台注入**：注入流程（劫持线程、manual map、等待 loader 进度、写入 DLL、请求令牌）整体移到工作线程执行，窗口线程只负责刷新进度；注入时不再出现 Windows「未响应」窗口。

### 改进

- **加载阶段提示阈值放宽**：单阶段提示从「5 秒显示阶段、10 秒显示红字」改为「15 秒显示阶段、20 秒显示红字」，避免慢机器上过早出现「耗时异常」提示（90 秒整体超时不变）。
- **透视设置项中文说明**：「颜色」开关的说明补全中文（原版皮肤穿墙、不再支持 1.17 以下着色）与英文说明同步。
- **扳机模块译名**：`Triggerbot` 中文名由「触发机器人」统一为「自动扳机」。

### 移除

- **闪现（Blink）**：回退「分散释放 / 每刻释放」的分批放包改动，恢复 4.21.56 之前的「解除时一次性发包」行为，并移除对应设置项与翻译条目。

## v4.21.56 (2026-11-19)

**新增：脚本 API 全面扩展（世界查询、屏幕绘制、键鼠/聊天/攻击/移动事件、持久化、定时器、多文件）；扩展脚本支持自定义设置项、中英双语与版本白名单；原生注入加固**

### 新增

- **脚本世界查询**：新增 `entities()`（世界内全部实体快照）、`players()`（仅玩家）、`isFriend(name)`；快照含 `name` / `type` / `x` / `y` / `z` / `distance` / `isSelf` / `isPlayer` / `isFriend` / `health`，可直接写 ESP、雷达、目标筛选类脚本。
- **脚本屏幕绘制**：新增 `onRender2D(event)` 回调与 `draw.text` / `draw.rect` / `draw.hline` / `draw.textWidth` / `draw.fontHeight` / `draw.displayWidth` / `draw.displayHeight`，颜色统一用 ARGB；绘制上下文受控，在回调外调用只记错误日志、不会崩客户端。
- **脚本事件扩展**：新增 `onKeyPress`（`event.key` / `event.down`）、`onChat`（`event.message`）、`onAttack`（`event.target`）、`onMove`（`event.x/y/z`）、`onWorldChange`；配合已有的 `onPacketSend` / `onPacketReceive`（`event.cancel()` 可取消收发）覆盖常见触发场景。
- **脚本模块操作**：`module(name)` 句柄新增 `visible`、`toggle()`、`setting(name)`、`settings()`，可直接读取/修改任意模块的任意设置项（`get()` / `set(v)`，颜色用 ARGB、快捷键用键码）。
- **脚本设置项类型**：除 toggle / number / text / mode 外新增 `setting.color`（颜色选择器）与 `setting.keybind`（单键绑定），都渲染成真实设置控件、随配置保存。
- **脚本持久化与调度**：`storage.get/set/has/remove/clear` 为每个脚本维护独立 JSON（`.vapeclient\scripts\data\<id>.json`，支持字符串、数字、布尔、对象、数组）；`after(ms, fn)` 定时器（在客户端 tick 上驱动）；`load("other.js")` 在同一作用域执行其他脚本文件（限制在 scripts 目录内、去重）。
- **脚本中英双语**：json 的 `name` / `description` 支持 `{en, zh}` 对象或 `nameZh` / `descriptionZh` 兄弟字段，模块名与配置 key 始终用英文，切换语言不丢配置。
- **脚本元数据**：新增 `defaultHidden`（默认隐藏）、`defaultEnabled`（进游戏默认开启）、`versions`（版本白名单，支持 `1.20.1`、`>=1.20.1`、`<1.21`、`!=`、`*` 或协议号）。
- **脚本错误可见化**：加载失败、运行期异常、设置项声明错误都会弹游戏内 `Script error` 通知并写 `.vapeclient\extension.log`，不再需要翻日志才发现脚本挂了。
- **脚本文档**：新增 `docs/scripting.md`，覆盖目录结构、JSON 字段、生命周期、全部 API、完整示例与限制说明。

### 改进

- **脚本热重载升级**：「重新加载脚本」改为全量重扫目录——已有脚本重新编译、**新增 json 立即注册**、**已删 json 对应模块自动禁用**（重启后从列表消失），有增删时自动刷新 GUI 分类布局；脚本内删掉或改名的设置项在重载时自动摘除，不再残留点不动的僵尸项。
- **示例脚本升级**：`example.js` 模板重写为完整 API 演示（HUD 绘制、颜色/快捷键设置项、storage 计数、定时器、各类回调），旧占位示例会自动重写。
- **扩展分类图标**：改为独立的拼图图标，不再复用「其他」分类的图标。
- **原生注入加固**：native 侧 user32 相关导入改为运行期惰性解析并加 SEH 故障过滤，避免不同系统环境下 IAT 解析导致的崩溃；手动映射装载时不再因 `GetModuleHandleExW` 失败而中断初始化。
- **接住珍珠**：瞄准速度上限从 10 放宽到 20（默认仍为 10），高灵敏度场景可更快对准。
- **填充背包** 中文译名改为「快速拿取」。

> 4.21.55 及更早版本的所有修复均保留。

## v4.21.55 (2026-11-18)

**新增：第三方 JavaScript 脚本扩展系统（「扩展」分类）；加载器自动注入与设置面板；注入握手去除命名内核对象、优先线程劫持；移除反作弊绕过与无摔落害模块**

- **扩展脚本系统**：侧边栏新增「扩展」分类。`.vapeclient\scripts` 下每个 `.json`（`name` / `id` / `description` / `main`）+ `.js` 会注册成一个独立模块，和内置模块一样出现在分类里、可开关、开关状态随配置保存。脚本由内嵌的 Rhino 解释执行（无 Java 9+ 字节码要求），支持 `onEnable` / `onDisable` / `onTick`，API 提供 `log` / `notify(title, message)` / `chat` / `module(name)` / `player`（name、坐标、朝向、生命、饥饿、onGround 等只读快照）。首次运行会生成 `Example Script`，分类里另有内置「Reload Scripts」可热重载全部脚本；脚本抛异常会写日志并自动停用该脚本。示例脚本的输出从聊天栏改为客户端通知（聊天消息可能被服务端丢弃）。
- **加载器设置面板**：主界面左缘三个小点，鼠标靠近时滑出「设置」面板，移走自动收起；面板内为「游戏启动时自动注入」开关，悬停显示说明浮窗。
- **自动注入**：加载器启动时若没有正在运行的游戏，则开始监视 Java 进程，检测到 Minecraft 窗口后自动注入（等待 1 秒、最多重试 12 次、每次间隔 3 秒）；启动时已有的 Java 进程会被快照忽略，之后新启动的游戏仍会自动注入。注入开始（进入加载页）后停止轮询，不再自动注入后续进程。诊断日志见 `.vapeclient\auto-inject.log`。
- **注入隐蔽性**：manual map 路径与产品 DLL 之间的引导信息从命名内核对象（`Local\Vape421.Bootstrap.<pid>` / `...BootstrapAck.<pid>`）改为句柄交接，正常注入不再创建任何命名对象；命名对象仅在反射加载失败回退 `LoadLibrary` 时使用。注入执行从固定 `CreateRemoteThread` 改为优先劫持目标进程已有线程执行 reflective loader（规避只 hook 远程线程创建的反作弊），劫持不可用时自动回退。新增原生测试 `Vape421BootstrapHandedHandle` 覆盖句柄交接路径。
- **扣留心跳不再导致被踢**：`InboundPingQueue` 重放 KeepAlive 时改为按「最接近的参数类型」解析 handler 方法并缓存，解析不到就不扣包（交还原版处理），只在客户端线程重放；关闭、flush、队列溢出时都会把暂存的包补发，不再静默丢弃。
- **移除模块**：反作弊绕过（Disabler）与无摔落害（NoFall）。

> 4.21.54 及更早版本的所有修复均保留。

## v4.21.54 (2026-11-16)

**改进：加载器错误提示全部中文化并可读排版；修复初始化卡在阶段 23、1.21.11 穿鞘翅自由下落误换甲**

- **加载器错误提示中文化**：native 引导失败时原先只显示英文 `Native bootstrap failed with code N`。现在给每个失败点分配了独立的错误码（2 未等到 jvm.dll、3 Java 运行时缺导出、4 注入太早拿不到 VM、5 附加游戏线程失败、6 加载器令牌握手失败、7 该进程已注入过需重启游戏、8–16 已附加但注入过程失败），错误页显示对应的中文说明，并在下方保留一行原始英文（含 `code N`）方便反馈问题时复制；未列出的错误码也显示「未识别的错误」说明。
- **加载器错误页排版**：错误信息支持自动换行，原始英文行显示在中文说明上方；中文只在标点/空格处断行，行尾不悬挂标点，不再出现文字被截断、右括号丢失。
- **初始化卡在阶段 23/30**：阶段 23 会死等 `ClientSettings.framesInitialized` 置位；界面框架构建一旦抛异常该标志永远不会置位，注入就无限等待（表现为所有版本都卡 23/30）。现在 `initializeFrames()` 用 `try/finally` 保证无论成功失败都会置位，异常只记录日志，不再阻塞注入。
- **1.21.11 Fabric 自动重锤：穿鞘翅自由下落时不再换甲**：原先的滑翔兜底把「穿鞘翅 + 空中 + 下落」都当成滑翔，导致只是往下掉也会进入卸/装鞘翅流程而不攻击。现在 1.21.11 上按原版语义（滑翔时 `fallDistance` 每 tick 重置、不累积）判断，自由下落视为未滑翔直接攻击；26.x 的 `fallDistance` 语义不同，保持原有判定，换鞘翅行为不变。
- **投掷药水**模块中文名改为「治疗」，提示文案同步更新。

> 4.21.53 及更早版本的所有修复均保留。

## v4.21.53 (2026-11-15)

**修复：Ixeris 下按绑定键打不开 GUI、1.21.11 Fabric 自动卸下/装上鞘翅、Jade（玉）提示框导致 GUI 被裁切**

- **Ixeris 等拆分线程模组下按绑定键打不开界面**：4.21.51 的线程守卫在需要把释放/抓取鼠标推迟到游戏线程时调用了 `Minecraft.execute`，而该映射只在 1.20.6 以下注册，1.20.6+ 上为 null → 空指针被事件总线吞掉，`toggle()` 走到一半中断，界面不显示但按键功能仍生效（症状即「按键有效、GUI 打不开」）。现在 `Minecraft.v(Runnable)` 在映射缺失时把任务放进待执行队列，由 `EventRender2D` 每帧在游戏线程排空；`isOnGameThread()` 改用线程名判断（1.13+ `Render thread`、1.12- `Client thread`），不再依赖事件轮询线程的 owner。
- **1.21.11 Fabric 自动卸下/装上鞘翅失效**：`isFallFlying` 在 Fabric 运行时的原版方法名是 intermediary（`method_6128`），我们的反射兜底只查 `isFallFlying`，兜底从未生效；mapped 调用也不稳定，导致「换装来回切却不装备」和「预测落点不对、卸了鞘翅也砸不到」。现在兜底依次尝试 `isFallFlying` / `method_6128` / `m_21255_`；切槽交给原版补发 C09，装备改用 `sendUseItem` 并在装备结果返回后再确认；这三项与 40 tick 预测窗口、1.5 秒换甲冷却都只在 Fabric 运行时生效，Forge/NeoForge（含 26.x）行为不变。
- **Jade（玉）方块提示框显示时打开 GUI 只剩一条搜索栏**：Jade 画完提示框后在 GL 上残留了 scissor 裁剪矩形与深度测试状态，我们打开界面时沿用该状态，面板被裁到提示框那一小块。现在 GUI 渲染入口强制复位 `GL_SCISSOR_TEST` / `GL_DEPTH_TEST` 并清空裁剪缓存。

> 4.21.52 及更早版本的所有修复均保留。

## v4.21.52 (2026-11-14)

**修复：自由视角（Freelook）三个问题、投掷药水的汤逻辑**

- **自由视角按下瞬间跳到上次视角**：激活前 `applyCameraRotation()` 已用上一次会话残留的渲染角度改写玩家朝向。现在 `applyCameraRotation()` / `applyWorldRotation()` 都要求 `active` 为真才写，激活帧先采样、后写入。
- **自由视角转动未被保存 / 第一次按下跳变**：鼠标增量基线只在函数末尾更新，激活第一帧用的是「上次光标位置 − 当前光标位置」的巨大增量。新增 `mouseBaselinePending`，激活时与关闭 GUI 后都重设基线，第一帧增量为 0。
- **自由视角恢复基准被污染**：`PlayerMouseRotationApplier.syncFreeLookRotation()` 在激活期间会把已被修改的朝向写成恢复基准。现在自由视角激活时跳过该同步。
- **投掷药水的汤**：原逻辑对所有物品只按使用键 51ms（≈3 tick），喝汤需要 ≈32 tick，导致「不喝」；`扔掉碗` 开启时又立刻按丢弃键，把整碗汤丢掉。现在汤会按住使用键并轮询槽位（25ms/次、上限 2.5s）直到汤变为碗再松手，`扔掉碗` 只在喝完后丢弃；药水保持瞬时使用。
- **投掷药水在满饱食度时不切汤**：生存模式饱食度满时无法进食，原来仍会切槽并最终丢汤。现在用反射 `canEat(false)` 判断，不能进食时跳过汤（不切槽、不按键、不丢）。

> 4.21.51 及更早版本的所有修复均保留。

## v4.21.51 (2026-11-14)

**修复：使用 Ixeris 等拆分线程的模组时，开关 GUI 后视角无法转动**

- 现象：装了 Ixeris（把 GLFW 事件轮询与渲染拆到两个线程）后，打开 Vape 界面再关闭，视角不再转动、暂停菜单按钮点不动，但左右键仍有效。
- 根因：Ixeris 下我们的窗口消息回调跑在非游戏线程，关闭界面时调用原版 `MouseHandler.grabMouse()` 触发 `RenderSystem` 线程断言（`Rendersystem called from wrong thread`）：`mouseGrabbed` 已被置为 true，但真正的 `glfwSetInputMode` 从未执行 → Minecraft 以为鼠标已抓取、实际光标仍在自由状态。
- 修复：鼠标释放/抓取统一判断当前线程，非游戏线程时通过 `Minecraft.addScheduledTask` 排到游戏线程执行，并捕获取线程断言后重试；原版（无 Ixeris）路径与行为完全不变。

> 4.21.50 及更早版本的所有修复均保留。

## v4.21.50 (2026-11-14)

**新增：反作弊绕过（Disabler）与旋转加固，修复 26.x 自动重锤鞘翅**

- **新增模块「反作弊绕过」**（其他分类，默认隐藏，右键可显示）：出站包统一管线 + 引擎预设（Grim / ACA / Themis / 全部），规则包括
  Grim 重复切槽、ACA 快速切槽补中间槽、ACA 容器关闭节流与容器顺序（先关后点）、
  Grim 旋转去重（90ms 内相同视角包丢弃）、应答节流（仅 Pong，绝不动 confirmation 事务包）、
  Themis 入站心跳扣留（默认关闭）。引擎选择可按服务器记住（`.vapeclient/anticheat-profiles.json`）。
- **旋转 GCD 量化收口**：新增 `SensitivityUtil`，静默杀戮 Kiss 旋转、自瞄 Kiss 模式、自瞄基础平滑全部走同一套
  `灵敏度 → 每像素角度 → GCD` 公式，行为与之前完全一致，便于统一维护。
- **旋转非网格抖动**：静默杀戮（Kiss 旋转）、自瞄（Kiss 模式）新增 `非网格抖动` 选项，默认 0（关闭 = 原行为），
  可在 GCD 网格上叠加随机偏移，降低 `AimModulo360` 一类校验的规整度。
- **Pong / KeepAlive 免疫延迟队列**：闪现（Blink）与假延迟（FakeLag）不再扣留 Pong / KeepAlive，
  修复服务端 `duplicatepong`、`TransactionOrder`、`skipped` 与心跳超时踢人。
- **修复 26.1.2 / 26.2 自动重锤不卸鞘翅**：26.x 上滑翔状态映射（`isElytraFlying → isFallFlying`）静默失效，改为反射兜底；
  卸鞘翅时的右键改用 `PlayerController.useItem`，装备动作真正生效。
- **修复重复注入**：native 侧加单实例互斥（同一进程重复注入会跳过并记录），并把物品语义表加载失败降级为日志，不再中断初始化。

> 4.21.49 及更早版本的所有修复均保留；本版未改动 README 的支持版本列表。

## v4.21.49 (2026-11-03)

**修复：26.2 Fabric 世界叠加物不显示、ESP 2D 出现「镜像分身」**

### 修复

- **26.1.x / 26.2 上名牌 / ESP / 指示器等世界叠加物全部不显示**：4.21.10 起为修 1.20.1 的投影问题引入了 `skipWorldFramebufferBind` 开关，26.1 起该开关为真 → 世界批次不再绑定世界渲染目标，叠加物被画到无关 framebuffer，因此完全看不到（4.21.5 无此开关、一切正常）。现在 26.1 及以上恢复绑定世界渲染目标（其余版本分支不变）。
- **ESP 2D 方框出现一份「以相机中心对称」的镜像分身**：位于相机背面（齐次坐标 `w < 0`）的实体，投影时被负的 `w` 相除，坐标翻到屏幕另一侧，看起来像复制了一份框。新增 `RenderUtil.WChecked(...)`（`w <= 0` 视为不可见），`ProjectedEntityBounds` 改用该投影：8 个角都可见才成框。1.8.9 等立即模式后端仍走原 `NativeBridge.trn` 路径，行为不变。

### 已知问题

- 1.21.10 的原版（Vanilla）与 Fabric 仍为实验性/不支持。
- 26.1.2 的「静默杀戮 - 显示目标」不显示（已知，未修）。

## v4.21.48 (2026-11-02)

**修复：1.8.9 打开物品栏时整个世界偏蓝**

### 修复

- **1.8.9 物品栏/任意界面打开时世界被染成蓝灰色**：4.21.41 为修复 1.20.1 图标黑底，在 2D/GUI 阶段引入了每帧一次的「混合状态重申」（`glEnable(GL_BLEND)` + `glBlendFunc(770, 771)`）。这段状态在 1.8.9 的立即模式后端里会泄漏给原版随后的 GUI 与世界绘制：原版画物品栏的全屏变暗层时混合状态不对，整个场景因此被染色。现在该重申只对批次后端（1.16.5 及以上）生效，1.8.9 等旧后端恢复 4.21.40 的行为；1.20.1 的黑底修复不受影响。
- 顺带说明：此前从 4.21.41 到 4.21.47 的所有版本在 1.8.9 上都有此问题，建议升级。

## v4.21.47 (2026-11-01)

**新增：Minecraft 1.21.10 原版（Vanilla）实验性支持；修复 1.21.10 原版打开 GUI 崩溃**

### 新增

- **Minecraft 1.21.10 原版（实验性）**：补齐 1.21.10 的官方映射数据 —— 修正生成器漏掉「无行号」接口方法（`HolderLookup.listElements` / `listTags` 等）的问题，`vanilla12110/joined.srg` 由 137,602 行增至 140,435 行；为 1.21.10 中搬到 `com.mojang.blaze3d.opengl` 的 `GlStateManager` 状态类（`TextureState` / `BlendState` / `BooleanState` 等）补类别名与字段映射。原版 1.21.10 仍属实验性：部分字段（天气、容器图标、物品栏贴图等）尚未映射，功能可能不完整，欢迎反馈日志。

### 修复

- **1.21.10 原版按右 Shift 打开 GUI 崩溃**：日志中为 `GlStateManager.bindTexture` / `enableBlend` 取字段时抛 `NullPointerException`（1.21.10 把这些状态类搬到了 blaze3d 包、映射缺失）。现在所有基本类型字段读写入口在映射缺失时返回零值/忽略写入，不再抛异常；并把 `GlStateManager` 状态类按 1.21.10 的实际内部类（`GlStateManager$a`…`$i`）重新挂上别名。
- **构建链签名失效**：Gradle 调用 `scripts/sign-native.ps1` 时 PowerShell 的 `Cert:` 驱动器缺失（`DriveNotFoundException`），导致「证书不存在，跳过签名」。改为用 .NET `X509Store` 直接读当前用户个人存储，本地构建恢复自动签名。

### 说明

- 代码签名与 4.21.46 相同：exe 与 DLL 使用 `CN=OpenVape` 自签名证书签名（SHA-256 摘要 + RFC3161 时间戳），使用前请先运行 `OpenVape-Cert.exe` 安装证书。

### 已知问题

- 1.21.10 原版为实验性适配，部分映射仍缺失（`rainLevel`、`INVENTORY_LOCATION`、`FACING`、`openCount`、`ITEMS` 等字段在 1.21.10 改名/搬家），相关视觉或功能可能降级。
- 1.21.10 Fabric 不在支持范围（版本识别未完成；1.20.1 Fabric 同样不支持）。
- 26.1.2 上「显示目标」仍然不显示（保持 4.21.43 行为）。

## v4.21.46 (2026-11-01)

**新增：Minecraft 1.21.10（Forge / NeoForge）支持、manual map 注入、编译时类名混淆（仅自行编译）**

### 新增

- **Minecraft 1.21.10（Forge 60.x / NeoForge）**：新增 `mappings/forge12110`（MCP methods 46,516 行、fields 42,958 行）与 `mappings/vanilla12110/joined.srg`（137,602 行，由 MCPConfig `joined.tsrg` + Mojang 官方映射生成），接入 `MappingRegistry`（`case 60`）与 `Vanilla12110Mappings`；同时修复 NeoForge 1.21.10 的多探测命中导致「无法确定版本」的问题（改为优先读运行时元数据）。**1.21.10 的原版与 Fabric 不支持**（原版映射缺口导致 Enchantment 初始化失败，Fabric 版本识别未完成）。
- **manual map 注入**：注入器不再用 `CreateRemoteThread` + `LoadLibraryW` 加载 DLL，而是把 DLL 文件写入目标进程，由内置反射加载器在目标内完成节映射、重定位、导入解析与节权限设置，最后调用入口点；DLL 因此不出现在目标进程的模块表里（`EnumProcessModules` 等枚举不到）。任一步失败会自动回退旧的 `LoadLibraryW` 路径，可用性优先。
- **编译时类名混淆（仅自行编译）**：本地构建默认把自有 `gg.vape.*` 类重命名为随机包名 / 类名（每次构建都不同），被 native 硬编码的三个类（`NativeBridge`、`ForgePayloadClassLoader`、`EventRenderWorldPassExecutorDrain`）保留原名，映射写入 `build/rename-mapping.txt` 便于反混淆崩溃日志。**Release 发布包不混淆**（CI 用 `-PnoObfuscation`），需要随机类名请按 README 自行编译。

### 说明

- 代码签名与 4.21.45 相同：exe 与 DLL 使用 `CN=OpenVape` 自签名证书签名（SHA-256 摘要 + RFC3161 时间戳），使用前请先运行 `OpenVape-Cert.exe` 安装证书。

### 已知问题

- Minecraft 1.21.10 的原版与 Fabric 不在支持范围（1.20.1 Fabric 同样不支持）。
- 26.1.2 上「显示目标」仍然不显示（保持 4.21.43 行为）。

## v4.21.45 (2026-10-31)

**新增：静默杀戮 Kiss 旋转模式、自瞄 Kiss 模式；修复后视镜空框；安装包代码签名**

> **关于 4.21.44**：该版本引入的独立「Kiss」「Zen」两个模块分类已整体撤回，只保留本条目中的模块内选项。4.21.44 从本版本起不再维护。

### 新增

- **静默杀戮 → 旋转模式 = Kiss**：移植 KissClient 的 Linear 引擎 —— 基础角速度 30°/s、误差超过 45° 时按半速逼近、速度呼吸噪声（`0.62·cos x + 0.38·cos(2.3x+0.71)` 混合）、三角分布抖动（幅度 0.15°、随距离按 `1+0.75t²` 放大、每 3–7 tick 重抽）、GCD 量化（`(灵敏度·0.6+0.2)³·8·0.15`）。新增 `Kiss speed`、`Kiss jitter` 两个参数，切到 Kiss 时显示。
- **自瞄（AimAssist）→ 模式 = Kiss**：移植 KissClient 的 AutoAim，与原有 Simple / Adaptive 并列。包含 New（弹簧 + 前馈 + 预判 + 死区，参数 `New response` / `New feedforward` / `New predict` / `New deadzone`）与 Old（平滑 + Y 轴速度预测 + EMA，参数 `Smooth` / `Pitch smooth` / `Y predict` / `Y EMA` / `Y deadzone`）两套控制器，以及 `Target mode`（默认距离）`Aim mode`、`Aim X/Y/Z`、`Range`、`Optimal range`、`FOV` 等参数；写回沿用鼠标增量通道，视角跟随正常；目标筛选、朋友过滤与「需要鼠标按下才起作用」均与 Vape 原有行为一致，可锁生物。
- **代码签名**：注入器 exe 与 Native DLL 使用自签名代码签名证书 `CN=OpenVape` 签名（SHA-256 摘要 + RFC3161 时间戳），签名顺序为「先签 DLL → 重新嵌入 → 再签 exe」。附一键安装证书工具 `OpenVape-Cert.exe`（管理员运行，写入「受信任的根证书颁发机构」与「受信任的发布者」），装好后 Windows 会显示发布者为 OpenVape 而不是「未知发布者」。私钥保存在本机证书库且不可导出，CI 无法签名，故 Release 里提供的是本地签名版本。

### 修复

- **后视镜（Rearview）预览空框**：`OnlinePlayerPreviewComponent` 只在 1.16.5 以下渲染画面，但 1.16.5 及以上界面框架仍然存在，于是显示为一个空的黑框。现在加载界面状态时对 1.16.5 及以上的 Rearview 帧直接隐藏。
- **自瞄设置层级**：模式下拉框置于设置列表最上方；切到 Kiss 时隐藏与之重复的父模块设置（距离、最大角度、水平/垂直速度、垂直瞄准、灵活增加、检测破坏方块及白名单、限制物品及列表、目标区域、父级目标模式）；Kiss 的「Mouse down」与父级「需要鼠标按下才起作用」合并为一个开关。

### 已知问题

- 26.1.2 上「显示目标」仍然不显示（保持 4.21.43 行为，本次未改动）。

## v4.21.43 (2026-10-26)

**修复：1.8.9 的 ESP 2D 框不显示；1.21.11 / 26.1.2 的药水效果图标不显示**

### 现象

1. 1.8.9 + OptiFine：ESP 选「2D」模式时，玩家周围完全没有 2D 框（其他 HUD 正常），且日志里没有任何报错。
2. 1.21.11 Fabric、26.1.2 Fabric：Potion Status 里效果名和倒计时正常，**只有图标是空的**；但打开 GUI（HUD 编辑器的示例效果）时图标又能正常显示。

### 根因

- 1.8.9：2D 框的屏幕坐标要除以「光影（OptiFine）的渲染分辨率倍率」`configRenderResMul`。装了 OptiFine 时该字段存在，但**未加载光影包时值是 `0.0`**（其它版本没有这个类，代码直接返回 1.0，所以只有 1.8.9+OptiFine 中招）⇒ 坐标算成 `Infinity` ⇒ 整块框画到屏幕外。事件总线是空 catch，所以日志一片安静。
- 1.21.11 / 26.1.2：药水图标的离屏截图（把精灵画进 18×18 帧缓冲再贴出来）在 **HUD 阶段**执行时批次绘制不生效——目标帧缓冲、精灵、UV 全部正确，但截图整张全透明（批次绘制报 `GL_INVALID_ENUM`），而同一段代码在开 GUI 后或世界渲染阶段就正常；更糟的是这张全透明贴图会被**永久缓存**，于是该效果整局都没有图标。

### 修复

- `RenderWorldLastEvent.getRenderResolutionMultiplier()`：读到 `0` / 非有限值 / 读取失败时统一按 `1.0` 处理（等价于未开光影分辨率缩放），不再拿 0 做除数；读取彻底失败只记一条日志。纯数值兜底，不影响任何版本的正常倍率。
- 药水图标：HUD 阶段不再做离屏截图，只登记「该效果需要图标」；真正的截图挪到**世界渲染阶段**（`EventRender3DCallback`）执行，每帧最多处理 4 个效果避免卡顿；截图后**读回整张 18×18 校验**，全透明视为失败并有限次重试（最多 8 次），成功才缓存复用。
- 老版本（1.8.9 / 1.12.2）的立即模式图标通道保持不变（其 `isBadEffect()` 实际映射的是 `hasStatusIcon()`，正面效果也有图标）。

## v4.21.42 (2026-10-20)

**动态模糊（MotionBlur）开关不再被"渲染失败"关掉；HUD 模块开关在切档/重载时也能恢复**

### 现象

1.21.11 上开启动态模糊 → 重启游戏变回关闭；有时运行中会自己关掉。

### 根因

- `MotionBlur` 的渲染 catch 里是 `destroyResources(); setEnabled(false);` —— 只要有一帧抛出 `Throwable`（1.21.11 上 shader / uniform / GL 状态变化都可能触发）就**永久关闭模块**；而 `setEnabled` 的状态变化会立刻 `saveAndStop()`，于是"关闭"被写进档案 ⇒ 下次启动忠实地恢复成关。**两个现象是同一个原因**（运行中自关 + 重启后变关）。
- `Profile.loadData()` 只恢复非 HUD 模块（`applyEnabledModuleStates()`），**从不恢复 HUD 开关**（`applyLegitEnabledModuleStates()`），所以切换档案 / 重载档案都会丢 HUD 模块（含 MotionBlur）的开关。

### 修复

- `MotionBlur`：渲染失败改为**只记录一条日志 + 跳过该帧**，绝不再改模块开关；GL 初始化类失败（典型如 `#version 330` 编译失败、显存不足）只记一条日志且本次启用内不再重试，但**模块保持开启、状态照常保存**；framebuffer / viewport 的改写包进 `try/finally`，失败也一定把 GL 目标还给游戏，避免一帧异常级联成整屏异常；`destroyResources` 拆出无 GL 调用的 `resetResourceHandles`，上下文丢失时安全。
- `Profile.loadData`：补上 `applyLegitEnabledModuleStates()`（与原门控同一处），启动 / 切档 / 重载都会恢复 HUD 开关。
- 跨版本通用逻辑，**没有加 1.21.11 专属分支**（加了反而会破坏 1.17–26.1 的一致行为）；26.2 的注册门控未动。

> **4.21.41 重发说明**（2026-10-17 同日重发）：并入"卡顿 / NPE 日志风暴修复"——`Reflections` 对未登记字段改为失败 memoize + 同一 id 只记一行、`ItemStack` 取名链路短路；以及每帧渲染工作量优化（Arrows 世界阶段绘制条件、GUI 冲刷重入守卫、混合状态去抖）。箱子 ESP 的临时改动已回退，仍是已知问题。

## v4.21.41 (2026-10-17)

**原版 1.20.1 渲染修复：投影矩阵映射、模糊层黑块、2D 混合状态、箭头绘制顺序、物品标签**

这一版专门修 1.20.1（原版非 Forge）上一批"世界叠加物画不出来"的老问题（此前在 README 里被记为难以修复）。根因都不在渲染数学，而在**映射签名 / GL 状态 / 绘制顺序**：

### 投影矩阵映射（1.20.1 全屏叠加物的总根因）

- `GameRenderer.getProjectionMatrix` 在 1.20.1 的真实签名是 **`(double fov)`**（`getFov(Camera,float,boolean)` 才是三参数那个），而代码按 1.16.5 的 `(Camera,float,boolean)` 登记 → 登记静默失败 → `EntityRenderer.l()` 返回空矩阵 → `updateProjectionMatrix()` 提前 return，投影**一直停留在 GUI 正交矩阵** → 所有世界叠加物（ESP 2D/3D、存储 ESP、射线、箭头）被压成屏幕左下角 1~4 像素的点。
- 修复：为 `1.17 ~ 1.20.4` 窗口补登记 `getFov` + `getProjectionMatrix(double)`，**登记失败自动回退原逻辑**；并在 `LocalPlayerRotationUtil` 加两层兜底（投影不可用 → 用 `getFov` 自建标准透视矩阵；视图矩阵全零 → 退化为单位矩阵）。
- 关联：joml `Matrix4f.get(FloatBuffer)` 的返回类型是 **`java.nio.FloatBuffer`** 而非 `Matrix4f`（同窗口登记错），导致所有 joml→`RenderMatrix4f` 读取都是零矩阵（`toMinecraftMatrix()` 因此失效）；写入侧改为 joml `set(FloatBuffer)`（原先把构造器当普通方法调用，永远失败）。

### 模糊层黑块（GUI 面板偶尔变黑）

`BlurRegionRenderer` 的捕获纹理只按首次尺寸分配，区域变大后 `glCopyTexSubImage2D` 越界、纹理保持未初始化的全黑内容，而模糊着色器 alpha 恒为 1 → 不透明黑矩形。现在**越界整帧跳过模糊**并在尺寸变化时重新分配；顺带修掉 `pushMatrix` 后不 `popMatrix` 的矩阵栈泄漏。

### 2D 阶段混合状态（箭头/图标黑底、盖住场景）

2D/HUD 阶段开始时 `GL_BLEND` 是关闭的（GL 初始值），批次绘制有自己的状态重申、**立即模式绘制（图标/贴图/字体）没有** → 贴图透明区被写成不透明黑。新增幂等 `ensureGuiBlendState()`，在 **2D/HUD 入口、ClickGUI 入口、图标绘制入口** 三处调用。

### 箭头绘制顺序（不再压在 HUD 之上）

箭头图标原先塞进 GUI 批次、帧末才冲刷，那时 HUD 已画完 → 必然压在上面。改为在**世界阶段先画并立即冲刷**（复用 ESP2D 已验证的方式），冲刷前后完整保存/还原投影与矩阵栈。

### 物品 ESP 标签

`ItemStack.isNull()` 在 1.20.1 上因显示名映射取不到而 NPE，异常从 `ItemESPGroup` 构造函数冒出 `ItemESP.onPostTick`，导致分组恒为 0、标签完全不显示。现在对空显示名做保守判定，并给分组创建/堆栈复制加 try/catch，单个物品失败不再拖垮整条链（**底框已恢复；框内文字仍缺，见"已知问题"**）。

### 已知问题

- **1.20.1 世界文字仍缺**：物品标签框内文字、NameTags 名牌、Indicators / 箭头的距离文字。文字组件构造桥（`<init>(String)`）在 1.20.1 上取不到，已改为"取不到就不画字、不抛异常"；后续将按"屏幕空间 2D 绘制"路线补齐。

> 以上改动均有版本门控：仅影响 1.17 ~ 1.20.4 相关分支，1.16.5 及更早、1.20.6+、1.21.x、26.x 走原有路径不变；`1.21.10` 的 `modelViewMatrix` 分支未改动。

## v4.21.40 (2026-10-08)

**世界叠加物投影修复（第三人称 / 自由视角）+ 全新注入默认收起分类面板 + 配置本地化与离线化**

### 第三人称与自由视角下的叠加物偏移

所有世界叠加物（ESP 2D/3D、存储 ESP、射线、名牌、物品 ESP、箭、指示器等）都遵循「`renderPos` 相对坐标 + `RenderUtil.d()` 补相机变换」这一约定，但该补偿在 **1.21.10 – 25.x** 窗口被 `p()` 的提前 `return` 跳过（那个窗口的相机旋转由投影路径提供、视图矩阵平移被清零），于是：

- **1.21.11 第三人称**：ESP 方框（2D/3D）与描边整体偏移一个"后拉距离"；
- **自由视角（Freecam）**：`FreecamModernController` 直接搬走 `ActiveRenderInfo` 的相机位置，而游戏仍是第一人称，补偿同样被跳过 → 所有世界叠加物水平偏移整段相机位移（Y 早已跟随相机，所以只有 X/Z 偏）。

修复：该窗口改为**只补第三人称/自由视角平移、不补旋转**（旋转仍由投影路径负责），一处修好所有走该约定的模块；`Tracers` / `Search` 的**射线起点**改为在缓冲后端下放到 `-偏移`（相机位置，射线重新汇聚于屏幕中心）；`ESPOutline` 不走 `d()`，改为 1.17+ 直接用相机位置作参考点；`RenderUtil.f()` 里第三人称下重复叠加的 FreeLook yaw 增量删除。

### 注入时的 Freecam 保护

新增客户端设置 **`Disable Freecam on inject`（默认开启）**：注入时若检测到 Freecam 仍处于开启状态（配置残留），自动关闭并弹出通知。客户端设置 GUI → Modules 分组内可关闭该行为。

### 全新注入默认收起分类面板

每次全新注入（本地没有配置文件、只读到别处目录/原生/云端配置）时，**不再恢复档案里保存的分类面板打开状态**：`loadFrameStates` 对 `ModuleCategoryFrame` 强制 `setVisible(false)`，并在恢复后写回"收起"状态，因此侧边栏各分类默认是白色、对应模块列不显示。已有本地配置的会话行为不变，模块开启状态不受影响。

### 配置只读写 exe 同目录

`LocalConfigStore` 只写 `<vape.directory>\.vapeclient\config.json`（该属性由 DLL 设为注入器 exe 所在目录）：

- 删除 `%APPDATA%\.vapeclient` 回退基目录；
- 删除"从 `%APPDATA%` 迁移旧配置"的复制逻辑（这正是"全新注入却读到别处配置"的来源）。

### 离线化

- **远程头像**：`RemoteImageTextureLoader.download()` 恒返回 null，不再请求 `minotar.net`，头像回退内嵌 `default_user` 占位图（`RemoteImageTextureCache` 补哨兵值避免 `ConcurrentHashMap` 拒 null）；
- **native 外网认证移除**：Loader 的浏览器登录（硬编码 `www.vape.gg` 的 `app-auth/generate`、`proceed`、`status` 轮询与 `ShellExecuteW`）整段删除，改为本地失败提示并停留在登录页；该页面在正常流程下本就不可达。保留 `httpPostJson` 与 `winhttp`（回环服务登录仍需要）；
- **死代码清理**：删除 TheAltening 授权（`LicenseInfoClient` / `LicenseStatusClient` / `LicenseInfo` / `LicenseStatus` / `LicenseManager`）、Xbox/Microsoft 登录（`MicrosoftSessionAuthenticator` / `MutableAccountCredentials` / `AccountCredentials` / `XboxLiveAuthResult` / `PermissiveX509TrustManager`）、`utils/network/HttpRequest` 及 `Vape.licenseManager` 字段；
- **离线行为明确化**：离线（无账号/本地服务不可用）时只置 `REGISTRATION_OFFLINE` 并写日志，**不再自动弹出注册界面**（手动打开账号页仍可用）；修复 `OnlineSettings` 加载失败时 `payload == null` 的二次 NPE；`isOnlineConnected()` 改为基于本地连接状态；1.8.9 的 `NoClickDelayHudModule` / `MouseDelayFix` 兼容补丁改为**无条件开启**；Reach 的安全警告改为本地条件触发。

> 本地回环后端（`127.0.0.1:8080` REST / `127.0.0.1:8091` Zeus / `FileStore` / `vape-service.json`）与 `VAPE_ONLINE_BASE_URL`、`VAPE_ZEUS_ADDRESS` 环境变量覆盖能力**保持不变**，本地配置、模块、GUI、映射注入均不受影响。

## v4.21.39 (2026-09-20)

**修复原版（非 Forge）客户端两个映射登记失败：雾 `setupFog` 参数个数 + 1.19+ 发包方法名**

### 症状

原版 1.20.1 启动弹两条「注入出错 / 错误代码 -1 19 / -1 20」，日志：

```
Mapping task 19 failed during transform: gg.vape.mapping.FogDensityEventMappingTask -> fjp
  IllegalStateException: Method mapping was not registered: id=950
Mapping task 20 failed during transform: gg.vape.mapping.NetworkPacketEventMappingTask -> sd
  IllegalStateException: Method mapping was not registered: id=760
```

客户端本身能起来（`OK initializeManagers` / `injection is active`），但 `EventFogDensity` 与 **`EventPacketSend`** 两个钩子缺失。

### 根因一：雾 `setupFog` 漏了 partialTick（4 参数 → 5 参数）

`MFogRenderer` 对 `< 1.20.6` 登记的是 4 参数版本。反编译真实 1.20.1 客户端 jar 里的 `FogRenderer`（日志中的 `fjp`），该类只有：

```
public static void a(emz, fjp$d, float, boolean, float);   // (Camera, FogMode, float, boolean, float)
```

即 **5 参数**，4 参数形态不存在 → native 永远解析不上（id 950 未登记）。
（1.21.1 同为 5 参数 `(Lffy;Lger$d;FZF)V`，所以 `>= 1.20.6` 那条分支本来就是对的。）

修复：native 路径统一按 5 参数登记；若仍未解析则回退 4 参数（照顾可能存在的旧形态，不引入回归）。

### 根因二：1.19+ 发包方法改名 `sendPacket` → `send`

`MNetworkManager` 原版分支登记的是 `sendPacket(Packet)`，但 1.20.1 的 `Connection`（`sd`）只有 `void a(uo)`，且同类 `private static <T extends sk> void a(uo<T>, sk)` 表明 `uo<T extends PacketListener>` 即 `Packet` —— 真名是 **`send(Packet)`**，没有 `sendPacket`。
分支顺序（原版判定在前）还让原版走不到下面那条已经写对名字（`send`）的 `MC_1_20_1` 分支。

修复：原版分支先登记 `send`，未解析再回退 `sendPacket`。`ForgeVersion` 没有 1.18/1.19 常量、分不出边界，用「先新名、失败回退旧名」比按版本判断更稳（与同文件对 `a` 的处理方式一致）。

### 顺带加固（同类问题不再变成弹窗）

- `FogDensityEventMappingTask`：补 `setupFogMethod == null`（1.21.10+ 本来就置 null，原代码此处会 NPE）、`hasResolutionFailed()`、`CtBehavior == null` 三道护栏。
- `NetworkPacketEventMappingTask`：给发包那一半补同样的护栏（收包那一半原本就有）。
- 说明：`JavassistMappingTask.P()` 对 `null` 是容忍的（`if (ctBehavior == null) return null`），但 `insertEventInjectionCode()` 直接解引用 `ctBehavior` —— 那里正是原先抛异常、弹窗的来源。

### 实测验证（原版 1.20.1，混淆环境，与失败时同一环境）

```
[Mapping] net send name=send resolved=true finalResolved=true
[Mapping] fog setupFog 5arg=true finalResolved=true
[Mapping] fog event injection OK / packet send injection OK
```

`Mapping task` 失败数 **2 → 0**，两个钩子恢复；`Field register failed` 计数修复前后一致（110，属映射层候选名探测的正常噪音）。

### 影响面

- 雾：原版（非 Forge）1.16.5 ≤ 版本 < 1.20.4；Forge/NeoForge 不弹窗，但此前恐怕也一直没生效（走反射解析，参数个数同样错，被 `P()` 的 null 容忍静默跳过）。
- 发包：原版 1.19–1.20.4；1.8.9–1.18.2 原本就是 `sendPacket`（现在靠回退不回归）；Forge/NeoForge、原版 ≥1.20.6 不受影响。

## v4.21.38 (2026-09-10)

**通知文案全部接入翻译 + 停用 AI 模式的启动强制关闭**

### 通知本地化（此前所有通知均不跟随语言，中文界面下中英混排）

- 收口在通知层而非逐个调用点，只用两个必经点：
  - `TextNotificationContent` 构造器 + `setText` → 覆盖**所有正文**（`NotificationManager.show`、`ReusableTextNotification.withMessage`、`SettingsSyncStatusNotification`、`OnlineFriend`、`RescueModuleUtil`）
  - `AbstractNotification` 构造器 + `setTitle` → 覆盖**所有标题**（含 `ReusableTextNotification.withTitle`）
  - 新增 `gg.vape.notification.NotificationText.localize(String)`：走 `FontSelector.W().s(...)`，命中词条即翻译、未命中原样返回，null/异常安全，且不会二次翻译（译文不会反过来再命中英文词条）。
- **64 条通知文案此前早已有中英词条，只是通知层从未调用 `s()`** —— 接上收口点后立即生效，无需新增词条。
- 补齐 18 处**拼接型**文案（`"前缀" + 变量` 拼出的整串永远匹配不上词条）：改为 `NotificationText.localize("前缀") + 变量`，英文输出逐字不变。涉及 `FriendManager`、`ClickGuiFriendsPage`、`ModManager`、`AntiBot`、`AutoAnchor`、`Mod`、`BlockIn`、`FriendRequestManager`、`ClientSettingsComponentFactory`、`OnlineAccountSettings*`、`OnlineFriend`、`OnlineConnectionManager`。
- 启动提示**反向修复**：原本硬编码中文（`加载完成` / `按 ` / ` 打开 GUI`），英文界面会显示中文；改为英文源 `Loaded` / `Press ` / `to open the GUI` 并补词条。
- 新增 6 条词条：`loaded`、`to_open_the_gui`、`error`、`ai_mode_is_not_allowed_silentaura_disabled_on_startup`、`is_in_development_use_with_caution_and_report_issues_to_support`、`velocity_lag_mode_is_now_knockbackdelay_under_network`。
- 两个坑：
  - `java.util.Properties.load` 会吃掉值的**前导空格**（尾随空格保留）。仓库里若干写成 `key= value` 的词条实际载入后不含前导空格，因此凡以空格开头的碎片一律在 Java 侧用 `" " + localize(...)` 拼接，复用既有词条并保持英文输出不变。
  - `verifyFontCoverage` 拦住全角分号 `U+FF1B`（不在 `noto.ttf` 子集内），AI 警告改用 `，` 措辞；现 1262 个翻译字符全覆盖。

### 停用 AI 模式的启动强制关闭（按需求注释保留）

- `Vape.autoDisableAiSilentAuraOnce()` 的**调用点与方法体均已注释**：启动时不再把 AI 旋转模式的 SilentAura 强制关闭，也不再弹 `AI mode is not allowed; SilentAura disabled on startup` 警告。产物内已确认该方法名与该字符串均不存在。恢复时取消两处注释即可（`SilentAura` / `NotificationType` 两个 import 为恢复而保留）。
- 附带核实：那句「AI 转头的增量参数要重启才生效」**不成立**。1.21.11 实测日志显示模型只在进程内加载一次，而 `AI 偏航乘数` / `AI 俯仰乘数` 与 `AI模型` 都是每 tick 现读——同一次会话内把乘数从 1.5 拖到 2.0，**当 tick 即生效**。真正需要重启的只有**模型文件**（`ModelManager.load()` 幂等，且只在首次调用时扫描 `~/.vape/deeplearning/models`）。该说法很可能源自已废弃的 DJL/PyTorch 时代（`DeepLearningEngine` 类注释可证）。
- 已知未改动项（保持与参考版一致）：AI 原始输出摆动较大且被乘数直接放大（实测 ×2.0 时单 tick 转角可达约 24°），手感问题本次不动。

**验证**：通知文案缺口 0、拼接点 18/18 已处理；`verifyFontCoverage` 1262 字符全覆盖；`SilentAura` 与 HEAD 逐字节一致（临时诊断已摘除）。

## v4.21.37 (2026-09-10)

**修复 1.21.11 上「按注册名找物品」整条映射链失效（参考 DLL 同样存在的上游缺陷）**

- **根因**：Mojang 在 1.21.11 把 `net.minecraft.resources.ResourceLocation` 改名为 `net.minecraft.resources.Identifier`（1.21.11 的 `joined.srg` 里 `Identifier` 出现 1482 次、`ResourceLocation` 为 0 次；`ClassNameRemapTableV61` 与 `MResourceKey` 也已按 `MC_1_21_11` 处理同一批改名）。而 `MappedClasses.zC`（`ResourceLocation` 类句柄）的门限写成了 `MC_26_1`（1.21.11 是 61，26.1 是 100），于是 1.21.11 落到 `resources/ResourceLocation` 分支 —— 这个名字既不在 className 重映射表里（表里只认 `util/ResourceLocation`），也不在 1.21.11 的 srg 里，**`zC` 解析为 null**。
- **后果**：`ResourceLocation.parse` / `getPath`、`Registry.getValue`、`TextureAtlasSprite.atlasLocation` 字段注册、`registerStaticField("GUI")` 等一起失效，所有按注册名查找物品的调用**静默返回 null**。具体表现：
  - **WindCharge**：`onEnable` 中 `findWindChargeSlot()` 返回 -1，模块在同一个 tick 内 `setEnabled(false, true)` 自我关闭 —— 表现为「绑定按键后按了没反应」。
  - **PearlCatch**、**AutoMace 的 Auto Equip / Auto Unequip Elytra**、**Indicators** 的物品图标受同一原因影响。
- **修复**：`zC` 不再按版本号猜测，改为按「实际能否解析」探测 —— `Identifier` 解析得到就用它，否则**逐字回退**到原有的 `resources/ResourceLocation` / `util/ResourceLocation` 逻辑。对 1.7.10 ~ 1.21.6 行为完全不变，同时自动覆盖 1.21.10 / 1.21.11 / 26.x，无需再维护版本门限。
- **与参考版的关系**：逐类比对确认参考 DLL 的映射层（`MRegistrySimple` / `MResourceLocation` / `MappingMethodBuilder` / `Mapping` / `ClassNameRemapTableV110` 等）与本项目**语义完全一致**（参考独有常量均为 0），因此在 1.21.11 上参考版同样失效 —— 与「参考版里 Auto Equip Elytra / AutoPearl 也失败」的 A/B 结果吻合。本修复是**修好了上游缺陷**，而不是恢复移植。
- **实机验证**（1.21.11，原版 Theseus 启动）：`zC = net.minecraft.resources.Identifier` → `Item.L("minecraft:wind_charge")` 解析成功 → `state=0 → 1 → 2 → -1` 全流程走通；注入后无新增异常与注册失败。`WindCharge` 源码在验证后已还原为与参考 DLL 语义等价（5407 = 5407，双方独有常量均为 0）。
- 注：README 未同步（按需）。

## v4.21.36 (2026-09-10)

**高版本启用 Scaffold 的 TellyBridge 模式 + TellyBridge 设置项汉化**

- **在高版本启用 `TellyBridge`**：`Scaffold` 的 Mode 下拉原本在 `>= 1.16.5`（以及正好 1.7.10）时只提供 `Legit` / `GodBridge`，`TellyBridge` 一直存在于代码里但没有被加进下拉，所以在 26.1.2 上根本选不到。现已放开（只保留 1.7.10 的排除）。
  - 可行性依据：`TellyBridgeScaffoldMode` 与已在高版本正常工作的 `GodBridge` 共用同一批 Scaffold 辅助方法；其会用到版本分支的依赖均已适配高版本（`ScaffoldEdgeSneakHelper`、`MovementInputHelper` 都有 `MC_1_16_5` / `MC_1_8_9` / `MC_1_20_6` 分支）；`Scaffold` 内对 `tellyBridgeMode` 的处理与 `godBridgeMode` 一致，无缺失分支。
  - `TellyBridge` 是**手动激活**模式：需按住「后退键 + 右键」（`Require right click` 默认开）并手动放置 `Activation Blocks`（默认 2）个方块后才会开始桥接。
  - 该模式为**可选**：只有主动在 Mode 里选中才会生效，不选则行为与之前完全一致；`TellyBridge` 追加在选项末尾，`Legit` / `GodBridge` 的配置索引不位移。
- **TellyBridge 设置项汉化**：该模式此前在高版本被隐藏，其设置项从未被翻译（5 个字符串在中英词条文件里均无条目），显示为英文。本次补齐：
  - `Require right click` → 需要按住右键；说明 → 开：同时按住右键与后退键才会持续搭桥，松开任意一个即停止 / 关：只需按住后退键即可持续搭桥，松开即停止
  - `Activation Blocks` → 激活方块数；说明 → 开始桥接前需要手动放置的方块数
  - `Y increase` → Y 轴抬升
- **术语修正**：模式名与 Mode 说明里原来误译成「望远镜搭路」的 telly，改为「Telly搭桥」。
- 注：README 未同步（按需）。

## v4.21.35 (2026-09-10)

**对照 OpenVapeCN 参考 DLL 全量比对，搬运缺失模块实现**

以 `project/Vape421Native.dll` 内嵌的 OpenVapeCN 产品 JAR 为基准（提取出 8196 条目的产品包），做了**全量指令级字节码比对**（规范化偏移/常量池/`ldc` 宽度/分支目标/`shaded` 重定位后比对）：3020 个公共类中 **2860 个语义完全相同**；并逐项比对了映射数据、资源与全部模块文案。

**搬运（参考版更完整，已替换为 OpenVapeCN 实现）**

- **AutoMace**：由 649 行简化版换成完整实现（118 个成员）——落体轨迹模拟（`simulateTrajectory`/`findImpact`/`FallSample`/`ImpactPrediction`）、Elytra 状态机（`ElytraFlightState`/`ElytraTarget`/`updateBounceReequip`）、`estimateMaceDamage`/`smashBonusDamage` 评分、`AttackCancellationAdapter` 取消体系；新增 **`combat/automace/AutoMaceRotationController`** 专用旋转控制器。**这是 1.21.11 上 AutoMace 失效的主因。**
- **KeepSprint**：换成 OpenVapeCN 实现，设置由 2 个增至 **8 个**（受击减速-正常/击退时、缓冲滥用/递减/最大缓冲、普通/击退命中时保持疾跑、仅空中生效），并正确检测「原版减速是否真的生效」；顺带修掉旧版 `Scaffold` 空指针风险。
- **WTap**：修 3 处真实缺陷——`Select hits` 在 1.21.11 走了旧版映射（改为按 `ForgeVersion` 分支）、**开 GUI 后 W 键卡在松开状态**、**模块禁用后 W 键卡住**（补 `restoreForwardKey()`/`onDisable()`）。
- **LeftClicker**：补 `stopBreakingBlock()`（停止挖方块时释放点击按钮，避免卡住持续挖）与 `onDisable()`；**保留**本仓库 26.2 窗口失焦修复（合并而非覆盖）。
- **Animations 预测模式**：换成 OpenVapeCN 实现，新增 **`Maximum hurt time` / `Include ping` / `Hold after`** 三个设置（自适应受伤间隔预测）。
- **`Entity.getHurtResistantTime()`** 补齐。

**类名/包名对齐 OpenVapeCN**

- `gg.vape.module.render.Animations` → **`gg.vape.module.combat.BlockHit`**
- `...render.animations.{AnimationsMode, SwordUseMouseGuardAnimationsMode, AnimationsBlockingState, LegacyBlockingPacketBufferedAnimationsMode, DamageResponsiveAnimationsMode}` → **`...combat.blockhit.{BlockHitMode, AutoBlockHitMode, ManualBlockHitMode, LagBlockHitMode, PredictBlockHitMode}`**
- 同步更新引用：`ModManager`（coreModules[51]）、`LeftClicker`（改同包引用）、`ItemMacroAction`、`SilentAuraClicker`。
- 模块显示名一直是 `BlockHit`（中文「格挡」），**配置键与汉化词条不受影响**。

**文案补齐**

- `ShieldBreaker` 的 `Swap delay` 补上缺失的说明文字并汉化（参考版唯一真正多出来的模块文案）。

**比对结论（核实后不搬）**

- **PearlCatch / WindCharge / AutoPearl**：与 OpenVapeCN **代码与 1.21.11 映射完全一致**（类大小相同、字符串常量一致、指令流一致；映射文件逐行一致，仅 CRLF/LF 不同）——**不是代码缺失**，搬运无从下手。
- **TellyBridge**（`TellyBridgeScaffoldMode`）与整个 `scaffold` 包：指令流完全一致，源码逐字节一致。
- **BlockHit**：本仓库早已存在（显示名即 `BlockHit`），并非缺失。
- **`TruncatedText*` / `SmoothFontRenderer`**：参考版多出的成员只是包装方法（转发到我已有的 `f/v/W/d/N`），功能等价；我这边用 `FontOption` 做翻译感知，设计不同。
- 其余 37 个「我这边更全」的类（SilentAura AI/随机瞄准、ESP2D/Search/XRay/SpawnerFinder 渲染修复、AutoTool、RightClicker、Minigames 分类、`deeplearn`、`service`、NeoForge/Fabric 映射等）为本仓库更新内容，**整体搬运会回退**，保留。
- 全部 64 条「参考版独有字符串」逐条核实后，绝大多数是我把硬编码串拆成 `FontOption.s(...)` 以便汉化的结果。
- 本地化：参考版 `english`/`chinese` 各 798 键**我全部都有**（参考版自己的中文文件尚有一批未翻译）。

## v4.21.34 (2026-09-09)

**恢复 Minigames 独立分类 / Frame**

- **Category.java**：新增 `MINIGAMES` 分类（图标 `minigames.png`），并按原版顺序加入一级分类列表（...Inventory, Minigames, Other...）。
- **ClientSettings.initializeFrames**：注册 `ModuleCategoryFrame(Category.MINIGAMES)`。
- **ClientSettingsSearchFrame**：在硬编码导航（Inventory 与 Other 之间）补上 Minigames 分类按钮。
- 把 **BedBreaker / BedPlates / MurdererFinder / PropHunt** 移入 Minigames 分类。
- 名称经 `frame.minigames` 汉化为「小游戏」；未动 Other 及其它分类。
- 注：README 未同步（按需）。

## v4.21.33 (2026-09-09)

**SilentAura 集成上游 AI 瞄准（Rotation Mode：PID / AI）+ 移植 LiquidBounce MLP 模型**

- **SilentAura 新增「瞄准模式 / Rotation Mode」**：顶部下拉，选项 **PID**（默认，原 Vape 旋转引擎）/ **AI**（LiquidBounce MLP 战斗回归模型）。
- **AI 模式**：由捆绑的 MLP 模型（`21KC11KP` / `19KC8KP`）驱动静默瞄准的 yaw/pitch 增量，含 `AI Model`、`AI Yaw/Pitch Multiplier` 设置（仅选 AI 时显示）。
- **移植 `gg.vape.deeplearn`**：`ModelManager` + `MlpModel`（纯 Java MLP 前向推理）+ `DeepLearningEngine`，并**捆绑模型权重** `liquidbounce/models/{21kc11kp,19kc8kp}.bin`。
- **`AdaptiveRotationController` 加 AI 支持**：`applyAiRotationDelta` / `clearAiRotationMode` / `aiRotationActive`；AI 模式下 `updateYaw/updatePitch` 跳过 PID（避免覆盖 AI 增量，保证收敛）。
- **带回正**：无目标/模块关闭时 `clearAiRotationMode()`，托管旋转与真实视角对齐，不残留旋转视角。
- 新增值及说明**中文汉化**（瞄准模式/AI模型/AI偏航乘数/AI俯仰乘数 + tooltip）。
- 注：上游 AI 面向 LiquidBounce 旋转体系，集成后若命中不稳定，可调 AI 乘数或改用 PID；README 未同步（按需）。

## v4.21.32 (2026-09-08)

**新增小且实用的功能（来自 OpenVape4.21 fork）+ 汉化**

- **RightClicker「Sneak Only」**：新增「仅潜行」开关——开启后**只在潜行时右击**（`player.P()`）。
- **AutoTool「Not during combat / Not during use」**：新增两开关（默认关）——**战斗中不切换**（用 `InventoryActionGuard` 检测受伤/瞄准目标）、**使用物品时不切换**（喝药/吃/格挡/拉弓，`isUsingItem()`），避免换槽中断动作。
- **SilentAura「Random aim」**：新增随机瞄准——在目标包围盒指定百分比范围内随机化瞄准点（Random size/速度、每 100–300ms 换点平滑插值），用于**防作弊**（瞄准点不固定，更难被判为锁头）。
- 新增值名/说明的**中文汉化**（`chinese.properties.txt` / `english.properties.txt`），SilentAura 随机瞄准、RightClicker 仅潜行、AutoTool 不切换均汉化。
- 未加入：SilentAura AI 模式（LiquidBounce MLP，需整套 deeplearn 子系统 + 模型权重，工程量大未验证）；通知 augustus piano 开关音（偏外观，需捆绑音效资源）。
- 跨版本门控审查通过、注入 payload 验证通过。

## v4.21.31 (2026-09-08)

**宏全面修复（命令宏/物品宏）+ 26.1 EventPreTick 注入修复 + 原生诊断文件收敛**

- **26.1 EventPreTick 注入修复**（`MinecraftTickEventMappingTask`）：26.1 的每 tick 为 `tick(Z)V`，原 `runTick()V` 回退查不到 → `EventPreTick` 从不触发。改为把 Pre/PostTick 注入必可解析的游戏主循环（`U.v`），解决命令/物品宏执行链（`MacroEventListener.onTick`）不运行的问题。
- **命令宏发送指令包**（`MEntityPlayerSP` 注册 `NetHandlerPlayClient.sendCommand`；`EntityPlayerSP` 新增 `sendCommandMessage`；`CommandMacroAction`）：`/` 开头的命令在 ≥1.20.6 走 `sendCommand`（`ServerboundChatCommandPacket`，去掉前导 `/`），真正作为指令执行而非聊天消息；<1.20.6 保持旧 `sendChatMessage`。
- **`sendChatMessage` 接收者按版本修正**（`EntityPlayerSP`）：≥1.20.6 用网络连接（`NetHandlerPlayClient`），<1.20.6 用玩家对象，避免旧版本聊天/消息发送回归。
- **物品宏匹配修复**（`ItemMacro.findHotbarSlot`）：注册名改用物品对象自身 `toString()`（避免 `item.O()` 在 26.1 因 `MItem.S` 未注册抛 NPE）；并支持完整注册名（`minecraft:snowball`）与去掉命名空间前缀的短名（`snowball`）。
- **移除注入器诊断文件**（`native/dllmain.c`）：`injector_diag()` 改为空操作，不再生成 `vape_injector_diag.txt`。
- 移除临时宏诊断日志（`EventPreTickCallback`/`MacroEventListener`/`ItemMacro` 的 debugLog）。
- 跨版本（1.7.10 / 1.8.9 / 1.12.2 / 1.14.4 / 1.16.5 / 1.20.x / 1.21.x / 26.x）门控审查通过、无回归；运行时验证 26.1.2。

## v4.21.30 (2026-09-07)

**集成上游（4.21-recovered）新功能/修复 + 此前遗留修复**

- **26.2 队伍颜色映射**（`MappedClasses.l5` 增加 `MC_26_2.d() ? TeamColor : ...`；`MScorePlayerTeam` 的 `color` 字段类型改为 `MC_26_2.d() ? Optional.class : ...`）
- **26.2 攻击按键 tick 线程门控**（`AttackKeyController` 新增 `shouldRunOnClientTick()`，在 26.2 上把 release/press/synthetic-attack 经 `PRE_TICK_EXECUTOR` 延迟到客户端 tick）
- **左键连点器窗口失焦**（`LeftClicker` 新增 `isMinecraftFocused()` = 输入分发焦点 && `Minecraft.a()`（窗口焦点），替代仅检查输入分发焦点）
- **宏按键按下触发**（`MacroEventListener` 由按键释放改为按键按下触发）
- **GUI 分类 frame 网格预排**（`ClientSettings.initializeFrames` 首开即非重叠排列）+ 26.2 通知条件 + try/finally popMatrix
- 跨版本（1.7.10 / 1.12.2 / 1.21.10 / 1.21.11 / 26.x）审查通过、无回归
- （说明：上游 Search 1.21.11 的 Fabric 专用门控不适用本仓库；本仓库既有门控已等效覆盖 1.21.11）

## v4.21.29 (2026-08-25)

**v4.21.28 基线 + 1.20.1 注入支持与卡顿修复（发布版）；其余 1.20.1 改动回退**

- 在 **v4.21.28 基线**上仅保留两项 1.20.1 修复（详见 v4.21.28 条目补注）：
  1. **1.20.1 Forge 注入支持**（`MBlock.U` 的 `BLOCK` 字段 owner 门控 `MC_1_20_6 → MC_1_20_1`）
  2. **1.20.1 关闭菜单后游戏 GUI 消失 + 卡顿**（`ClientSettings` try/finally + 图标 NPE 守卫）
- **回退了 1.20.1 的 ESP/射线/箭头/图标显示等改动**（经大量排查仍未解决，属深层映射错位）
- **README 新增「已知难以修复的问题」**：记录 1.20.1 的 ESP/射线/箭头/图标、宏、自动重锤等
  暂未解决的问题；1.20.1 作为**实验性支持**，推荐主力使用 1.21.11 / 26.x
- 跨版本（1.7.10 / 1.12.2 / 1.14.4 / 1.16.5 / 1.20.x / 1.21.10 / 1.21.11 / 26.x）审查通过、无回归

## v4.21.28 (2026-08-25)

**26.x 装备名牌旋转 + 2D 框随镜头修复**

> 补注（在 v4.21.28 基线上额外应用的 1.20.1 修复）：
> - **1.20.1 Forge 注入支持**：`MBlock.U` 的 `BLOCK` 字段 owner 门控从 `MC_1_20_6.d()` 改为 `MC_1_20_1.d()`，
>   使 1.20.1+ 把 `BLOCK` 注册到 `BuiltInRegistries`（`MappedClasses.R`）而非 `Registry` 接口（无 `BLOCK` 字段），
>   修复 `Block.t` 遍历块注册表 NPE、初始化中断（无法注入）
> - **1.20.1 关闭 Vape 菜单后游戏 GUI 消失 + 卡顿**：1.20.1 整个 2D/GUI 通道在 `GameRenderer.render` 内运行，
>   图标捕获路径的未捕获 NPE 会中断整帧渲染（GUI 消失/卡顿）。`ClientSettings.renderHudFrames` push/pop 包
>   try/finally、`renderHudOverlay` 包 try/catch + 保证 flush 仍执行；`Post117ItemIconFramebufferRenderer`
>   pre-1.20.6 分支 `renderItem.a` 包 try/catch + renderQueued 空守卫；`PotionEffectIconTexture.getSpriteTexture`
>   空图集 try/catch 返 null；`ItemIconRenderer.createRenderer` 改为总是缓存——组件错误不再从
>   `EventRender2D.create()` 泄漏到 `GameRenderer.render`（不再黑屏/消失、不再每帧 NPE 卡顿）
> 
> 其余 1.20.1 的 ESP/射线/箭头/图标显示等改动已回退，不包含在此版本。


- **26.x 装备名牌不旋转（回归）**：v4.21.27 为"防止 1.16.5/1.20.x/26.x 回归"而把两个旋转按基线条件重新应用，
  但 **26.x 的 billboard 已自带相机基线**（`RenderUtil.d()/Y()`），再叠加这两个旋转会双重旋转，导致装备图标
  不再面向相机（26.1.2 实测）。现改为**全程移除**这两个旋转（与 1.21.10/1.21.11 一致）：26.x 与
  1.21.x 的 billboard 都自带相机基线，叠加旋转都是有害的
- **26.x 2D ESP 框不随镜头/只朝一个方向**：26.x 不注入 `modelViewMatrix`，共享投影是裸的（无相机旋转），
  框的世界坐标经 `RenderUtil.W` 投影后停在固定方向。现按 ESP3D/ItemESP/名牌的做法，在 `onRender3D` 的
  bounds 循环外加 `RenderUtil.d()/Y()`（26.x 通过 `RenderUtil.p→f` 把相机偏航/俯仰注入模型矩阵，使
  `W()` = 投影×相机×点 随镜头转动）；1.21.10-25.x 的 `RenderUtil.p()` 是 no-op，不影响 1.21.11
- 该修复仅动 `ESP2D.java`，不触碰共享 `updateProjectionMatrix`（避免影响 26.x 上正常工作的名牌/ESP/射线）
- 若遇崩溃请反馈日志

## v4.21.27 (2026-08-25)

**1.21.11 药水图标 / 2D 框 / 名牌 / 中文字体 全面修复**

- **药水图标空圆环 + 卡顿（~7.7 FPS）+ 文字截断**：
  - 空圆环根因：`capture` 只调了 `OpenGlBackendHolder.backend.translate/scale`（批处理着色器根本不读它，无效），
    精灵在调用方全窗口 GUI/WORLD 投影下缩成细条。现改为在 capture 内**设 icon-space 正交投影**
    （`ortho(0,18,18,0)`）+ 单位 view + 新建 matrixStack，精灵画在 `(0,0,18,18)`，正确填满 18×18 帧缓冲。
  - 卡顿根因：capture 失败 → 每帧重采集+日志；`renderQueued` 空 framebuffer 每帧 NPE。已加
    `createRenderer` 总是缓存 + `renderQueued`/`render` 空守卫。
  - 截断根因：capture 污染共享 `projectionMatrix/viewMatrix/matrixStack`。已加保存/恢复 + icon-space 正交隔离，
    修复合法模式设置页集体偏移与药水文字截断。
- **2D ESP 框压在游戏 GUI 之上**：根因是 box 经 `fillRect` 延迟进 `guiBatches`，只有帧尾
  `EventPostRenderTick` 才 flush（在 HUD 之后）→ 恒盖 HUD。现把 box 绘制+flush 移到世界阶段
  `onRender3D`（先于原版 HUD），用手动 GUI 正交投影 + `flushGuiBatches(0.0f,false)`，并把投影/矩阵恢复，
  保住 `modelViewMatrix`（顺带修复名牌集体偏移），box 沉到 HUD 之下。
- **名牌装备图标不正视镜头**：移除两次多余旋转，让图标继承外层 billboard 变换正视镜头（1.21.10/1.21.11）；
  并在 1.16.5/1.20.x/26.x 按基线 `RenderUtil.f` 生效条件重新应用其逆旋转，避免这些版本回归。
- **中文字形缺失（"迅捷"只显"捷"、物品/生物名空白）**：字体图集原只加载 `chinese.properties.txt`
  （约 1053 个 CJK）+ ASCII，游戏中文文本大量字形缺失回退成空格。现解码 GBK（GB2312 超集）双字节区，
  把全部 CJK 表意字（约 6763 字）加入图集，覆盖所有游戏简体中文文本。
- **跨版本/跨模块回归审查**：经子代理逐版本（1.16.5/1.20.x/1.21.10/1.21.11/26.x）与跨模块审查确认
  无受支持版本回归；对 `dispose()` 空 framebuffer、pre-1.17 box 消失等边界加了防御。
- 若遇崩溃请反馈日志

## v4.21.26 (2026-08-25)

**彩色循环（Rainbow）颜色修复 —— 不再依赖打开颜色设置页**

- **根因**：rainbow 颜色的 hue 推进方法 `ColorValue.advanceRainbowHue()` 之前只被颜色设置页的
  "颜色通道滑块"组件调用（`ColorChannelSliderComponent.u()`）。所以重启注入后，没有任何驱动推进 hue，
  方块彩色边框等 rainbow 颜色停在保存的静态值、不循环；只有打开颜色设置页才开始循环（且此时滑块每帧
  无节流推进，与读色推进叠加导致速度翻倍）
- **修复**：让 rainbow 颜色的 hue 由**模块实际读色时推进** —— 在 `ColorValue.getMutableColor()` 里，
  当彩虹启用时按时间节流（≥50ms 步进一次）调用 `advanceRainbowHue()`。这样任何 rainbow 颜色（方块
  彩色边框、射线、ESP 等）在渲染读色时持续循环，不再依赖打开颜色设置页
- **速度稳定统一**：同时移除颜色设置页滑块组件里的无节流推进，消除"打开设置页后循环变快"的双源叠加。
  现在只有一个推进源（约 20 步/秒），设置页开合速度一致，HUE 滑条随循环实时滑动，其余通道滑条不动
- **安全性**：经审查无递归、无持久化风暴、不破坏 GUI 主题色（`getAccentColor` 用独立 rainbowHue 机制）、
  不污染配置序列化；是通用修复，一并解决所有带 rainbow 颜色选项的模块
- 若遇崩溃请反馈日志

## v4.21.25 (2026-08-24)

**1.21.11 / 26.1.2 名牌、射线与 ESP 世界投影修复**

- **1.21.11 名牌与射线对齐修复**：世界批次渲染让射线起点相对准星、名牌文字相对背景框在非 -Z 方向偏移，
  根因是 `drawInBatch` 走 MC 原版 `RenderSystem` 投影/模型视图，缺失这批画面的 `viewRotation`。现将 1.21.10+
  的世界文字改走 Vape 世界批次字形路径（与背景框共用 `u_Projection/u_View/u_Model`），文字与背景对齐；同时
  删除名牌 billboard 多余的 `RenderUtil.f` 前置旋转（其 `+180` 恰好抵消了相机依赖），并让 `updateProjectionMatrix`
  在 1.21.10-25.x 使用纯旋转 `viewRotation`
- **26.1.2 名牌翻滚修复（重要）**：26.x 的世界批次投影内嵌相机旋转（`P = Proj * R_cam`），面向相机必须由
  模型矩阵提供。名牌 billboard 此前用 `pushMatrix()`（纯 identity 基底）构建，缺失相机旋转基线 → 名牌绕
  偏离头部的中心翻滚。改为 `RenderUtil.d()/Y()`（与 ItemESP 一致），26.x 注入相机基线后名牌正确面向相机、
  不再翻滚；1.21.10-25.x 的 `RenderUtil.p()` 为 no-op，行为不变
- **26.1.2 ESP/射线投影回归修复**：26.x 不重注入 `modelViewMatrix`（恢复 `!MC_26_1.d()` 门控），ESP/射线
  恢复 identity 投影下的正常渲染
- **发布附件版本化**：`release.yml` 的 `files` 改用通配符匹配带版本号的产物（`Vape-v4.21.25.exe`），附件名
  随版本号变化，避免每次发布手动维护文件名
- 若遇崩溃请反馈日志

## v4.21.24 (2026-08-24)

**26.x 药水图标/zC 修复 + 版本化附件命名**

- **26.x 药水图标 / GUI 页不显示修复**：根因是 26.x 把 `ResourceLocation` 改名为
  `net.minecraft.resources.Identifier`。此前 `MappedClasses.zC` 用 `resources/ResourceLocation`，在 26.x
  无对应 `Identifier` 重映射而解析为 null，导致 `TextureAtlasSprite.atlasLocation` 字段（型 Identifier）
  注册失败 → `getAtlasLocation` NPE → 药水效果图标 / 用到它的 GUI 页不渲染。现按版本用正确源名：
  **26.x 用 `net.minecraft.resources.Identifier`**，1.14.4-25.x 用 `resources/ResourceLocation`，<1.13 用
  `util/ResourceLocation`。顺带修复 60+ 处使用 zC 的映射在现代版本的解析
- **药水图标坐标回退**：`MTextureAtlasSprite.getTextureCoordinates` 在 `u0/u1/v0/v1` 字段为 null 时回退到
  `getU0()/getU1()/getV0()/getV1()` 方法，全部失败用默认 UV，避免 NPE
- **版本化附件命名**：构建产物 exe 现在带完整版本号（如 `Vape-v4.21.24.exe`），DLL 仍为
  `Vape-v4.21Native.dll`（injector 依赖其名，保持不变）
- 若遇崩溃请反馈日志

## v4.21.23 (2026-08-24)

**ItemESP 26.x 文字对齐 + ResourceLocation 现代版解析修复**

- **ItemESP 26.1.2 名字标签文字对齐修复**：世界空间标注的物品名文字此前相对背景框偏移（box 走世界投影
  shader 批量、文字走 MC 字体回调，投影不一致）。改为用 Vape 平滑字体（`StbSmoothFontRenderer`）经
  `BufferedRenderPrimitives.queueWorldBatch` 渲染——与背景框共用同一世界投影，文字与背景对齐；功能与
  其他版本不受影响
- **ResourceLocation 现代版解析修复**：`MappedClasses.zC`（ResourceLocation 类）此前写死旧源名
  `net/minecraft/util/ResourceLocation`，在现代版本（1.20.1 起 mojmap）上是
  `net/minecraft/resources/ResourceLocation`，导致 zC 解析为 null，进而在
  `registerStaticField("GUI")` 等处触发 `owner=null` NPE（破坏物品图标/GUI 渲染）。现按版本使用正确源名。
  顺带修复 60+ 处使用 zC 的映射（getTextureLocation/getSprite/getLocationSkin 等）在现代版本的可能为 null
- **已知外观问题**：1.21.11 的 Tracers 射线中心相对准星有偏移动（仅外观、功能正常，见 README 兼容性表）；
  26.1.2 的 ItemESP 文字偏移已修复，不再记录
- 若遇崩溃请反馈日志

## v4.21.22 (2026-08-23)

**1.16.5 实验性支持 + NeoForge 1.21.11 注入修复 + 兼容性调整**

- **新增 1.16.5 原版支持（实验性）**：
  - 新增 `Vanilla1165Mappings` 独立映射集（1.16.5 专用 Mojang 混淆命名，Minecraft=djz）与重新生成的
    `vanilla1165/joined.srg`（CL/FD/MD 全量，含无前缀方法行）；探测锚点 djz/C/F/dwt/dzm/dzj/brx → 映射版本 36
  - 补齐 1.16.5 缺失映射：`MStatusEffect` 无条件注册（修复 PotionRegistry 初始化 NPE）；`MGlStateManager._blendFunc`
    在两个分支注册（修复 HUD 渲染 NPE）；`MMatrix4f.store(FloatBuffer)`；`MMinecraft.gameSettings` 字段
  - 修复 1.16.5 GUI 缩放异常（物品栏/准星缩到左上角）：`GuiRenderPrimitives.d()` 判定扩展到 1.16.5（与 1.17+
    同为 LWJGL3 着色器管线，不走固定管线 glOrtho 路径）
  - ⚠️ 实验性：部分映射、渲染和模块功能可能无法正常工作（详见 README 兼容性表）
- **NeoForge 1.21.11 注入修复（重要）**：
  - 根因：NeoForge 1.21.11 运行时加载官方可读名的 patched jar（`net.minecraft.client.Minecraft` / `instance` /
    `getInstance`），同时"已认领"的混淆 jar 仍对 AppClassLoader 可见；此前类解析先试混淆名 `gfj`，命中静态单例
    为 null 的错误拷贝 → `Minecraft.getInstance()` 返回 null、渲染钩子不触发、注入卡在帧等待
  - 修复：`VanillaSrgMappings.resolveClass` 改为先试规范名（SRG/mojmap）再试混淆名——NeoForge 直接命中游戏
    真类；原版混淆运行时规范名不存在自动回退，行为不变
  - 注入时机：等待渲染/客户端线程出现（游戏主循环就绪）后再初始化，避免 ModLauncher 早期注入时类加载器与
    类身份不稳定
  - `EnchantmentUtil` 注册表引导容错：NeoForge 启动早期 "Not bootstrapped" 时返回空结果并不缓存，待引导完成
    后重试，避免类初始化被异常污染
  - `Minecraft.i()` 不再缓存 null 的 getInstance 结果
- **1.20.1 / 1.21.1 Fabric 明确不支持**：Fabric Knot 类加载隔离 + 双份 slf4j 冲突为环境级问题，注入时直接
  中止并提示，避免半可用状态误导（兼容表标注 -）
- **退出修复**：VapeService 的 Netty 事件循环线程改为守护线程（命名线程工厂），不再阻塞游戏进程退出
- **错误可见性**：`EventRenderWorldPassExecutorDrain.fire()` 不再吞掉 TBE 任务异常，改用 `Vape.logThrowable`
  记录（帧初始化失败等会写入日志，便于定位注入挂起）

## v4.21.21 (2026-08-23)

**动态模糊全版本支持 + 26.2 修复 + 跨版本稳定性**

- **动态模糊（MotionBlur）改为 HUD 模块**：从「其他」分类移到 HUD 模块区（Game 分组，与方块彩色边框同区域），名称/设置不变；注册保留版本约束（1.17+ 且 <26.2）
- **动态模糊全版本支持**：
  - 新增 `EventFramePresent` 帧呈现事件，注入到 `RenderTarget.blitToScreen()` 出口（画面已 blit 到屏幕 framebuffer 0、swap 前）——1.20.1 / 1.21.1 / 1.21.11 / 26.1 的 Vanilla、Forge、NeoForge 运行时均可用
  - 1.20.1 / 1.21.0-1.21.3 的 `blitToScreen(int,int)` 与 1.21.4+ 的无参 `blitToScreen()` 按版本分别注册；Forge 用 mojmap 类名解析，Vanilla 混淆运行时用 srg 映射
  - 修复 26.1 上启用即黑屏：26.1.2 用 sampler 对象管理采样，解绑 sampler + 生成 mipmap 后纹理可正常采样
  - 修复启用后游戏 GUI 字体变彩色乱码：所有 GL 状态修改（纹理绑定、active 单元、sampler、framebuffer）走游戏 `GlStateManager` 路径，同步其缓存，避免后续渲染采样错乱
  - **模糊强度 ×2**（上限 0.95 防过曝）
- **26.2 修复（Vulkan 后端）**：26.2 首次引入 Vulkan 图形后端，Vape 基于 OpenGL，需将图形 API 切换为 OpenGL（或 `options.txt` 中 `preferredGraphicsBackend:"opengl"`）；保留 GL 就绪检测并在未就绪时提示
- **移除注入超时降级**：不再虚假报告"注入完成"，GL 未就绪时注入保持"进行中"
- **版本探测增强**：Fabric 1.21.11 探测增加 `GpuBuffer`/`CommandEncoder` 独有锚点，避免旧版 Fabric（如 1.20.1-Fabric）误判导致"Unable to determine Minecraft/Forge version"
- **1.20.1 Forge 注入修复**：`RenderTarget` 类解析在 Forge（mojmap 类名）与 Vanilla（srg 混淆）间正确切换
- ⚠️ **已知限制**：1.20.1-Fabric 的 Knot ClassLoader 存在 SLF4J 服务冲突，无法注入（兼容表标注不支持）；26.2 渲染管线无帧末钩子，动态模糊不支持

## v4.21.20 (2026-08-22)

**新增"动态模糊"模块（开发中）与渲染性能修复**

- **新增模块：动态模糊（MotionBlur，其他分类）**：帧混合后处理，开启后根据视角移动产生残影拖尾效果；可调模糊强度、速度自适应、柔和模糊、帧率调制、灰度拖影、菜单/游戏菜单中是否生效
  - ⚠️ **开发中**：目前仅在 1.17+（含 1.20.1/1.21.x/26.1）注册；26.2 的渲染管线无帧末钩子暂不支持；在部分版本上开启后可能出现黑屏或显示异常，请谨慎使用并及时反馈日志
- **性能修复（重要）**：移除渲染线程每帧高频调试日志（`ThreadBoundExecutor` 的 runPending/execute、世界渲染事件排空等），此前每次渲染帧都会触发一次同步磁盘日志写入（打开/关闭文件），导致"游戏显示 100+ FPS 但肉眼只有约 30 FPS"，偶发掉到 1 帧；现在帧率应与实际显示一致
- 修复 1.20.1 / 1.21.1 / 1.21.11 注入后的卡顿问题（同上）

## v4.21.19 (2026-08-22)

**26.1 / 26.2 渲染适配修复与版本兼容性核查**

- **26.1.2**：修复 `GameRenderer.render` 映射——26.1 保持 `render(DeltaTracker, boolean)`（此前误注册 `render(float,long,boolean)` 导致阶段 23 渲染钩子失败）
- **26.2**：修复 `GameRenderer.update(DeltaTracker)` 映射（26.2 将 `render` 改名为 `update`）；修复 GUI 不显示——ClickGUI/HUD 改为在 `GuiRenderer.render()` 前后注入（HUD 在游戏 HUD 之下、ClickGUI 在游戏 HUD 之上），每帧一次，绘制到实际参与合成的渲染目标；不再依赖 `RenderBuffers.drawFromBuffers`（每帧数百次调用的低层命令点，会造成闪烁/叠层/贴图污染）
- **1.21.4-1.21.11**：修正 `GameRenderer.render` 签名——1.21.0+ 全部为 `render(DeltaTracker, boolean)`（此前 1.21.4+ 误用 `render(float,long,boolean)`，可能导致映射注册失败/阶段 23 卡死）
- **跨版本回归修复**：恢复非 26.2 版本的游戏内通知渲染（26.2 的通知在 GUI pass 后绘制以避免字体方块）；26.2 消除 HUD 双重绘制；`flushGuiBatches` 不再改写世界渲染的 framebuffer 绑定状态；字体未就绪时的跳过逻辑仅限 26.x
- **已知限制（实验性适配，可能存在问题）**：
  - 26.2 注入后首条通知（"按右Shift打开GUI"）文字可能显示为方块，打开 ClickGUI 后字体正常——26.x 的 Minecraft 字体桥（FontSet）在 GUI 渲染前未完全就绪
  - 26.x 的 GUI/HUD 层级与官方客户端存在差异（HUD 模块在游戏 HUD 之下，ClickGUI 覆盖游戏 HUD）
  - 1.20.1 / 1.21.1 仍为实验性：部分 HUD 覆盖层定位可能异常、平滑字体初始化失败时回退 legacy 字体
  - 若遇崩溃请反馈日志

## v4.21.18 (2026-08-21)

**1.20.1 / 1.21.1 实验性适配补强（修复剩余映射任务）**

- **1.20.1 Forge**：修复剩余 2 个映射任务通知（鼠标点击方法映射 id=521、实体加入事件 id=659）——`Minecraft.startAttack()` 1.19.3+ 返回 `boolean`（方法映射按正确描述符注册；鼠标点击事件因 boolean 返回方法无法安全注入而跳过，对应功能不受影响）；`ClientLevel.addEntity(int, Entity)` 名称（替代 1.16 的 `addEntityImpl`）
- **原版 1.21.1**：修复 3 个映射任务通知（`MinecraftTickEventMappingTask`、`WorldEntityJoinEventMappingTask`、`EntityRenderPreEventMappingTask`）——
  - V50/V51 表未带参数的方法在混淆名翻译时使用调用方参数描述符（`runTick` 按 `(Z)` 而非 `()` 查询）
  - 1.21.0+ `ClientLevel.addEntity(Entity)` 为单参数（1.20.x 为 `addEntity(int, Entity)`），按版本注册正确签名
  - 1.21.0-1.21.3 的 9 参数 `render` 属于 `EntityRenderDispatcher`（此前注册在 `EntityRenderer` 上导致失败）
- 验证：1.20.1 Forge 与 1.21.1 原版启动日志均无映射任务失败，`OK initializeManagers` + `injection is active`，渲染钩子正常触发
- **已知限制（实验性适配，可能存在问题）**：1.20.1 / 1.21.1 仍为实验性适配，可能存在以下问题：
  - 部分 HUD 覆盖层（如生命值覆盖层）定位可能异常（渲染位置偏移，如出现在右下角）
  - 平滑字体初始化失败时回退 legacy 字体渲染，偶发 GUI 边缘黑边
  - 部分映射任务（鼠标点击事件等）按设计跳过注入，对应功能不可用
  - 若遇崩溃请反馈日志

## v4.21.17 (2026-08-21)

**新增 1.20.1 与 1.21.1 实验性适配**

- 新增 **1.20.1** 与 **1.21.1** 的 Vanilla / Forge / NeoForge 运行时适配（实验性）：版本检测、映射加载、注入、GUI、HUD 与大部分模块可正常工作
- 1.21.1：修复原版（混淆名）运行时成员名翻译（obfmembers 映射按混淆 owner + 混淆参数描述符生成，V50/V51 表未覆盖成员回退 ObfMap）、NeoForge 1.21.1 渲染钩子（`render(DeltaTracker, boolean)`）、`GameRenderer` 9 参数实体渲染注入
- 1.20.1 Forge（mojmap 类名 + SRG 成员名）：修复启动阶段 23 死锁（`GameRenderer.render(float,long,boolean)` 方法名）、Item `getId`/`byId`、ITEM 注册表迁移到 `BuiltInRegistries`、`OptionInstance` 包裹的设置项（gamma/guiScale/mouseSensitivity/fov 等）读写、字体 `drawInBatch`（Matrix4f/MultiBufferSource/DisplayMode）适配、`GlStateManager$BooleanState` 字段 SRG 名
- 版本检测修正：26.1.2/26.2 不再被 NeoForge 1.20.1/1.21.1 探针误判（`matching=2` → 注入中断）
- **已知限制**：1.20.1 / 1.21.1 上部分映射任务（鼠标点击事件、实体加入事件、3D 渲染事件、网络包事件、计分板渲染）可能提示「注入出错」，仅影响对应功能；若遇崩溃请反馈日志

**配置持久化**

- 修复选中配置档（profile）重启后未恢复：内置 profile（Classic/Modern PVP）无 online id，改为持久化稳定 local id，重启后按 local id 恢复选中

## v4.21.16 (2026-08-20)

**配置保存修复（1.7.10 / 1.8.9 / 1.12.2 / 1.16.5 等老版本）**

- 修复老版本（1.8.9/1.12.2 等）配置无法保存、第二次注入设置重置：`LocalConfigStore` 用了 Gson 2.8.6+ 才有的 `JsonParser.parseReader`，而 1.7.10/1.8.9（Gson 2.2.4）、1.12.2（2.8.0）、1.16.5（2.8.5）自带的 Gson 均无此方法 → 每次读配置都抛 `NoSuchMethodError`，配置读不出也存不回。改为全版本兼容的 `new JsonParser().parse(...)`
- 同类问题一并修复：`JsonParser.parseString`（LegacyHttpServer）、`JsonPrimitive.isNumber`（ConfigJsonUtils）、`JsonElement.deepCopy`（FileStore/LegacyHttpServer，改为自实现递归深拷贝），覆盖所有旧 Gson 环境
- 修复离线/全新环境下配置无法保存：`SyncThread.loadConfig` 对 `accountInfo` 为 null（本地服务连不上）做保护并走 standalone 配置加载；无存储 profiles 时创建内置默认 profile，保证至少有一个 profile 可持久化模块设置

**加载提示**

- 原生加载超时 / 阶段加载异常长的提示末尾增加"注：26+版本请在打开世界后注入"（现代版本建议进入世界后再注入，避免初始化阶段等待游戏世界导致卡顿/超时）

**Badlion 1.8.9 键盘队列与模块协作**

- 恢复 Badlion 1.8.9 键盘事件队列接线（clicker 线程经队列投递按键事件，不再直接改键位状态），ClickerWorker/KeyBindingHelper/Badlion189InputQueueMappingTask 恢复
- ShieldBreaker 恢复对 HitSwap/AutoMace 合成攻击的排除，新增 Double click、Limit to items、Allowed Items 选项（含汉化）与 `hasAxeInHotbar()`
- Triggerbot / SilentAura 恢复盾检豁免与重锤冷却跳过；SilentAura 恢复 Shield check 选项（含汉化）
- HitSwap 恢复排除 ShieldBreaker 与 AutoMace 进行中的合成攻击

**其他修复**

- 中文长文本换行丢末字：`WrappedTextComponent` 拆词时 `substring` 结束索引丢最后一个字符（"建议避免使用"→"建议避免使"），改为保留末字并加边界保护
- ArmorStatus HUD 空指针保护（player/container/slot 三重兜底）
- 解压文件改名：产品 JAR → `Vape-v4.21-product-<pid>.jar`、目录 → `Vape-v4.21Recovery`
- 清理机制修复：`.vapeclient\Vape-v4.21Recovery` 每次注入自动清空旧文件（递归删除 + 解压前 sweep），不再随注入次数堆积 DLL/JAR
- 同进程（PID）重复注入时，若 DLL 被先前会话占用，自动复用已有文件
- 构建增量检测修复：native 源码递归跟踪 `**/*.cpp`，子目录改动不再误判 UP-TO-DATE

## v4.21.15 (2026-08-20)

**外部 DLL 优先 + 双文件发布**

- exe 同目录存在 `Vape-v4.21Native.dll` 时，优先直接使用外部 DLL，不再解压内嵌副本（GUI 与 `-nogui` 两种模式均支持；便于单独替换/更新原生库，无需重发整个 exe）
- 外部 DLL 不存在时自动回退：解压内嵌 DLL 到 `<exe>\.vapeclient\Vape421Recovery\`（原有行为不变，仍不写 `%TEMP%`）
- 自动构建产物与 GitHub Release 现在同时附带 `Vape-v4.21.exe` 和 `Vape-v4.21Native.dll`（双文件发布）

## v4.21.14 (2026-08-20)

**生命值 HUD 修复**

- 修复生命值在所有现代版本（1.21.11 / 26.1.2 等）完全不显示：根因是 `ActiveModuleStackFrame` 用 Minecraft 原生 `FontRenderer.drawStringWithShadow`，而 1.20.6+ 该旧签名不存在（基于 GuiGraphics）→ 静默不绘制。改为统一使用 Vape 自绘字体（SmoothFontRenderer），与 Keystrokes 等正常 HUD 帧一致
- 生命值居中坐标对齐其他 HUD 帧的实际坐标系（`窗口/(2×缩放)`），字号调大至 1.5 倍更清晰

**寻找方块（Search）修复**

- 修复现代版本搜不到方块：`ClientChunkProvider.chunkListing` 字段在现代 `ClientChunkCache` 不存在，改为按玩家周围区块坐标扫描；`Block.t` 现代版增加物品注册表 fallback
- 现代版扫描改由 SearchProcessor 单路径负责（避免双扫描并发清空结果）
- 翻译：寻找矿物 → **寻找方块**（Search 为通用方块搜索器，可搜任意方块）

**翻译与界面**

- 输入框不再自动翻译用户输入（输入 Diamond 不再变钻石，仅 placeholder 翻译）
- 天神搭路 → 神桥（godbridge）

**渲染修复**

- 补交 3D 渲染修复（26.1.2/1.21.10 事件钩子矩阵、实例化渲染器矩阵、视口/FBO 状态），修正矿物边框错位

## v4.21.13 (2026-08-20)

**1.7.10 兼容性修复（SilentAura / XRay）**

- SilentAura（1.7.10）：攻击直接锁定目标实体（`PlayerControllerMP.attackEntity`），不再依赖准星 rayTrace——"右键打准星所指而非目标"修复
- SilentAura（1.7.10）：移除发包视角改写——此前改写服务器视角导致服务器频繁发 S08 位置/视角同步包，把本地视角拉向目标、移动被拉回，并触发实体 tick NPE 崩溃
- SilentAura（1.7.10）：攻击时显式 `swingItem()` 播放本地挥动动画并广播挥动包（其他玩家可见），本地视角完全不转动（全静默）
- SilentAura（1.7.10）：隐藏无用的"瞄准速度"设置（该版本不发包旋转，设置不生效；1.12.2+ 仍可用）
- XRay（1.7.10）：修复开启闪退（Tessellator isDrawing 字段缺失保护）、非目标方块完全隐藏（稳定跨 chunk 重建）、矿洞模式（六方向相邻判断暴露矿块）、矿洞模式切换即刷新、隐藏无效透明度滑块
- 翻译：比较器→计数器、后视镜 Level view→平视、生物名（牛/猪/狗/熊/虎等）字库全覆盖、TargetInfo tooltip 补译、按键绑定/徽章文案修复

## v4.21.12 (2026-08-19)

**通知文案翻译修复**

- 修复自救/搭梯失败通知（"Server rejected block placement!" 等）仍显示英文：根因是通知文本经 WrappedTextComponent 按空格拆行后再做整句翻译匹配，拆行后的碎片永远匹配不到完整句子键
- `WrappedTextComponent.getWrappedLines()` 改为在拆行前先对完整文本翻译一次，未知文本（玩家名/动态消息）原样返回不受影响
- 顺带补译 server_rejected_block_placement 键（服务器拒绝了方块放置！），并核查全部救援失败通知（Clutch Failed / AutoLadder Failed / Server teleported you! / No ladder available! / No support block available! / Could not find a valid laddering solution!）均已有翻译

## v4.21.11 (2026-08-19)

**翻译与界面完善**

- 修复按键绑定文案仍显示英文：`Properties` 键不允许空格，改用下划线键（`UI_PRESS_A_KEY_TO_BIND` 等），JVM 级验证全部按键提示（按任意键绑定 / 绑定已移除 / 已绑定 / 必须先绑定 / 通过按键使用 / 设置按键 / 输入物品名称 / 正在编辑收藏）映射正确
- 补译界面徽章与占位文案：New!→新！、UNSAFE→不安全、INDEV→开发中、Beta/BETA→测试版、Type message...→输入消息...、User is offline→用户已离线、Click to remove bind→点击移除绑定（补全全大写 BETA 键）
- 术语统一：锚点→重生锚、救场→自救、上帝视角→自由视角（Freecam）、围堵→围墙（BlockIn）、变速齿轮→变速（Timer）、距离→攻击距离（Reach）、自由视角→自由旋转视角（Freelook）
- 部分翻译中文化：Combo→连击、Kite→风筝、overlay→覆盖层、nametags→名称标签、Bot→机器人、Post→后置；CPS / GUI / FPS / ESP / WTap / 甩枪 保留原文（社区通用）
- 修复中文字体过细：noto.ttf 重建时固定字重为 SemiBold(600)（NotoSansSC-VF 默认 Thin(100) 导致文字发虚），新增 `tools/rebuild_noto.py` 一键重建脚本
- 修复退出世界闪退：`CoordinatesHudFrame.getBiomeName` 空世界保护（退出世界后 HUD 坐标框多渲染一帧导致 NPE）

## v4.21.10 (2026-08-18)

**文件落盘收拢（不再写 %TEMP%）**

- 所有运行产物全部收进 exe 旁隐藏的 `.vapeclient` 目录，不再向 `%TEMP%` 写入任何文件：
  - 内嵌 DLL / 产品 JAR 解压到 `<exe>\.vapeclient\Vape421Recovery\`（原 `%TEMP%\Vape421Recovery\`）
  - 注入目录不再经 `%TEMP%\injector_dir.txt` 传递：DLL 从自身模块路径（固定位于 `.vapeclient\Vape421Recovery`）推断 exe 目录，彻底废弃跨进程 TEMP 标记
  - 注入诊断改为写到 DLL 模块目录（`.vapeclient\Vape421Recovery\vape_injector_diag.txt`），不再写 `%TEMP%\vape_injector_diag.txt`
  - Java 侧映射失败转储改到 `.vapeclient\Vape421Recovery\`（原 `java.io.tmpdir`）
  - 在线纹理缓存从 `~/vapeTextures` 移入 `.vapeclient\vapeTextures`
  - 服务数据 `vape-service.json` 与本地配置统一到 exe 旁 `.vapeclient`（跟随 DLL 注入的 `vape.directory`）
- `.vapeclient` 目录自动设为隐藏属性（GUI / 命令行 / DLL 三处创建时均设置），Explorer 中不再显眼
- 启动时顺手清理旧版本遗留的 `%TEMP%\injector_dir.txt` / `vape_injector_diag.txt`

**修复**

- 修复 `.vapeclient` 落点与 exe 目录不一致：GUI 注入不再依赖可能过期的 TEMP 标记，路径始终由注入链路内的模块位置推导

## v4.21.9 (2026-08-17)

**GUI 单文件加载器**

- 上游 VapeLoader（GDI+ 图形界面）集成进主产物：登录 / 浏览器授权 / 进程选择 / 注入进度界面，全中文化
- 去掉登录页：启动即进入 Minecraft 进程选择，本地生成 token，无需外部服务
- 去掉缓存询问页：注入完成直接显示加载完成页
- 窗口标题「Vape v4」；图标与产品一致（vape-v4.21.ico 嵌入）
- 移除缓存询问与外部 DLL 加载：GUI 与命令行模式均从内嵌资源（ID 422 RCDATA）解压注入，不加载外部 DLL
- 支持命令行模式：`Vape-v4.21.exe -nogui [pid]` 启动命令行注入器（进程选择器 / 指定 PID）
- 错误页去掉「联系支持」按钮，「复制错误」居中

**产物精简**

- 移除 Vape421Injector / Vape421InjectorStandalone 目标与单独 DLL 产物
- 最终构建产物仅保留一个单文件：`Vape-v4.21.exe`（内嵌 DLL + 图标 + 全部资源）

**修复**

- 修复 AutoTotem 创造模式无法装备副手图腾：根因是物品栏打开判断未识别创造物品栏（GuiContainerCreative），导致每 tick 重复开背包、点击永不执行；现识别创造物品栏并改用 PICKUP 拿起→放下（ClickType.SWAP 在创造模式被新版拒绝）
- 修复进程选择器长标题显示不全：加宽标题绘制区域，超长标题用 GDI+ 实测宽度二分截断并追加省略号（中英文混排精确）
- 修复注入报「产品 DLL 拒绝套接字引导块」：消除登录死锁（token 本地生成）
- 兼容性审计：AutoTotem 等 ≥1.21.4 模块在老版本自动跳过，不会误加载或崩溃

## v4.21.8 (2026-08-17)

**上游新功能集成**

- 合并上游 VapeV4.21 新模块：AutoMace（自动重锤，含重锤选择 / 眩晕猛击 / 瞄准范围 / 自动卸下鞘翅 / 仅猛击 / 显示快捷栏）、NoItemRelease（不释放物品）、PearlCatch（接住珍珠）
- 合并 InventoryOverlay（物品栏覆盖显示）组件与其设置页，可在 HUD 设置页开启
- 合并 Badlion 旧版按键事件队列（BadlionKeyBindingEventQueue / Badlion189InputQueueMappingTask），Badlion 客户端按键兼容
- 移除与现有 Animations 模块重复的上游 BlockHit 模式文件（保留原 Animations 的 Manual / Predict / Auto / Lag 模式）

**内嵌 VapeService（加载器配套服务）**

- 将上游 VapeService（HTTP 8080 + Zeus TCP 8091）整体集成进单文件注入包，游戏内自动后台启动，无需单独运行服务 jar
- VapeService 全部 14 个 Java 文件降级为 Java 8 语法（record / `Set.copyOf` / `.toList` / `String.isBlank` / `Optional.stream` / `Optional.isEmpty` / `HexFormat` / `Files.readString` / netty 4.1 API 等），通过 `verifyInjectionPayload`（major ≤ 52）检查
- 服务数据存于 `~/.vapeclient/vape-service.json`；端口被占用时自动向上探测空闲端口，启动失败静默降级不影响游戏

**字库修复（重要）**

- 修复中文界面缺字：原 noto.ttf 为子集字体，缺少 释 / 猛 / 卸 / 鞘 / 翅 / 观 / 晋 / 房 / 址 / 订 / 资 / 料 / 钥 共 13 个字形，其中「不释放物品」「自动卸下鞘翅」「重新装备鞘翅」等新翻译会显示空白/方框
- 使用系统 NotoSansSC 重新子集化生成静态 TTF（去除可变字体表），覆盖全部 1250 个翻译字符，经 stb（游戏实际渲染引擎）验证 0 缺失；旧字体备份于 `noto.old.ttf.backup`

**本地化与界面（正式版补充）**

- 服务启动可配置：`VAPE_BIND_ADDRESS` / `VAPE_HTTP_PORT` / `VAPE_ZEUS_PORT` / `VAPE_DATA_FILE` 环境变量（默认 127.0.0.1 / 8080 / 8091，绑定 0.0.0.0 可局域网访问）
- 中文字体加粗：noto.ttf 由 Thin(100) 字重改为 SemiBold(600) 字重子集（322KB），界面文字更清晰
- 补全翻译：PearlCatch（瞄准模式/蓄力延迟/向上/当前瞄准）、AutoMace（密度/破甲模式名、概率、目标设置）、InventoryOverlay（物品栏覆盖标题与提示）、KillAura 完美挥击提示、「完美挥击」tooltip 等
- 修正翻译：「修改方块人（我的世界）游戏时间。」→「修改游戏时间。」
- 模块搜索同时匹配英文名与中文翻译名（中文可直接搜到模块）
- 分类导航放开「其他」分类入口：新版模块页与旧版 GUI 均显示，可直接查看 Other 分类模块（如不释放物品）

**标准译名与字库同步**

- mace 改用官方译名「重锤」（原误译「狼牙棒」），涉及 AutoMace 模块名、设置项、物品名与全部 tooltip 共 17 处
- 修正翻译：投掷器颜色（原错位为「投掷器潜影贝」）、smash（重击）与 breach（破甲）混淆、删除重复的 smash_only 死值
- 字库按更新后的翻译字符集重新子集化，补入「锤」等新字形（stb 验证 1248 字符 0 缺失）

## v4.21.7 (2026-08-17)

**本地化与界面修复**

- 修复中文界面下模块设置值名（如完美挥击、需要鼠标按下等）显示英文：语言初始化提前到启动阶段，不再受 GUI 渲染时序影响
- 修复切换到 English 语言后模块子选项文字不渲染：值行换行缓存随语言切换失效重建
- 语言选项精简为「中文 / English」两种
- 大量补全翻译：SilentAura/各类模块值名与提示、AntiDebuff、MLG 水桶、BlockIn 黑名单、CrystalAura 效率/防自杀、完整性检查、NBT 标签、使用好友、重置角度、在线状态页（Error establishing / Registration offline / 重连倒计时）等
- 换行提示文本整串翻译（`WrappingTextLabelComponent` 先翻译再换行）
- 修复 Frame 设置导航标题（「Profiles settings / Friends settings」→「配置 设置 / 好友 设置」）与 Overlay 标题翻译
- 列表 / 白名单条目不再经过 GUI 翻译表，显示配置原文（默认例子显示英文 Zombie / Skeleton / Creeper / Spider，输入什么显示什么）
- 注入完成通知、在线重连文案中文化

**按键显示（Keystrokes）**

- WASD / LMB / RMB 等按键文字与图标在按键格内居中显示

## v4.21.6 (2026-08-15)

**渲染修复**

- 修复 26.1.2 查找矿物（Search）3D 方块轮廓不渲染：`EventRender3D` 钩子改用 `modelViewMatrix` 参数，实例化渲染器矩阵正确；修复 `RenderBatchState` 字段初始化顺序、1×1 视口与 FBO 绑定问题
- 修复 26.1.2 相机矩阵来源（改用 `GameRenderer` 主相机四元数），Search 方块轮廓不再错位/漂移

**刷怪笼查找（SpawnerFinder）**

- 修复中文客户端（26.1.2）白名单无法匹配：白名单条目同时支持本地化名称（僵尸）、资源键（`minecraft:zombie`）与英文名（Zombie）匹配
- 渲染标签本地化：「僵尸 刷怪笼」（实体名 + 距离）
- 移除调试诊断日志

**本地化与界面**

- HUD 设置翻译「抬头显示」→「显示」
- 列表 / 白名单条目不再经过 GUI 翻译表，一律显示配置原文（默认例子显示英文 Zombie / Skeleton / Creeper / Spider，输入什么显示什么）
- 内置配置文件档按钮恢复英文：Classic PVP / Modern PVP

## v4.21.5

- 时钟（Clock）HUD：位置夹取屏幕内、模块列表打开时隐藏
- 后视镜（Rearview）：离屏渲染 HUD 重叠抑制、UV 镜像修复；26.1.2 上隐藏（<1.16.5 约束）
- 配置目录定位：`.vapeclient` 优先位于注入器 EXE 同目录
- 注入器控制台中文横幅

## v4.21.4 及更早

- 配置本地持久化（`.vapeclient\config.json`）
- 完整中文本地化（2600+ 键）、默认中文
- 26.1.x / 26.2.x 运行时版本探测
- 单文件注入器、统一日志目录
