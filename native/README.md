# InevitableClient V1 原生测试桥

> **语言 / Language:** 中文 | [English](README_EN.md)

本目录包含一套 x64 Windows JNI/JVMTI 桥接层，依据 `sample.dll` 中那张九方法
`RegisterNatives` 表重建。各版本与各运行时的支持情况以根目录
[README.md](../README.md) 的「Minecraft 兼容性」表为准（1.7.10 / 1.8.9 / 1.12.2
的 Forge 与 Vanilla，以及 1.21.11 与 26.1.2 的 Forge/Vanilla/Fabric 为支持项；
1.16.5、1.20.1、1.21.1、26.2 为实验性）。此外还支持 Forge 环境下的 Lunar Client
与 Badlion Client 1.8.9 注入。Minecraft 1.21.11 与 26.2 的 Fabric 目标为
Fabric Loader 0.19.3，其它 Fabric 版本不在当前支持范围内。26.1 和 26.1.1 使用
26.1 映射，但尚未实机验证。26.3 尚未适配；可检测的 SDL 运行时和可读取的快照会被拒绝。
Minecraft 1.16.5 的支持不完整，可能存在映射、渲染与模块兼容性问题。

Badlion Client 1.8.9 会在 JVMTI 类重定义之后重跑它自己的运行时转换器。在 JVMTI
初始化阶段，桥接层通过已加载的 `ave` Minecraft 类与 `net/badlion` 类识别出该
运行时，随后保留那些包含 `gg/vape` 回调的成功类定义，并在同一个类被重新转换时
由最终的 `ClassFileLoadHook` 再次提供。若用不含回调的原始字节码重定义某个类，
其保留定义会被移除，因此正常回滚依然有效。`trs(int)` 仍然专用于加载器进度上报
与窗口集成。

权威的桥接接口如下：

```text
scb(Class, byte[]) : int
smd(int, int) : void
gks(int) : short
gkn(long) : String
mvk(int, int) : int
gcb(Class) : byte[]
gfb(String) : byte[]
trs(int) : void
inv(Method, Object, Object[]) : Object
```

恢复出的 Java 类里目前还带着的其它 native 声明，`sample.dll` 并未注册，而且该 PE
既没有导出表也没有第二条注册路径 —— 因此这里有意不去臆造它们。

## 加载器 token 交接的设计差异

本地服务集成有意新增了一个 Product 兼容 native：`gat()Ljava/lang/String;`，同时
保持它在 Java 侧可见的名字严格为 `gat`。它没有新增 `native_gat()` 这样的 Java
方法，也没有改动现有的 Java 在线、Zeus、好友、Party 或设置同步实现。
这第十条注册并不属于「九方法 `sample.dll`」这个权威范围；旧版官方 DLL 对 native
`gat()` 提供了独立的证据，但它的实现是通过一条常驻 EXE socket 上的控制器命令
`0x269` 完成的。

Product 的设计里有两种明确的启动模式：

- 直接用 `InevitableClientV1.exe -nogui` 注入时没有 Loader 引导，因此 native
  `gat()` 返回字符串 `"0"`。
- 加载器启动时会按用户名从回环 Service 取得一个长期 token，并通过临时回环控制器
  socket 把它交给 `InevitableClientNative.dll`。DLL 用命令 `0x269` 请求该 token、缓存
  起来供 `gat()` 使用，用 `0x25c` 上报 `trs(step)`，用 `0x25e` 上报完成。加载器
  会一直停留在「加载完成」页面。

Service 不会创建 token 为 `"0"` 的开发者账号、不做 HWID 校验，并且在用户名大小写
不敏感匹配时复用既有的长期 token。由于当前 Java 初始化会把 `gat()` 用于
`/api/v1/{token}/authenticated`，直接模式只能保证返回独立哨兵值 `"0"`；在不改动
Java 初始化的前提下，一旦该 token 被拒绝或 Service 不存在，它可能会停下来。

带版本号的命名内存块在 DLL 注入之前就已创建，其中只携带控制器端口与 Service
端点，**从不包含 token**。token 与加载状态都通过反编译可支持的控制器命令走回环。
完整设计文档见
`../../native_method_research/loader_product_token_handoff_design.md`。

## 数据路径与测试限制

exe 旁若已有 `.inevitable` 则优先使用，其次为 `.soulbound`，再次为 `.vapeclient`；全新安装使用 `.inevitable`。不会移动或删除旧数据；下文路径为新安装示例。测试前请备份。兼容性表来自恢复工程，不代表 InevitableClient 已经实机测试。

