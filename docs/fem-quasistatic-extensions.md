# 准静态与频域 FEM 扩展

实现参考：

- [OpenCFS Electric Flow PDE](https://opencfs.gitlab.io/userdocu/PDEExplanations/Singlefield/ElectricFlowPDE/)：
  `−∇·(σ∇φ)=0`、`E=−∇φ`、`J=σE`、焦耳功率密度 `σ|E|²`。
- [OpenCFS Electrostatic PDE](https://opencfs.gitlab.io/userdocu/PDEExplanations/Singlefield/ElectrostaticPDE/)：
  等势约束和总电荷约束的物理含义。
- [OpenCFS Magnetic PDE](https://opencfs.gitlab.io/userdocu/PDEExplanations/Singlefield/MagneticPDE/)：
  Weyl 规范 A 型式、`E=−jωA`、`J_eddy=σE`、OpenCFS 的谐波/瞬态设置。

## 1. 浮置导体（静电）

类：`FloatingElectrostaticProblem`、`FloatingElectrostaticSolver`、
`FloatingElectrostaticSolution`。

静电导体的电势是未知等势值 `V_i`，总电荷 Qi 被约束为目标值。求解利用线性叠加：

```
Qi(V) = Qi(0) + sum_j C_ij V_j,   C_ij = dQi/dV_j
```

`C_ij` 和 `Qi(0)` 通过现有 `ElectricPotentialSolver` 的若干 Dirichlet 解得到，随后解小规模
线性约束方程 `C V = Q_target - Q0`。输出包含最终场、浮置电势、实际电荷和电容响应矩阵。

验证：

- 双极板间中置中性浮置板：电势 0.5 V，电荷约 0，C00=5.96492653e-12 F。
- 给同一浮置板固定总电荷 1e-12 C：浮置电势 0.66764666 V，最终电荷
  1.00000000e-12 C；整个系统总电荷为 0。

限制：至少一个固定电势参考电极；浮置区域不得与固定电极重叠，体积体电荷不能直接指定到
导体内部（与现有静电求解器一致）；还没有非线性、各向异性或频变介电常数。

## 2. 稳恒电流场

类：`ElectricCurrentProblem`、`ElectricCurrentSolver`、`ElectricCurrentSolution`。

三维体素有限体积离散：

```
∇·(σ∇φ) = 0,   E = −∇φ,   J = σE
```

支持固定电压电极，以及“浮置等势电极 + 总注入电流”约束。浮置电极使用电流响应矩阵：

```
I_i = I_i0 + sum_j G_ij V_j
```

无电流的浮置电极使用 `netCurrent=0`。σ=0 的单元被绝缘处理；与任何电极都不相连的孤立导体
区域不参与电流网络。

验证：

- 均匀电导 σ=1e5 S/m、长 0.95 m、面积 0.16 m² 的 1D 导电板：端子电流和功率均为
  1.68421053e4 A/W（解析值相同），电阻 R=L/(σA)，Jx=σV/L。
- 浮置板在对称串联中保持 0.5 V，净电流约 0；电极间给定 1 A 注入时，浮置电极电势
  0.140625 V，注入电流 1.00000000 A，两个接地端各流出约 0.5 A，功率等于 V×I。

限制：线性各向同性 σ、静态；没有电化学、温度依赖、接触电阻、离子输运或非线性 σ。

## 3. 时谐轴对称 A 型式（涡流、感应 E、交流阻抗）

类：`TimeHarmonicAxisymmetricSolver`、`TimeHarmonicAxisymmetricSolution`。

在轴对称几何中取 `A = A_phi(r,z) e_phi`，采用 OpenCFS 的 Weyl 规范 A 型式：

```
curl(nu curl A) + jωσA = J_imp
B = curl A
E_ind = −jωA
J_eddy = σE_ind
```

边界使用 `A_phi=0`（`B·n=0`）。导体区域通过
`AxisymmetricFieldProblem.Builder.conductor(radialMin, radialMax, zMin, zMax, sigma)` 指定；
铜等材料的磁导率区域仍由 `ironCylinder` 指定，两者可重叠。离散矩阵为
`K + jωMσ`，RHS 沿用原励磁电流片。实/虚部被组成 `2N` 实块系统，使用带 2×2 块 Jacobi
预处理的 BiCGSTAB 求解。

输出：

- `sampleB`、`sampleH`、`sampleA`（均为复数相量）；
- `sampleE`：感应电场 `−jωA`；`sampleJEddy`：`σE`；
- `eddyLossWatts()`：峰值相量下时间平均焦耳损耗；
- `complexPower()`：激励源的复功率 S=P+jQ；
- `complexImpedance(I_peak)=2S/I_peak²`；
- `converged()`、`iterations()`、`residual()`。

相量约定：`Re{X̂ e^{jωt}}`；`complexImpedance` 的 `I_peak` 应是同时缩放所有励磁电流片的同一个
峰值电流幅值（单端口情形）。

验证（峰值电流 10 A）：

- 无导体、f=1 kHz：Z=j 2.90745132e3 Ω，等于 jωL_static（相对差约 1.1e-6）；损耗为 0。
- 半径 0.2 m 的 σ=1e5 S/m 导体芯、f=100 Hz：平均涡流损耗 690.8434 W，复功率
  S=690.8434+j14239.45 VA，Z=13.81687+j284.7891 Ω；
  满足 `Re(S)=损耗` 且 `Re(Z)=2P/I_peak²`。
- 5→10 Hz：损耗比 3.993856（低频 ω² 律）。
- 10 Hz 时导体内部 (r=0.1, z=0) 的 J_y/E_y 在实部和虚部均精确等于 σ=1e5，
  J 只有方位角分量；E 的虚部为 −jωA。
- 1 kHz 时导体芯中心 |Bz| 为空气情形的 0.1255，显示涡流对磁通的屏蔽。

限制：目前频域 A 型式仅轴对称（Aφ）、单频稳态、线性磁导率；没有瞬时时间域步进，没有
A-V 标量电势自由度以处理有源/浮置交流导体，也不含位移电流、全三维 A 型式、磁滞或温度。
