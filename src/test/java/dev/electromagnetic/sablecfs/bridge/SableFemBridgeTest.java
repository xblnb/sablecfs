package dev.electromagnetic.sablecfs.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.electromagnetic.sablecfs.fem.UniformMagneticFieldSource;
import dev.electromagnetic.sablecfs.fem.VoxelFemSolver;
import dev.electromagnetic.sablecfs.fem.VoxelFieldProblem;
import dev.electromagnetic.sablecfs.fem.VoxelGrid;
import dev.electromagnetic.sablecfs.mesh.AabbSolid;
import dev.electromagnetic.sablecfs.mesh.Box3d;
import java.util.List;
import org.junit.jupiter.api.Test;

class SableFemBridgeTest {

    @Test
    void collisionBoxesProduceASolvableCentredProblem() {
        final AabbSolid solid = AabbSolid.fromBoxes(List.of(
                new Box3d(-0.5, -0.25, -0.5, 0.5, 0.25, 0.5)));
        final VoxelFieldProblem problem = SableFemBridge.buildProblem(
                solid,
                UniformMagneticFieldSource.fromFluxDensity(0.0, 0.0, 0.1),
                1000.0,
                0.0);

        assertEquals(0.0, problem.centreX());
        assertEquals(0.0, problem.centreY());
        assertEquals(0.0, problem.centreZ());
        assertEquals(1, problem.lookup().materialAt(0.0, 0.0, 0.0));
        assertEquals(0, problem.lookup().materialAt(0.8, 0.0, 0.0));

        final VoxelGrid grid = problem.buildGrid();
        final int unknowns = (grid.nx() - 2) * (grid.ny() - 2) * (grid.nz() - 2);
        assertTrue(unknowns >= 512 && unknowns <= 40000);

        final VoxelFemSolver.Result result = new VoxelFemSolver(problem).solve();
        assertTrue(result.converged());
        assertNotNull(result.solution());
        final double[] field = new double[3];
        result.solution().sampleB(0.0, 0.0, 0.0, field);
        assertTrue(Double.isFinite(field[2]) && field[2] > 0.1,
                "centre flux density was " + field[2]);
    }
}
