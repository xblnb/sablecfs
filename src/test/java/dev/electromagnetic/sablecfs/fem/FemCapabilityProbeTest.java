package dev.electromagnetic.sablecfs.fem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.electromagnetic.sablecfs.bridge.ElectricForceMath;
import dev.electromagnetic.sablecfs.bridge.ForceMath;
import dev.electromagnetic.sablecfs.mesh.AabbSolid;
import dev.electromagnetic.sablecfs.mesh.Box3d;
import java.util.List;
import org.junit.jupiter.api.Test;

class FemCapabilityProbeTest {

    private static VoxelGrid plateGrid() {
        return VoxelGrid.rectangular(0.0, 0.0, 0.0, 0.5, 0.2, 0.2, 0.025, 0, 1.0);
    }

    private static ElectricPotentialSolution solvePlate(final VoxelGrid grid,
                                                        final ElectricPotentialProblem.Builder builder) {
        final ElectricPotentialProblem problem = builder
                .grid(grid)
                .terminal("high", 1.0, (i, j, k) -> i == 0)
                .terminal("low", 0.0, (i, j, k) -> i == grid.nx() - 1)
                .build();
        final ElectricPotentialSolution result = new ElectricPotentialSolver(problem).solve();
        assertTrue(result.converged(), "iterations=" + result.iterations());
        return result;
    }

    @Test
    void homogeneousDielectricScalesCapacitanceExactly() {
        final VoxelGrid grid = plateGrid();
        final ElectricPotentialSolution vacuum = solvePlate(grid,
                ElectricPotentialProblem.builder().permittivity(1.0));
        final ElectricPotentialSolution dielectric = solvePlate(grid,
                ElectricPotentialProblem.builder().permittivity(4.0));
        final double ratio = dielectric.terminalCharge(0) / vacuum.terminalCharge(0);
        System.out.printf("PROBE dielectric_ratio=%.8f energy_ratio=%.8f%n",
                ratio, dielectric.energyJoules() / vacuum.energyJoules());
        assertEquals(4.0, ratio, 1.0e-6);
        assertEquals(4.0, dielectric.energyJoules() / vacuum.energyJoules(), 1.0e-6);
    }

    @Test
    void layeredDielectricMatchesSeriesCapacitance() {
        final VoxelGrid grid = plateGrid();
        final ElectricPotentialProblem.Builder layered = ElectricPotentialProblem.builder()
                .permittivityLookup((x, y, z) -> x >= 0.0 ? 4.0 : 1.0);
        final ElectricPotentialSolution solution = solvePlate(grid, layered);
        final ElectricPotentialSolution vacuum = solvePlate(grid,
                ElectricPotentialProblem.builder().permittivity(1.0));
        double seriesDenominator = 0.0;
        for (int i = 0; i < grid.nx() - 1; i++) {
            final double left = grid.centreX(i) >= 0.0 ? 4.0 : 1.0;
            final double right = grid.centreX(i + 1) >= 0.0 ? 4.0 : 1.0;
            seriesDenominator += 0.5 * grid.widthX(i) / left
                    + 0.5 * grid.widthX(i + 1) / right;
        }
        final double area = (grid.maxY() - grid.minY()) * (grid.maxZ() - grid.minZ());
        final double expected = EmConstants.EPSILON_0 * area / seriesDenominator;
        final double ratio = solution.terminalCharge(0) / vacuum.terminalCharge(0);
        System.out.printf("PROBE layered_charge=%.8e expected=%.8e vacuum_ratio=%.8f%n",
                solution.terminalCharge(0), expected, ratio);
        assertEquals(expected, solution.terminalCharge(0), expected * 1.0e-6);
        assertEquals(1.6, ratio, 1.0e-5);
    }

    @Test
    void electrostaticForcePointsTowardNearestGroundWall() {
        final VoxelGrid grid = VoxelGrid.rectangular(0.0, 0.0, 0.0, 0.5, 0.3, 0.3, 0.05, 0, 1.0);
        final ElectricPotentialProblem problem = ElectricPotentialProblem.builder()
                .grid(grid)
                .permittivity(1.0)
                .terminal("ground", 0.0, (i, j, k) ->
                        i == 0 || i == grid.nx() - 1
                                || j == 0 || j == grid.ny() - 1
                                || k == 0 || k == grid.nz() - 1)
                .terminal("probe", 1.0, (i, j, k) ->
                        i >= 5 && i <= 6 && j >= 5 && j <= 6 && k >= 5 && k <= 6)
                .build();
        final ElectricPotentialSolution solution = new ElectricPotentialSolver(problem).solve();
        assertTrue(solution.converged());
        final AabbSolid body = AabbSolid.fromBoxes(List.of(
                new Box3d(-0.25, -0.05, -0.05, -0.15, 0.05, 0.05)));
        final ForceMath.ForceTorque force = ElectricForceMath.measure(body, solution, -0.2, 0.0, 0.0);
        System.out.printf("PROBE electric_force fx=%.8e fy=%.8e fz=%.8e%n",
                force.forceX(), force.forceY(), force.forceZ());
        assertTrue(force.isFinite());
        assertTrue(force.forceX() < 0.0, "forceX=" + force.forceX());
    }

