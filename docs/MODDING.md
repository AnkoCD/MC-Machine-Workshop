# MC Machine Workshop 0.2.0 修改指南

[返回首页](../README.md) · [Java 源码](../src/main/java/workshop/cds6150b) · [运行资源](../src/main/resources) · [使用限制](../LICENSE)

想改合成材料或物品名称，可以直接使用下面的示例。想改锯缝、手轮、刀具或工件形状，往下看源码索引。示例适用于 Minecraft Java 1.21.1 和 MC Machine Workshop 0.2.0。

项目名称为 MC Machine Workshop。模组 ID 和资源命名空间仍为 `cds6150b`，配方、指令和资源路径均沿用这个标识。

## 试一试 · 用铜锭合成铣床

1. 在装有模组的测试世界里，把 [`copper-mill`](../examples/copper-mill) 整个文件夹放入该存档的 `datapacks` 目录。文件应位于 `datapacks/copper-mill/pack.mcmeta`。
2. 重新进入世界，或在有权限时执行 `/reload`。用 `/datapack list enabled` 确认已启用。若同名配方被其他数据包覆盖，请检查加载顺序。
3. 在工作台按下表摆放。中间放铜锭时应得到 X5032 铣床，换回红石粉则不再匹配这条配方。

| 左 | 中 | 右 |
| --- | --- | --- |
| 空 | 铁锭 | 活塞 |
| 铁锭 | **铜锭** | 铁锭 |
| 空 | 铁块 | 空 |

[示例配方](../examples/copper-mill/data/cds6150b/recipe/mill.json)沿用[原配方](../src/main/resources/data/cds6150b/recipe/mill.json)的路径和标识 `cds6150b:mill`，只改了 `key.R.item`。想换成金锭，就把 `minecraft:copper_ingot` 改成 `minecraft:gold_ingot`。如果希望两套配方都能用，给示例里的 `mill.json` 换个独立文件名，例如 `mill_copper.json`，保留 `result.id`。

**还原**　停用该数据包，再重新加载世界。联机时配方由服务端所在的世界决定。

## 试一试 · 缩短机床名称

将 [`compact-names`](../examples/compact-names) 复制到实例的 `resourcepacks` 目录。在游戏「选项 → 资源包」里启用，语言选简体中文。打开创造物品栏，应能看到「HB260 带锯床」「CDS6150B 车床」和「X5032 铣床」。停用该资源包即可还原。

[示例语言文件](../examples/compact-names/assets/cds6150b/lang/zh_cn.json)包含六个键。带锯床的主方块和其余部分分别使用 `bandsaw` 和 `bandsaw_cell`，车床对应 `lathe` 和 `section`，铣床对应 `mill` 和 `mill_cell`。成对修改可以保持名称一致。英文名称见 [`en_us.json`](../src/main/resources/assets/cds6150b/lang/en_us.json)。部分面板提示由 Java 直接绘制，需在相应面板类中修改。

## 按修改目标找源码

| 目标 | 入口 | 修改时留意 |
| --- | --- | --- |
| 注册机床、物品或创造栏条目 | [Lathe](../src/main/java/workshop/cds6150b/Lathe.java)、[Mill](../src/main/java/workshop/cds6150b/Mill.java)、[Parts](../src/main/java/workshop/cds6150b/Parts.java) | 同时核对语言键、物品模型、配方和掉落表中的标识。 |
| 锯缝、斜切与分段 | [SawCut](../src/main/java/workshop/cds6150b/SawCut.java)、[SawSection](../src/main/java/workshop/cds6150b/SawSection.java)、[SawPanel](../src/main/java/workshop/cds6150b/SawPanel.java) | `KERF` 为锯缝宽度。直切为 2 mm，45° 斜切时轴向锯缝约为 2.828 mm。若改宽度，还要同步修改 `Batch.forecast` 中直切每刀扣除的 2 mm。 |
| 批量送料、滚筒架与取件 | [Batch](../src/main/java/workshop/cds6150b/Batch.java)、[Roller](../src/main/java/workshop/cds6150b/Roller.java)、[Saw](../src/main/java/workshop/cds6150b/Saw.java) | `Batch.advance` 推进下一刀，`Saw.Drive.slots` 按出料侧的滚筒架数量计算容量。改动后分别验证取一件、全卸和出料位满后继续批量。 |
| 车床手轮、进给和刀具 | [Wheels](../src/main/java/workshop/cds6150b/Wheels.java)、[Control](../src/main/java/workshop/cds6150b/Control.java)、[Cut](../src/main/java/workshop/cds6150b/Cut.java) | 从手轮选中位置跟到服务端动作，再看刀具如何改变工件截面。 |
| 铣床参数与分度 | [MillPanel](../src/main/java/workshop/cds6150b/MillPanel.java)、[Milling](../src/main/java/workshop/cds6150b/Milling.java)、[IndexHead](../src/main/java/workshop/cds6150b/IndexHead.java)、[Rotary](../src/main/java/workshop/cds6150b/Rotary.java) | 参数输入、范围检查、刀路和旋转坐标各有对应的处理位置。 |
| 车铣之间转移工件 | [Billet](../src/main/java/workshop/cds6150b/Billet.java) | `from` 接收车出的轴，`toLathe` 将工件装回车床。改动后检查原有孔和键槽是否保留。 |
| 面板预览 | [Panel](../src/main/java/workshop/cds6150b/Panel.java)、[MotionPlan](../src/main/java/workshop/cds6150b/MotionPlan.java)、[PreviewBar](../src/main/java/workshop/cds6150b/PreviewBar.java) | 试算使用工件副本。检查开关预览前后，实际进给和结果是否一致。 |
| 背包中的立体预览 | [Visuals](../src/main/java/workshop/cds6150b/Visuals.java)、[PartPreview](../src/main/java/workshop/cds6150b/PartPreview.java)、[MillView](../src/main/java/workshop/cds6150b/MillView.java) | 车削件和铣削件的绘制入口不同，分别悬停检查。 |

