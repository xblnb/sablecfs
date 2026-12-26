package dev.electromagnetic.sablecfs.bridge;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.electromagnetic.sablecfs.fem.ElectricPotentialProblem;
import dev.electromagnetic.sablecfs.fem.ElectricPotentialSolution;
import dev.electromagnetic.sablecfs.fem.ElectricPotentialSolver;
import dev.electromagnetic.sablecfs.fem.VoxelGrid;
import dev.electromagnetic.sablecfs.mesh.AabbSolid;
import dev.electromagnetic.sablecfs.mesh.Box3d;
import java.util.List;
import org.junit.jupiter.api.Test;

class ElectricForceMathTest {

    @Test
    void symmetricChargedCubeHasNoNetElectricForceOrTorque() {
        final VoxelGrid grid = VoxelGrid.rectangular(0.0, 0.0, 0.0, 0.5, 0.5, 0.5, 0.1, 0, 1.0);
        final ElectricPotentialProblem problem = ElectricPotentialProblem.builder()
                .grid(grid)
                .permittivity(1.0)
                .terminal("ground", 0.0, (i, j, k) ->
                        i == 0 || i == grid.nx() - 1
                                || j == 0 || j == grid.ny() - 1
                                || k == 0 || k == grid.nz() - 1)
                .terminal("conductor", 1.0, (i, j, k) ->
                        i >= 4 && i <= 5 && j >= 4 && j <= 5 && k >= 4 && k <= 5)
                .build();
        final ElectricPotentialSolution solution = new ElectricPotentialSolver(problem).solve();
        assertTrue(solution.converged());
        assertTrue(solution.terminalCharge(1) > 0.0);

        final AabbSolid body = AabbSolid.fromBoxes(List.of(
                new Box3d(-0.25, -0.25, -0.25, 0.25, 0.25, 0.25)));
        final ForceMath.ForceTorque forceTorque = ElectricForceMath.measure(
                body, solution, 0.0, 0.0, 0.0);
        assertTrue(forceTorque.isFinite());
        final double force = Math.sqrt(
                forceTorque.forceX() * forceTorque.forceX()
                        + forceTorque.forceY() * forceTorque.forceY()
                        + forceTorque.forceZ() * forceTorque.forceZ());
        final double torque = Math.sqrt(
                forceTorque.torqueX() * forceTorque.torqueX()
                        + forceTorque.torqueY() * forceTorque.torqueY()
                        + forceTorque.torqueZ() * forceTorque.torqueZ());
        assertTrue(force < 1.0e-9, "force=" + force);
        assertTrue(torque < 1.0e-9, "torque=" + torque);
    }

    @Test
    void terminalRuleValidatesItsParameters() {
        assertThrows(IllegalArgumentException.class,
                () -> new ElectricTerminalRule("", 1.0, id -> true));
        assertThrows(IllegalArgumentException.class,
                () -> new ElectricTerminalRule("ground", Double.NaN, id -> true));
        assertThrows(IllegalArgumentException.class,
                () -> ElectricTerminalRule.ofBlocks("ground", 0.0));
        assertThrows(NullPointerException.class,
                () -> new ElectricTerminalRule("ground", 0.0, null));
    }
}
