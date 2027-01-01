# 求解器到运行时的桥接

## 统一场采样

`TimeHarmonicFieldView` 实现现有 `FieldSolution` 接口，把频率为 `ω`、相位为 `θ` 的复数解
转成瞬时实场：

```
x(t) = Re(x_hat exp(jθ)),  θ=ωt
```

- `sampleB` / `sampleH`：复数相量的实部；
- `sampleE` 和 `sampleInducedE`：`−jωA` 的实部；
- `energyJoules()`：峰值相量下的时间平均磁场能量；
- `fluxThroughDisc`：对实瞬时 B 做通量积分。

`SableFemRuntime.publishHarmonicField(level, id, harmonicSolution, phaseRadians)` 会创建该视图
并发布到 `SableFieldRegistry`；`publishWorldField` 可发布任意 `FieldSolution`。

## 子维度局部场与世界场

`SableFieldRegistry` 有两种场源：

- **局部场**：`publishLocal(snapshot, field)`。求解器的坐标是以碰撞盒包围盒中心为原点的
  居中 plot 坐标；采样时通过子维度当前 `logicalPose()` 把世界点转换到这个局部坐标，
  采样 B 后再把 B 向量旋转回世界坐标系。静态体素磁场在 `SableFemRuntime.solveMagnetic`
  成功后会自动发布。
- **世界场**：`publishWorld(level, id, field)` / 上面的 `publishHarmonicField`。求解器本身就是
  世界坐标，直接采样。

`sampleWorldB(level, x, y, z, out)` 会把该维度所有覆盖该点的场相加。
`hasMagneticField(level)` 只要该维度存在任意已发布磁场就返回 true。

## 电子枪

`ElectronGunRuntime.fire` 现在分两条路径：

1. 该维度有已发布场：`ElectronBeam.integrate` 用 RK4 在每一步采样 `sampleWorldB`，
   得到一般非均匀静磁场中的轨迹；
2. 没有任何已发布场：保留原来的解析均匀场 `0.20 mT +Y`，不改变旧玩法。

`ElectronBeam.integrate` 使用恒定速率参数化（静磁场不做功），返回与解析均匀场相同的
`Trajectory` 结构。相关文本会显示“B 场来自已注册 FEM 解”，不再误报固定的 0.20 mT。

## 子维度材料到新求解器

`SableQuasistaticBridge` 将 `SubLevelSnapshot`、`MaterialTable` 和方块规则映射到：

- `buildFloatingProblem(snapshot, materials, fixedTerminals, floatingChargeRules)`：
  使用材料 εr 作为介质，浮置导体和固定端子以高 εr 等势体表示；
- `buildCurrentProblem(snapshot, materials, fixedElectrodes, floatingCurrentRules)`：
  使用材料 σ 作为电导；电极方块强制至少 1e5 S/m 以确保端子接触导电。

规则：

- `ElectricTerminalRule`（已有）用于固定电势电极（电流桥接与浮置静电共用）；
- `FloatingChargeRule(name, totalChargeCoulombs, blockIds)` 用于静电浮置导体；
- `FloatingCurrentRule(name, netCurrentAmperes, blockIds)` 用于稳恒电流浮置电极。

`SableFemRuntime.submitFloatingElectric(...)` 会捕获子维度快照、构建浮置静电问题、异步求解，
并用最终等势场通过 `ElectricForceMath` 计算静电力后交给现有的物理反馈队列。
`submitElectric` 原有的固定电压路径保持不变。

`buildCurrentProblem` 目前只构建求解问题；结果通过 `ElectricCurrentSolver` 获取，尚未自动
触发机械力（稳恒电流本身也没有直接机械反馈）。

## 尚未接上的部分

- 游戏里还没有励磁线圈方块、固定端子方块或浮置端子方块，因此没有自动内容触发这些
  新求解路径；目前通过上述 Java API / 运行时方法注册和调用。
- 频域解不会自动由 Sable 物理 tick 提交；需要调用者创建 `AxisymmetricFieldProblem`、求解并
  `publishHarmonicField`。
- 注册表没有持久化：服务器重启、子维度重建或切换维度后需重新发布；旧局部场在子维度
  移除时会被跳过/清理。
- 电子枪只读取磁场的 B；时谐反力、感应电场对电子枪的加速/减速和浮置电荷充电尚未接入。
- 场上限和数值精度继承各求解器：频域为轴对称线性单频；静态体素磁场受网格和非线性
  `DEFAULT_NONLINEAR_ITERATIONS` 的限制。

已注册场也会被 `FieldVisionServer` 采样并送到游戏内场线叠加层；详见
[field-vision.md](field-vision.md)。
