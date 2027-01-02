# MC Machine Workshop

**先锯到长度，再车出台阶，最后铣出键槽。** MC Machine Workshop 是一款 Minecraft Java 版的手动机床模组。用手轮送料、夹紧毛坯，在三台机床之间转移同一件工件。每次换机床，已经加工出的形状都会保留。

[**下载 v0.2.0 模组 JAR**](https://github.com/AnkoCD/MC-Machine-Workshop/releases/download/v0.2.0/MC-Machine-Workshop-0.2.0.jar)　·　[版本说明](https://github.com/AnkoCD/MC-Machine-Workshop/releases/tag/v0.2.0)　·　[开发者修改指南](docs/MODDING.md)　·　[使用限制](LICENSE)

> **禁止商用。未经作者许可，禁止上传至网易，包括网易《我的世界》中国版及其资源平台。**

## v0.2.0 新增 HB260 卧式带锯床

带锯床能定长直切，也能在 **−45° 到 +45°** 之间斜切。按 `P` 打开俯视预览，绿色是要取的工件，蓝灰色是余料。直切时每刀占用 **2 mm**，斜切时面板会重新计算轴向锯缝，还能按长边、短边或中心线定长。

**一次锯三件**　手持铁锭右键装入圆料，在出料侧紧挨锯床放一节同向滚筒架。松开虎钳，选 0°、全切、中心线和「留出料侧」，把定长设为 60 mm、数量设为 3，点「批量启动」。出料位满时，取走成品后点「继续批量」。有台阶或旧切口的工件请逐刀加工。

## 三台机床，一件工件

| 设备 | 你可以做什么 |
| --- | --- |
| HB260 卧式带锯床 | 锯圆料、板料或已有工件。支持自由送料、限深切割、斜切和批量直切。 |
| CDS6150B 卧式车床 | 用手轮控制进刀，车削外圆和台阶，切断、车螺纹、钻孔。 |
| X5032 立式升降台铣床 | 铣平面、开键槽、钻孔。装上分度头后，可以加工多条键槽、六方和齿形。 |

## 安装

适用于 **Minecraft Java 版 1.21.1**，使用 **NeoForge 21.1.268** 和 **Java 21**。

1. 关闭游戏，备份存档。下载 [`MC-Machine-Workshop-0.2.0.jar`](https://github.com/AnkoCD/MC-Machine-Workshop/releases/download/v0.2.0/MC-Machine-Workshop-0.2.0.jar)，放进游戏实例的 `mods` 文件夹。模组 ID 仍为 `cds6150b`，升级时先移出旧文件，只保留一个版本。
2. 用 NeoForge 启动游戏。联机时，服务端和客户端都要安装同一份 JAR。
3. 在创造模式的「功能方块」里寻找机床和配件。开启命令的世界也可以直接获取。

```mcfunction
/give @s cds6150b:bandsaw
/give @s cds6150b:roller
/give @s cds6150b:saw_band
/give @s cds6150b:lathe
/give @s cds6150b:mill
```

## 第一个工件 · 带键槽的阶梯轴

1. **锯出毛坯。** 手持铁锭右键带锯床，空手潜行右键打开面板。设为 160 mm、0°，夹紧后启动。等锯架回升，点「取前段」，余料留在机上。
2. **车出台阶。** 手持锯下的圆料右键车床，启动主轴，用手轮进刀，把轴的一段车细。退刀、停机，取下工件。
3. **铣出键槽。** 手持这根轴右键铣床。打开面板，安装分度头，选择单槽，设置槽长、槽宽、深度和角度。按 `P` 切换预览，看准槽位后再加工。
4. **检查成品。** 停机取件，把鼠标悬停在背包里的工件上，按住 `Shift` 查看立体轮廓。

想做两条相对的键槽时，保留第一条槽的尺寸，把分度头转过 **180°**，预览后再铣一条。

| 操作 | 效果 |
| --- | --- |
| 空手对准控件，右键或滚动滚轮 | 操作机床上的拨杆、手轮等实体控件 |
| 空手潜行并右键机床 | 打开操作面板 |
| 面板内按 `P` | 开关加工预览 |
| 背包内悬停工件并按住 `Shift` | 查看工件的 3D 形状 |

## 想自己改一处试试？

安装模组后，可以单独启用下面的示例，无需改动 JAR。

| 示例 | 效果 | 放置位置 |
| --- | --- | --- |
| [铣床配方数据包](examples/copper-mill) | 把铣床配方正中的红石粉换成铜锭 | 测试存档的 `datapacks` 目录 |
| [简体中文资源包](examples/compact-names) | 将机床名称缩短为「HB260 带锯床」「CDS6150B 车床」「X5032 铣床」 | 游戏实例的 `resourcepacks` 目录 |

复制示例时保留整个文件夹，确保打开后能直接看到 `pack.mcmeta`。参阅[修改指南](docs/MODDING.md)了解如何启用、验证和还原，也可以直接查看 [Java 源码](src/main/java/workshop/cds6150b)、[模型和语言文件](src/main/resources/assets/cds6150b)或[合成配方](src/main/resources/data/cds6150b/recipe)。

## 使用限制

本项目保留所有权利。**禁止商用，未经作者许可禁止上传至网易。** 具体范围见 [许可声明](LICENSE)。游玩请下载 [Releases](https://github.com/AnkoCD/MC-Machine-Workshop/releases) 中的 JAR。
