package dev.electromagnetic.sablecfs.fem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FloatingChargeAndCurrentTest {

    private static VoxelGrid grid() {
        return VoxelGrid.rectangular(0.0, 0.0, 0.0, 0.5, 0.2, 0.2, 0.025, 0, 1.0);
    }

    @Test
    void neutralFloatingPlateSitsAtMidPotential() {
        final VoxelGrid g = grid();
        final FloatingElectrostaticProblem problem = FloatingElectrostaticProblem.builder()
                .grid(g).permittivity(1.0)
                .fixed("high", 1.0, (i, j, k) -> i == 0)
                .fixed("low", 0.0, (i, j, k) -> i == g.nx() - 1)
                .floating("plate", 0.0, (i, j, k) -> i == 19 || i == 20)
                .build();
        final FloatingElectrostaticSolution solution = new FloatingElectrostaticSolver(problem).solve();
        assertTrue(solution.converged());
        System.out.printf("PROBE floating_neutral_V=%.8f Q=%.8e C=%.8e%n",
                solution.floatingVoltage(0), solution.floatingCharge(0),
                solution.capacitanceEntry(0, 0));
        assertEquals(0.5, solution.floatingVoltage(0), 1.0e-8);
        assertEquals(0.0, solution.floatingCharge(0), 1.0e-18);
        assertTrue(solution.capacitanceEntry(0, 0) > 0.0);
    }

    @Test
    void fixedTotalChargeSetsFloatingPotential() {
        final VoxelGrid g = grid();
        final double targetCharge = 1.0e-12;
        final FloatingElectrostaticProblem problem = FloatingElectrostaticProblem.builder()
                .grid(g).permittivity(1.0)
                .fixed("high", 1.0, (i, j, k) -> i == 0)
                .fixed("low", 0.0, (i, j, k) -> i == g.nx() - 1)
                .floating("plate", targetCharge, (i, j, k) -> i == 19 || i == 20)
                .build();
        final FloatingElectrostaticSolution solution = new FloatingElectrostaticSolver(problem).solve();
        assertTrue(solution.converged());
        System.out.printf("PROBE floating_charged_V=%.8f Qfinal=%.8e%n",
                solution.floatingVoltage(0), solution.floatingCharge(0));
        assertTrue(solution.floatingVoltage(0) > 0.5);
        assertEquals(targetCharge, solution.floatingCharge(0), targetCharge * 1.0e-8);
        final double total = solution.field().terminalCharge(0) + solution.field().terminalCharge(1)
                + solution.floatingCharge(0);
        assertEquals(0.0, total, 1.0e-20);
    }

    @Test
    void uniformConductorSlabObeysOhmsLawAndJoulePower() {
        final VoxelGrid g = VoxelGrid.rectangular(0.0, 0.0, 0.0, 0.5, 0.2, 0.2, 0.05, 0, 1.0);
        final double sigma = 1.0e5;
        final ElectricCurrentProblem problem = ElectricCurrentProblem.builder()
                .grid(g).conductivity(sigma)
                .fixed("high", 1.0, (i, j, k) -> i == 0)
                .fixed("low", 0.0, (i, j, k) -> i == g.nx() - 1)
                .build();
        final ElectricCurrentSolution solution = new ElectricCurrentSolver(problem).solve();
        assertTrue(solution.converged());
        final double length = g.centreX(g.nx() - 1) - g.centreX(0);
        final double area = (g.maxY() - g.minY()) * (g.maxZ() - g.minZ());
        final double expectedCurrent = sigma * area / length;
        System.out.printf("PROBE current=%.8e expected=%.8e power=%.8e%n",
                solution.electrodeCurrent(0), expectedCurrent, solution.powerWatts());
        assertEquals(expectedCurrent, solution.electrodeCurrent(0), expectedCurrent * 1.0e-8);
        assertEquals(-expectedCurrent, solution.electrodeCurrent(1), expectedCurrent * 1.0e-8);
        assertEquals(expectedCurrent, solution.powerWatts(), expectedCurrent * 1.0e-8);
        assertEquals(length / (sigma * area), solution.resistanceOhms(0, 1), 1.0e-11);
        final double[] currentDensity = new double[3];
        solution.sampleJ(0.0, 0.0, 0.0, currentDensity);
        assertEquals(sigma / length, currentDensity[0], sigma / length * 1.0e-6);
        assertEquals(0.0, currentDensity[1], 1.0e-8);
        assertEquals(0.0, currentDensity[2], 1.0e-8);
    }

    @Test
    void floatingCurrentElectrodeEnforcesNetCurrent() {
        final VoxelGrid g = VoxelGrid.rectangular(0.0, 0.0, 0.0, 0.5, 0.2, 0.2, 0.05, 0, 1.0);
        final ElectricCurrentProblem problem = ElectricCurrentProblem.builder()
                .grid(g).conductivity(10.0)
                .fixed("left", 0.0, (i, j, k) -> i == 0)
                .fixed("right", 0.0, (i, j, k) -> i == g.nx() - 1)
                .floating("driver", 1.0, (i, j, k) -> i == 9 || i == 10)
                .build();
        final ElectricCurrentSolution solution = new ElectricCurrentSolver(problem).solve();
        assertTrue(solution.converged());
        System.out.printf("PROBE floating_driver_V=%.8f If=%.8e Ig=%.8e+%.8e%n",
                solution.floatingVoltage(0), solution.floatingCurrent(0),
                solution.electrodeCurrent(0), solution.electrodeCurrent(1));
        assertEquals(1.0, solution.floatingCurrent(0), 1.0e-7);
        assertTrue(solution.floatingVoltage(0) > 0.0);
        assertEquals(0.0, solution.electrodeCurrent(0) + solution.electrodeCurrent(1)
                + solution.floatingCurrent(0), 1.0e-7);
        assertEquals(solution.floatingVoltage(0) * solution.floatingCurrent(0),
                solution.powerWatts(), 1.0e-7);
    }

    @Test
    void zeroNetCurrentFloatingPlateStaysAtHalfPotentialInSeries() {
        final VoxelGrid g = VoxelGrid.rectangular(0.0, 0.0, 0.0, 0.5, 0.2, 0.2, 0.05, 0, 1.0);
        final ElectricCurrentProblem problem = ElectricCurrentProblem.builder()
                .grid(g).conductivity(10.0)
                .fixed("high", 1.0, (i, j, k) -> i == 0)
                .fixed("low", 0.0, (i, j, k) -> i == g.nx() - 1)
                .floating("plate", 0.0, (i, j, k) -> i == 9 || i == 10)
                .build();
        final ElectricCurrentSolution solution = new ElectricCurrentSolver(problem).solve();
        assertTrue(solution.converged());
        System.out.printf("PROBE floating_series_V=%.8f If=%.8e I=%.8e%n",
                solution.floatingVoltage(0), solution.floatingCurrent(0),
                solution.electrodeCurrent(0));
        assertEquals(0.5, solution.floatingVoltage(0), 1.0e-8);
        assertEquals(0.0, solution.floatingCurrent(0), 1.0e-9);
        assertEquals(solution.electrodeCurrent(0) * 1.0, solution.powerWatts(),
                Math.abs(solution.powerWatts()) * 1.0e-8);
    }
}