    @Test
    void helmholtzPairMatchesFiniteSheetAnalyticField() {
        final double radius = 0.4;
        final double halfLength = 0.02;
        final double turns = 500.0;
        final double current = 1.0;
        final double axialOffset = 0.2;
        final AxisymmetricFieldProblem problem = AxisymmetricFieldProblem.builder()
                .coil(radius, halfLength, turns, current, +axialOffset)
                .coil(radius, halfLength, turns, current, -axialOffset)
                .grid(80, 160)
                .build();
        final AxisymmetricFemSolver.Result result = new AxisymmetricFemSolver(problem).solve();
        assertTrue(result.converged());
        final double[] field = new double[3];
        result.solution().sampleB(0.0, 0.0, 0.0, field);
        final double surfaceCurrent = turns * current / (2.0 * halfLength);
        double expected = 0.0;
        for (final double centre : new double[]{+axialOffset, -axialOffset}) {
            final double z1 = -centre - halfLength;
            final double z2 = -centre + halfLength;
            expected += EmConstants.MU_0 * surfaceCurrent * 0.5
                    * (z2 / Math.sqrt(radius * radius + z2 * z2)
                    - z1 / Math.sqrt(radius * radius + z1 * z1));
        }
        System.out.printf("PROBE helmholtz_B=%.8e expected=%.8e relative=%.5f%n",
                field[2], expected, Math.abs(field[2] - expected) / expected);
        assertEquals(expected, field[2], expected * 0.02);
        assertEquals(0.0, field[0], Math.abs(expected) * 0.02);
    }

