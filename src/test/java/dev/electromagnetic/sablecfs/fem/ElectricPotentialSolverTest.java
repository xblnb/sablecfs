package dev.electromagnetic.sablecfs.fem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ElectricPotentialSolverTest {

    private static VoxelGrid plateGrid() {
        return VoxelGrid.rectangular(0.0, 0.0, 0.0, 0.5, 0.2, 0.2, 0.025, 0, 1.0);
    }

    @Test
    void parallelPlatePotentialFieldChargeAndEnergyAgree() {
        final VoxelGrid grid = plateGrid();
        final ElectricPotentialProblem problem = ElectricPotentialProblem.builder()
                .grid(grid)
                .permittivity(1.0)
                .terminal("high", 1.0, (i, j, k) -> i == 0)
                .terminal("low", 0.0, (i, j, k) -> i == grid.nx() - 1)
                .build();

        final ElectricPotentialSolution solution = new ElectricPotentialSolver(problem).solve();
        assertTrue(solution.converged(), "iterations=" + solution.iterations()
                + " residual=" + solution.residual());

        final double gap = grid.centreX(grid.nx() - 1) - grid.centreX(0);
        final double area = (grid.maxY() - grid.minY()) * (grid.maxZ() - grid.minZ());
        final double expectedCharge = EmConstants.EPSILON_0 * area / gap;
        assertEquals(expectedCharge, solution.terminalCharge(0), expectedCharge * 1.0e-7);
        assertEquals(-expectedCharge, solution.terminalCharge(1), expectedCharge * 1.0e-7);
        assertEquals(0.5, solution.potentialAt(0.0, 0.0, 0.0), 1.0e-7);

        final double[] field = new double[3];
        solution.sampleE(0.0, 0.0, 0.0, field);
        assertEquals(1.0 / gap, field[0], 1.0e-7);
        assertEquals(0.0, field[1], 1.0e-7);
        assertEquals(0.0, field[2], 1.0e-7);
        assertEquals(0.5 * expectedCharge, solution.energyJoules(), expectedCharge * 1.0e-7);
    }

    @Test
    void volumeChargeIsBalancedByTerminalFlux() {
        final VoxelGrid grid = VoxelGrid.rectangular(0.0, 0.0, 0.0, 0.25, 0.1, 0.1, 0.05, 0, 1.0);
        final double rho = 1.0e-3;
        final double leftCentre = grid.centreX(0);
        final double rightCentre = grid.centreX(grid.nx() - 1);
        final ElectricPotentialProblem problem = ElectricPotentialProblem.builder()
                .grid(grid)
                .permittivity(1.0)
                .terminal("left", 0.0, (i, j, k) -> i == 0)
                .terminal("right", 0.0, (i, j, k) -> i == grid.nx() - 1)
                .chargeDensity((x, y, z) -> x > leftCentre && x < rightCentre ? rho : 0.0)
                .build();

        final ElectricPotentialSolution solution = new ElectricPotentialSolver(problem).solve();
        assertTrue(solution.converged());
        final double chargedVolume = (grid.nx() - 2) * grid.ny() * grid.nz()
                * grid.volume(1, 0, 0);
        final double expectedTotalCharge = -rho * chargedVolume;
        final double terminalTotal = solution.terminalCharge(0) + solution.terminalCharge(1);
        assertEquals(expectedTotalCharge, terminalTotal,
                Math.abs(expectedTotalCharge) * 1.0e-7);
        assertTrue(solution.potentialAt(0.0, 0.0, 0.0) > 0.0);
        assertTrue(solution.energyJoules() > 0.0);
    }

    @Test
    void rejectsInvalidTerminalAndMaterialDefinitions() {
        final VoxelGrid grid = VoxelGrid.rectangular(0.0, 0.0, 0.0, 0.2, 0.1, 0.1, 0.05, 0, 1.0);
        assertThrows(IllegalArgumentException.class,
                () -> ElectricPotentialProblem.builder().grid(grid).build());
        assertThrows(IllegalArgumentException.class,
                () -> ElectricPotentialProblem.builder().grid(grid).permittivity(0.0));
        assertThrows(IllegalArgumentException.class,
                () -> ElectricPotentialProblem.builder().grid(grid)
                        .terminal("missing", 1.0, (i, j, k) -> false).build());
        assertThrows(IllegalArgumentException.class,
                () -> ElectricPotentialProblem.builder().grid(grid)
                        .terminal("a", 1.0, (i, j, k) -> i == 0)
                        .terminal("b", 0.0, (i, j, k) -> i == 0).build());
    }
}