## 构建

用 Gradle 构建 Java 8 载荷、内嵌全部远程托管的运行时依赖、编译原生目标并组装
单文件包（CI 使用 `.github/workflows/ci.yml` 构建）：

```powershell
.\gradlew.bat prepareInjectionBundle -PtargetRelease=8 `
  -PnativeJavaHome="C:\Program Files\Java\jdk1.8.0_301"
```

只想开发原生层时可以直接调 CMake —— Gradle 的 `configureNative` / `buildNative`
两个任务做的就是下面这两步（`nativeJavaHome` 会作为 `VAPE421_JAVA_HOME` 传入，
`VAPE421_VERSION` 取 `gradle.properties` 里的 `inevitableVersion`）：

```powershell
cmake -S native -B build/native -A x64 `
  -DVAPE421_JAVA_HOME="C:\Program Files\Java\jdk1.8.0_301" `
  -DVAPE421_PRODUCT_JAR="build\libs\inevitable-1-injection.jar" `
  -DVAPE421_VERSION=1
cmake --build build/native --config Release
```

原生组件测试（CI 也会跑）：

```powershell
ctest --test-dir build/native -C Release --output-on-failure
```

产物写入 `build/native/dist`：

- `InevitableClientNative.dll` —— 以 `RCDATA` 资源内含恢复出的产品 JAR
- `InevitableClientV1.exe` —— 单文件 GUI 加载器（内嵌上面那个 DLL）

> 没有独立的注入器 exe：控制台注入改成同一个 exe 的
> `-nogui` 模式（`injector.c` 直接编进这个 exe）。

`prepareInjectionBundle` 会把这两个产物连同本 README 一起复制到
`build/injection/`，形成可直接分发的单文件包。

## 直接注入

`InevitableClientNative.dll` 以 `RCDATA` 资源形式内含恢复出的 Java 产品。先以 64 位 JVM
启动一个受支持的 Minecraft 实例（含 Forge 环境的 Lunar Client、Badlion Client
1.8.9），再从包目录运行加载器：

```powershell
InevitableClientV1.exe
```

不带参数就是 GUI 加载器（窗口标题「InevitableClient V1」）：自动刷新可见的 Java 窗口并显示
窗口标题（例如 `Minecraft`、`Lunar Client`），选中进程即可注入。
GUI 和控制台仅在 exe 旁的 `InevitableClientNative.dll` 与内嵌副本逐字节一致时使用它；
否则解压内嵌副本，不递归删除恢复目录，也不覆盖已有 DLL。此检查不能证明文件安全。

命令行（控制台）模式要求第一个参数为 `-nogui`：

```powershell
InevitableClientV1.exe -nogui <minecraft-pid>
```

不指定 PID 时会打开自动刷新的 Java 窗口选择器（↑/↓ 选择、回车注入、Esc 退出）。
控制台与 GUI 使用同一 DLL 检查逻辑。内嵌副本可能解压到恢复目录中的带后缀文件；
父目录链接和产品 JAR 路径的所有竞态尚未解决，详见安全调查文档。

控制台使用 `LoadLibraryW`；GUI 首先尝试反射映射，失败时可能回退。加载之后，
DLL 工作线程等待 JVM 与 Minecraft 的 `Client thread`，将产品 JAR 写入未占用的
路径（可能带数字后缀），再按运行时分别接入：

- Vanilla：追加到 system ClassLoader 的搜索路径
- Forge / NeoForge：在 ModLauncher 的 `ModuleClassLoader` 上安装载荷包路由
- Fabric：用 Fabric Launcher API 把该 JAR 加入 Knot 目标 ClassLoader，使被转换的
  游戏类与载荷回调共享同一个类标识

随后它注册那九个权威方法以及 Product 的 `gat()` 兼容 native，并自动调用
`NativeBridge.start()` —— 不需要第二条命令或启动开关。具体结果请查看包旁
`.inevitable\log\inevitable-native-<pid>-<timestamp>.log` 里本次注入的日志。

注入载荷以 `--release 8` 编译，其项目类使用 class-file major version 52。运行时
依赖从 Gradle 中声明的仓库解析并合并进该载荷，而不是以 vendored 源码目录的形式
恢复。注入器会拒绝非 x64 进程。