    @Test
    void permeableCoreRaisesInductance() {
        final AxisymmetricFieldProblem air = AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0).grid(60, 120).build();
        final AxisymmetricFieldProblem cored = AxisymmetricFieldProblem.builder()
                .coil(0.4, 0.5, 1000.0, 10.0, 0.0)
                .ironCylinder(0.0, 0.2, -0.4, 0.4, 200.0)
                .grid(60, 120).build();
        final AxisymmetricFemSolver.Result airResult = new AxisymmetricFemSolver(air).solve();
        final AxisymmetricFemSolver.Result coredResult = new AxisymmetricFemSolver(cored).solve();
        assertTrue(airResult.converged());
        assertTrue(coredResult.converged());
        final double airInductance = airResult.solution().inductanceHenries(10.0);
        final double coredInductance = coredResult.solution().inductanceHenries(10.0);
        System.out.printf("PROBE inductance air=%.8e cored=%.8e ratio=%.4f%n",
                airInductance, coredInductance, coredInductance / airInductance);
        assertTrue(coredInductance > airInductance * 1.5);
    }

    @Test
    void magneticCoreAttractionFromEnergyDerivative() {
        double energyMinus = 0.0;
        double energyPlus = 0.0;
        for (final double shift : new double[]{-0.05, 0.05}) {
            final AxisymmetricFieldProblem problem = AxisymmetricFieldProblem.builder()
                    .coil(0.4, 0.4, 500.0, 10.0, 0.0)
                    .ironCylinder(0.0, 0.15, 0.45 + shift, 0.95 + shift, 500.0)
                    .grid(80, 160).build();
            final AxisymmetricFemSolver.Result result = new AxisymmetricFemSolver(problem).solve();
            assertTrue(result.converged());
            if (shift < 0.0) {
                energyMinus = result.solution().energyJoules();
            } else {
                energyPlus = result.solution().energyJoules();
            }
        }
        final double forceFromEnergy = (energyPlus - energyMinus) / 0.1;
        System.out.printf("PROBE energy_derivative_force=%.6f N%n", forceFromEnergy);
        assertTrue(forceFromEnergy < 0.0);
    }

    @Test
    void softIronSphereSaturatesWithExplicitOuterIterationBudget() {
        final MagneticFieldSource source = UniformMagneticFieldSource.fromFluxDensity(0.0, 0.0, 0.1);
        final VoxelFieldProblem linearProblem = VoxelFieldProblem.builder()
                .source(source).material(1.0, 0.0).material(1000.0, 0.0)
                .materialLookup((x, y, z) -> x * x + y * y + z * z <= 0.4 * 0.4 ? 1 : 0)
                .fineRegion(0.45, 0.05).targetUnknowns(32000).outerSides(6).build();
        final VoxelFieldProblem saturatedProblem = VoxelFieldProblem.builder()
                .source(source).material(1.0, 0.0).material(1000.0, 0.20)
                .materialLookup((x, y, z) -> x * x + y * y + z * z <= 0.4 * 0.4 ? 1 : 0)
                .fineRegion(0.45, 0.05).targetUnknowns(32000).outerSides(6).build();
        final VoxelFemSolver.Result linear = new VoxelFemSolver(linearProblem).solve();
        final VoxelFemSolver.Result saturated = new VoxelFemSolver(saturatedProblem)
                .solve(VoxelFemSolver.DEFAULT_TOLERANCE, 5000, 100);
        assertTrue(linear.converged());
        assertTrue(saturated.converged());
        final double[] linearB = new double[3];
        final double[] saturatingB = new double[3];
        linear.solution().sampleB(0.0, 0.0, 0.0, linearB);
        saturated.solution().sampleB(0.0, 0.0, 0.0, saturatingB);
        System.out.printf("PROBE sphere_B linear=%.6f T saturated=%.6f T outer_iters=%d%n",
                linearB[2], saturatingB[2], saturated.nonlinearIterations());
        assertTrue(saturated.nonlinearIterations() > VoxelFemSolver.DEFAULT_NONLINEAR_ITERATIONS);
        assertTrue(saturatingB[2] < linearB[2] * 0.8);
        assertTrue(saturatingB[2] > 0.0);
    }

    private static MagneticFieldSource zeroNonCurlFreeSource() {
        return new MagneticFieldSource() {
            @Override
            public void sampleH(final double x, final double y, final double z, final double[] out) {
                out[0] = 0.0;
                out[1] = 0.0;
                out[2] = 0.0;
            }
        };
    }

    @Test
    void permanentMagnetProducesARemanentFieldInVectorPotentialMode() {
        final VoxelFieldProblem problem = VoxelFieldProblem.builder()
                .source(zeroNonCurlFreeSource()).material(1.0, 0.0)
                .magnetisation((x, y, z, out) -> {
                    final boolean inside = Math.abs(x) <= 0.2 && Math.abs(y) <= 0.2 && Math.abs(z) <= 0.2;
                    out[0] = 0.0;
                    out[1] = 0.0;
                    out[2] = inside ? 1.0e5 : 0.0;
                })
                .fineRegion(0.35, 0.05).targetUnknowns(16000).build();
        final VoxelFemSolver.Result result = new VoxelFemSolver(problem).solve();
        assertTrue(result.converged());
        final double[] centre = new double[3];
        final double[] outside = new double[3];
        result.solution().sampleB(0.0, 0.0, 0.0, centre);
        result.solution().sampleB(0.0, 0.0, 0.3, outside);
        System.out.printf("PROBE remanence centre_Bz=%.6f T outside_Bz=%.6f T%n",
                centre[2], outside[2]);
        assertTrue(centre[2] > 0.01);
        assertTrue(outside[2] > 0.0);
    }

    private static final class DipoleSource implements CurlFreeMagneticFieldSource {
        private final double moment;

        private DipoleSource(final double moment) {
            this.moment = moment;
        }

        @Override
        public void sampleH(final double x, final double y, final double z, final double[] out) {
            final double r2 = x * x + y * y + z * z;
            final double r = Math.sqrt(r2);
            final double denominator = 4.0 * Math.PI * r2 * r2 * r;
            out[0] = 3.0 * moment * z * x / denominator;
            out[1] = 3.0 * moment * z * y / denominator;
            out[2] = (3.0 * moment * z * z - moment * r2) / denominator;
        }

        @Override
        public double potentialAt(final double x, final double y, final double z) {
            final double r = Math.sqrt(x * x + y * y + z * z);
            return moment * z / (4.0 * Math.PI * r * r * r);
        }
    }

    @Test
    void softMagneticSphereIsAttractedTowardMagneticDipole() {
        final VoxelFieldProblem problem = VoxelFieldProblem.builder()
                .source(new DipoleSource(5.4e4))
                .material(1.0, 0.0).material(1000.0, 0.0)
                .materialLookup((x, y, z) ->
                        x * x + y * y + (z - 0.7) * (z - 0.7) <= 0.22 * 0.22 ? 1 : 0)
                .centre(0.0, 0.0, 0.8)
                .fineRegion(0.36, 0.36, 0.45, 0.05)
                .targetUnknowns(24000).outerSides(3).outerGrowth(1.2).build();
        final VoxelFemSolver.Result result = new VoxelFemSolver(problem).solve();
        assertTrue(result.converged());
        final double[] force = new double[3];
        final double[] torque = new double[3];
        result.solution().bodyForceAndTorque(
                new double[]{-0.3, -0.3, 0.37, 0.3, 0.3, 1.03},
                new double[]{0.0, 0.0, 0.7}, force, torque);
        System.out.printf("PROBE dipole_force=(%.5e, %.5e, %.5e) N%n",
                force[0], force[1], force[2]);
        assertTrue(Double.isFinite(force[2]));
        assertTrue(force[2] < 0.0, "expected attraction toward z=0, got Fz=" + force[2]);
    }
}
