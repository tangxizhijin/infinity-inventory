# Infinity Inventory · 无限背包

**Minecraft Java 26.3 · Fabric · 2.2**　[English](docs/README.en.md)

背包可以按需加页，每格最多存放 **2,147,483,647** 件物品。按 E 可使用随身 3×3 合成台、切石机和拾取筛。箱子和放在地上的工作台仍使用原版堆叠上限。

[下载 2.2](https://github.com/tangxizhijin/infinity-inventory/releases/tag/v2.2.0%2B26.3) · [操作与兼容说明](docs/GUIDE.md) · [更新记录](CHANGELOG.md) · [26.3 源码](https://github.com/tangxizhijin/infinity-inventory/tree/26.3) · [构建与测试](docs/BUILD.md)

## 安装

1. **退出游戏并备份世界。** 选择 Minecraft Java 26.3、Fabric Loader 0.20.1 或更高版本、Java 25。
2. 从发布页的 **Assets** 下载 `.jar` 文件，放进该实例的 `mods` 目录。升级时先移出旧 JAR。同一实例不要同时加载旧版 `inventorymod`。
3. 进入单人生存世界，按 **E**。背包右上角有 3×3 合成格和页码。背包装满后再拾取新的物品种类，会自动增加 27 格。

基础功能无需 Fabric API。投影和打印机为可选客户端模组。

## 2.2 更新 · 内置拾取筛

- **内置拾取筛**　生存或冒险模式按 E，点击玩家模型右下角的漏斗。点击下方物品添加，点击上方图标移除。名单与背包独立翻页，最多 180 种，按玩家保存，死亡重生后保留。
- **黑名单与白名单**　默认空黑名单，正常拾取所有物品。白名单模式只拾取列出的种类。规则仅影响地面掉落物，不影响箱子转移、合成返还或漏斗。
- **耐久装备**　筛选只记录物品类型，原物品留在原位。已验证添加、移除受损附魔剑、穿戴中的头盔和鼠标上的弓，数量、耐久和附魔保持不变。
- **销毁默认关闭**　拒收物品默认留在地上。开启需再次确认，开启后会永久删除拒收的整组掉落物及其内容。切换模式或重置名单会关闭销毁。
- 保留 2.1 的随身切石机、副手补充和投影跨页取物。拾取筛参考 [FiltPick](https://github.com/APeng215/FiltPick)，无需另装，不会导入旧名单。

## 联机说明

**客户端可以保留同一份 JAR，切换服务器时会自动重新识别。**

| 游戏环境 | 进入世界后的效果 |
| --- | --- |
| 单人游戏 | 启用扩展背包和随身 3×3 合成台。 |
| 服务端安装 2.2 | 服务端和所有客户端一起更新到 2.2，启用完整功能。 |
| 服务端没有无限背包 | 自动恢复原版 2×2 合成栏、物品上限、拖动与 Shift 转移。 |
| 服务端仍用 Beta 4 或更早版本 | 旧版没有登录声明，请先同步升级。[查看版本不匹配说明](docs/GUIDE.md#联机识别) |

> [!WARNING]
> 升级前请备份整个存档。退回 Beta 5 或更早版本前，请先把副手物品减至原版上限并保存。暂不支持自动迁移旧版 Inventory Mod 的扩展格。带着扩展页或超量堆叠直接卸载并保存，可能丢失物品。请先看[升级和卸载步骤](docs/GUIDE.md#升级和卸载)。

## 常用操作

| 想做什么 | 操作与结果 |
| --- | --- |
| 翻页 | 在背包中间三排滚动鼠标，或点击页码旁的箭头。快捷栏、盔甲、副手和合成格不随页切换。 |
| 打开容器时翻页 | 在下方背包三排上滚动，或点击页码箭头。容器内容和鼠标上的物品保持原位，关闭窗口后保留当前页。 |
| 看完整数量 | 将鼠标悬停在物品上。格内的 `k`、`M`、`B` 分别代表千、百万、十亿。 |
| 快速合成 | 在随身 3×3 中放好材料，Shift＋左键点击结果。按数量最少的非空格一次合成整批。普通左键只做一次。 |
| 向箱子转移 | 每个目标格仍受该物品原版上限约束。Shift 转移可填充多个空格。 |
| 使用一组工具 | 只消耗当前一件的耐久。用坏后数量减一，下一件满耐久。 |

## 投影跨页取物

假设你停在第一页，第三页有 8,192 块石头。用轻松放置或打印机放下一块后，快捷栏剩 8,191 块，背包仍停在第一页。快捷栏已满时，原物品会完整换到材料原来的格子。手里的材料耗尽后可以继续从其他页取用。

验证过的客户端组合为 [Litematica 0.29.2](https://modrinth.com/mod/litematica/version/wY6SgUwn)、[MaLiLib 0.30.3](https://modrinth.com/mod/malilib/version/231JjEDd) 和 [Fabric API 0.169.4+26.3](https://modrinth.com/mod/fabric-api/version/wlxCP3za)。需要自动打印时再加 [Litematica Printer 3.2.3](https://modrinth.com/mod/litematica-printer/version/gnQ8CGTG)。

按投影模组原有方式开启相应功能即可。跨页取物遵守投影的快捷栏和工具保护设置。[查看故障排查](docs/GUIDE.md#投影没有取到材料)

## 版本和来源

| Minecraft | 代码 |
| --- | --- |
| 26.3 | [Fabric 重写版](https://github.com/tangxizhijin/infinity-inventory/tree/26.3) |
| 历史版本 | [1.20](https://github.com/tangxizhijin/infinity-inventory/tree/1.20) · [1.19](https://github.com/tangxizhijin/infinity-inventory/tree/1.19) · [1.18](https://github.com/tangxizhijin/infinity-inventory/tree/1.18) · [1.16.2](https://github.com/tangxizhijin/infinity-inventory/tree/1.16.2) · [1.16](https://github.com/tangxizhijin/infinity-inventory/tree/1.16) · [1.15](https://github.com/tangxizhijin/infinity-inventory/tree/1.15) · [1.14](https://github.com/tangxizhijin/infinity-inventory/tree/1.14) |

本项目 fork 自 [NotAHero04 / Inventory Mod](https://github.com/NotAHero04/inventory-mod)。26.3 版参考了 [1.20 分支](https://github.com/tangxizhijin/infinity-inventory/tree/4fd2c4d26cd1316aeddb4ecd2c0414b8d44789c9) 的设计，重新实现分页、堆叠和合成。感谢原项目及 [Infinitory](https://github.com/Furgl/Infinitory)、[Stacc](https://github.com/Devan-Kerman/Stacc)。代码使用 [MIT 许可](LICENSE)。