## 改一个参数 · 新装夹的轴默认开 12 mm 宽的键槽

在 [IndexHead.java](../src/main/java/workshop/cds6150b/IndexHead.java) 的 `reset()` 中，找到 `if(!s.shaft())return;`，在它后面加入这一行。

```java
set(SLOT_W, 12000);
```

这里长度按微米存储，面板显示毫米。这个改动只设置重新装夹时的默认值。已有存档可能通过 `read()` 恢复原参数。用一根新装夹的圆轴确认槽宽显示为 12 mm，再把它手动调回 10 mm，确认仍可编辑。

- `command()` 负责输入范围，`launch()` 还会检查轴肩、壁厚和相邻槽是否干涉。改变默认值无需放宽这些限制。
- 要追踪面板输入，可依次查看 `MillPanel.send`、`Mill.Move`、`Mill.Drive.command`、`Milling.control` 和 `IndexHead.command`。
- `Milling.Key`、`Cut.Act` 的枚举序号参与网络传输。分度头参数还按相对序号读写，调整顺序时要一起考虑客户端、服务端和旧存档。

## 模型和贴图

- **手里的机床**使用[物品模型](../src/main/resources/assets/cds6150b/models/item)。放置后的机床由方块实体渲染，[`frame.json`](../src/main/resources/assets/cds6150b/models/block/frame.json) 的 `elements` 为空是预期行为。
- **带锯床**的锯架、虎钳和靠尺见 [SawRig](../src/main/java/workshop/cds6150b/SawRig.java)，绘制入口见 [SawView](../src/main/java/workshop/cds6150b/SawView.java)。调整活动部件后，分别在 0° 和 ±45° 检查手轮选取位置与锯缝预览。
- **车床**由 [LatheRenderer](../src/main/java/workshop/cds6150b/LatheRenderer.java) 直接读取 [machine.bin](../src/main/resources/assets/cds6150b/machine.bin)，使用 [machine.png](../src/main/resources/assets/cds6150b/textures/machine.png)。模型文件按顺序存有 68 组数据。每组先写一个大端 32 位整数表示顶点数，随后每顶点 9 个大端浮点数，依次为位置 XYZ、法线 XYZ、纹理坐标 UV 和颜色数值。每 3 个顶点组成一个三角形。调整部件时要保留组序及空组，并检查手轮的选中位置。
- **铣床**的主体和控件见 [Rig](../src/main/java/workshop/cds6150b/Rig.java) 中的 `model`、`wheel` 和 `dividingHead`。工件表面的绘制见 [MillView](../src/main/java/workshop/cds6150b/MillView.java)。移动控件后，检查准星选中的位置和控件外观是否相符。

## 在现有开发环境中使用

本仓库提供 `src/main/java`、`src/main/resources` 和独立示例。修改 Java 逻辑时使用已有的 Java 21、Minecraft 1.21.1、NeoForge 21.1.268 开发环境。模组标识为 `cds6150b`。仓库中的 [neoforge.mods.toml](../src/main/resources/META-INF/neoforge.mods.toml) 已有完整的版本和依赖字段，已有工程若也生成同名文件，应只保留一份生效的描述文件。`examples` 目录下的两个包单独启用。

**禁止商用。未经作者许可，禁止上传至网易。** 修改版同样适用，详见[许可声明](../LICENSE)。
