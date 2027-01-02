# 游戏内场线显示（Field Vision）

旧项目在客户端按解析来源重建全局场线；覆盖范围、线数由源和固定半径决定，线条只有强度配色，
没有方向箭头，按 `V` 还要求 Create 护目镜。新实现针对这些问题调整如下。

## 操作

- 按 `V` 依次切换：`关闭 → 磁场 B → 电场 E → B+E`。控制项在 `SableCFS` 分类下，可以改键。
- 在创造模式物品栏的 **工具与实用物品** 标签里拿 **场线圈（Field Coil）**：
  - 右键方块：在命中面外 0.7 m 放置一个真实求解的 100 Hz 轴对称线圈+导电芯时谐场，轴向取命中面法线；
  - 右键空气：在视线前方 4 m 放置，轴向沿视线；
  - 潜行右键：清除自己在这个维度放置的场；
  - 每个玩家每维度一个场源，重复放置会替换；物品提示里会写这些操作。
- 屏幕左上角 HUD 显示当前模式、玩家眼睛位置的 `|B|`（T）和 `|E|`（V/m）、场线数量。
- 没有已注册场时显示 “No registered field in this region”，而不是绘制伪造的场。

## 数据流

```
客户端按 V（每 5 tick 发一次刷新请求）
  -> FieldVisionRequestPayload(mode)
  -> 服务端 FieldVisionServer.capture(player, mode)
       通过 SableFieldRegistry.sampleWorldB / sampleWorldE 采样真实已注册的 FieldSolution
       场线追踪：8 个种子 × 双向 × 最多 16 步 RK4（步长 0.38 m，最远 12 m）
  -> FieldVisionSamplesPayload（相对玩家眼睛的 float 坐标 + 0..1 相对强度）
  -> 客户端 FieldVisionRenderer（只画线、箭头）和 FieldVisionHud（只显示摘要）
```

- **不再复制求解器**：客户端没有场公式；它收到的是服务端从静态体素/轴对称/频域/静电
  `FieldSolution` 视图采样的结果。
- **局部而不是全局**：种子落在玩家视线前方 4 m、按 2 m 世界网格对齐的球面上。玩家转头或
  轻微移动不会让所有场线立即重算；离开局部探测范围后也不会绘制。
- **有界**：每次最多 8 条线/通道（B 与 E 各 8），每条最多 33 个点；trace 遇零场、无覆盖、
  超过 12 m 或达到步数上限即止。客户端只缓存最新一帧，不会累积旧线。
- **可读性**：
  - B 用青蓝色，E 用琥珀色；
  - 颜色强度按通道内对数场强归一化，alpha 随强度、距离和近相机距离淡出；
  - 每 8 个点以及线尾画箭头，方向是实际场方向（回溯分支已反转为正向）；
  - 线宽保持 Minecraft 的标准 1 px，不引入屏幕空间泛光或大面积叠加。
- **资源**：每 5 tick 刷新一次（约 4 Hz）；请求由客户端发，服务端只服务正在看场线的玩家。
  采样在主线程 handler 上执行，规模有界；若大量玩家同时开启，下一步可以把采样移到
  独立低优先级执行器并缓存局部结果。

## 相关文件

- 纯追踪器：[FieldLineTracer.java](../src/main/java/dev/electromagnetic/sablecfs/field/FieldLineTracer.java)
- 服务端采样：[FieldVisionServer.java](../src/main/java/dev/electromagnetic/sablecfs/network/FieldVisionServer.java)
- 网络包：[FieldVisionRequestPayload.java](../src/main/java/dev/electromagnetic/sablecfs/network/FieldVisionRequestPayload.java)、
  [FieldVisionSamplesPayload.java](../src/main/java/dev/electromagnetic/sablecfs/network/FieldVisionSamplesPayload.java)
- 客户端：`client/fieldvision/` 下的 Mode、ClientState、Keys、Renderer、Hud。
- 数据源：`SableFieldRegistry.sampleWorldB` 与 `sampleWorldE`；电场的局部视图来自
  `ElectricPotentialFieldView`，频域解来自 `TimeHarmonicFieldView`。
- 场源物品：`content/item/FieldCoilItem.java` + `field/FieldCoilRuntime.java`；场参数为半径
  0.45 m、1000 匝、10 A、100 Hz，导电芯 σ=1e5 S/m、半径 0.28 m、半长 0.5 m。它调用
  `AxisymmetricFieldProblem`/`TimeHarmonicAxisymmetricSolver` 后发布世界场，不走任何命令。

## 当前限制

- 显示的是已注册场；没有线圈/电极方块时不会凭空出现场，模式开启后 HUD 会提示无场。
- 仅显示 B 与 E 的场线；不显示电流密度、电荷密度或坡印廷矢量。
- 场线强度颜色是**本通道本次采样的相对强度**，不是跨时刻、跨场源的绝对标尺；HUD 的
  `|B|` / `|E|` 才是绝对数值。
- 在途更新是离散刷新（约 4 Hz），不是每帧插值；快转视角时能看到一次刷新跳变。
- 场源只存在内存注册表里，退出/重启世界后消失；需要再拿一个场线圈右键放置。
- 不改变游戏世界：纯客户端叠加，不影响方块/碰撞/存档。
