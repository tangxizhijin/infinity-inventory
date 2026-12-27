# 构建与验证 · Minecraft 26.3

[首页](../README.md) · [2.2 源码](https://github.com/tangxizhijin/infinity-inventory/tree/v2.2.0%2B26.3) · [发布页](https://github.com/tangxizhijin/infinity-inventory/releases/tag/v2.2.0%2B26.3)

## 从源码构建

使用 **JDK 25**。下载发布页中的 Source code 压缩包并解压，或检出 `26.3` 分支。`main` 只保存项目说明和历史版本入口。

在含有 `Build.java` 的目录运行命令，无需 IDEA 或 Gradle。

| 命令 | 用途 |
| --- | --- |
| `java Build.java` | 编译并打包。 |
| `java Build.java test` | 打包，运行服务端交互测试和基础客户端 Mixin 加载检查。 |
| `java Build.java test compat` | 在上述基础上分别加载投影、投影和打印机。兼容测试锁定 Windows x64 本地库。 |

首次运行从 Mojang、Fabric 和 Modrinth 下载依赖，并使用 `dependencies.lock` 与 `src/compat/compat.lock` 中的 SHA-256 校验文件。后续复用 `build/cache`。编译期读取打印机接口，发布 JAR 不包含第三方模组、游戏文件或测试代码。

成品为 `build/infinity-inventory-2.2.0+26.3.jar`。本次发布使用 Java 25.0.5.1，发布文件 SHA-256 为

```text
310ad9a9ba2738a332c6cda6fb3a46646e58dda101e9555dc0bdf167cf724534
```

在 PowerShell 中可用 `Get-FileHash -Algorithm SHA256 .\build\*.jar` 核对。不同 JDK 编译器版本的输出可能存在字节差异。

## 2.2 测试记录

基础测试使用 Fabric Loader 0.20.1 和独立的 Minecraft 26.3 游戏测试服务器。单独运行 `test` 时不加载 Fabric API、Litematica 或打印机。检查结束应显示 `PASS server integration` 和 `PASS client mixins`。

- 167 项服务端检查覆盖大堆叠、容器边界、3×3 合成、存档、工具、药水、矿车和同步。包含 500 次随机拖动、1,000 次工具耐久守恒测试及 10 项跨页服务端检查。
- 2,147,483,647 个橡木原木一次得到 8,589,934,588 块木板，分成四组。产物计算使用长整数，单次原版统计事件最多记录 2,147,483,647。
- 服务端主线程处理交换。验证了过期菜单状态、重复请求、重载后的数量守恒，以及 1,000 次没有物品变化的背包广播均未发送材料更新。

两组兼容测试均在同一进程中模拟支持扩展、未安装模组、再次支持扩展的连接顺序。检查了登录声明、原版 46 格同步、2×2 布局、Shift 转移、拒绝不匹配的 51 格数据和恢复 3×3。独立服务端还检查了未加载 Fabric API 时的登录声明。

容器测试覆盖单箱、双箱、潜影盒、熔炉、工作台、漏斗和附魔台。单箱和双箱测试直接调用滚轮及箭头事件方法，确认从第三页转入 127 块石头后分为 64 和 63 两组。另测开箱时自动扩容、关闭后保留页码和忽略过期窗口消息。

兼容测试使用 Litematica 0.29.2、MaLiLib 0.30.3、Fabric API 0.169.4+26.3。第二轮加入 Litematica Printer 3.2.3。

| 客户端组合 | 默认轻松放置 | 新版轻松放置 | 打印机 | 投影额外检查 |
| --- | ---: | ---: | ---: | ---: |
| 投影及其依赖 | 15 | 15 | — | 16 |
| 投影、打印机及其依赖 | 15 | 15 | 15 | 16 |

共 75 次石头放置。每次都检查服务端实际方块、材料只减少一件、其他物品总量和活动页。另测第 12 页取物、100 次交替交换、工具保护、组件变化、转头取消和重复请求。运行结束应看到两行 `PASS Litematica compatibility`，分别标记 `printer=false` 与 `printer=true`。

测试用本地数据包队列连接无图形界面的客户端和游戏测试服务器。客户端以简化世界提供测试方块，使用真实投影逻辑、网络编解码和服务端放置处理。未进行完整图形界面实测、真实远程联机和任意第三方整合包。新版轻松放置在检查空气方块时会记录 `Block::useWithoutItem` 反射警告，Beta 3 对照测试中也出现过，本次未观察到石头放置失败。

验证了副手连续 500 轮放置和拾取、随身切石机批量加工 2,147,483,647 块石头得到 4,294,967,294 个石台阶，以及关闭后剩余材料同步。拾取筛另测了跨页移除、受损附魔装备、空白名单、销毁确认、物品归属、存档及重生。

可将 IPN 2.3.8、libIPN 6.9.0 和 Fabric Language Kotlin 的 JAR 放进 ipn-mods 目录，运行 `java "-DipnMods=ipn-mods" Build.java test compat`。测试会检查默认控件与槽位、页码及按钮的边界。

## 代码入口

| 文件 | 负责内容 |
| --- | --- |
| `Session.java`、`HandshakeMixin.java` | 处理登录配置声明，按连接选择背包布局。 |
| `ContainerPagesMixin.java`、`PageMenuMixin.java` | 处理容器窗口的滚轮、箭头、页码同步和服务端翻页。 |
| `Counts.java` | 在存档里用 `CountInteger` 记录超量数量，保留兼容原版上限的普通计数字段。 |
| `Pages.java` | 交换背包第 9 至 35 号原版槽位与隐藏页，保持快捷栏和装备编号不变。 |
| `Transfers.java`、`MenuMixin.java` | 依据目标格容量处理拖动、拆分和快速转移，避免浮点误差与整数溢出。 |
| `PocketCutter.java` | 校验切石配方、批量结算和返还输入。 |
| `PickupFilter.java`、`client/FilterScreen.java` | 保存每位玩家的物品类型规则，管理筛选界面。 |
| `BatchCraft.java` | 在服务端匹配并核对配方，按非空材料格最小数量结算产物、返还物和消耗。 |
| `ToolStacks.java` | 处理当前工具与备用工具的耐久、拆分与合并。 |
| `Supply.java` | 首次订阅或整包重载时建立隐藏材料索引，随后只更新变化的格子。请求只携带服务端签发的编号、来源格、目标快捷栏和菜单状态。 |
| `client/ClientPick.java` | 等待服务端确认，重新检查轻松放置的目标，或让打印机重新计算方案。 |
| `src/test/java`、`src/compat/java` | 基础回归测试与投影兼容测试。 |

主要源码在 `src/main/java/dev/infinity/`，资源和 Mixin 配置在 `src/main/resources/`。
