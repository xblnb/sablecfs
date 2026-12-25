package dev.electromagnetic.sablecfs.fem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VoxelFemSolverTest {

    private static VoxelFieldProblem sphereProblem(double spacing, int targetUnknowns) {
        MagneticFieldSource source = UniformMagneticFieldSource.fromFluxDensity(0.0, 0.0, 0.1);
        return VoxelFieldProblem.builder()
                .source(source)
                .material(1.0, 0.0)
                .material(1000.0, 0.0)
                .materialLookup((x, y, z) -> x * x + y * y + z * z <= 0.4 * 0.4 ? 1 : 0)
                .fineRegion(0.45, spacing)
                .targetUnknowns(targetUnknowns)
                .outerSides(6)
                .build();
    }

    @Test
    void permeableSphereShowsDemagnetisation() {
        VoxelFemSolver.Result result = new VoxelFemSolver(sphereProblem(0.05, 32000)).solve();
        assertTrue(result.converged());
        assertNotNull(result.solution());
        double[] field = new double[3];
        result.solution().sampleB(0.0, 0.0, 0.0, field);
        double expected = 3.0 * 1000.0 / 1002.0 * 0.1;
        assertEquals(expected, field[2], expected * 0.10);
    }

    @Test
    void symmetricSphereFeelsNoNetForce() {
        VoxelFemSolver.Result result = new VoxelFemSolver(sphereProblem(0.05, 32000)).solve();
        assertTrue(result.converged());
        assertNotNull(result.solution());
        double[] force = new double[3];
        double[] torque = new double[3];
        result.solution().bodyForceAndTorque(
                new double[]{-0.5, -0.5, -0.5, 0.5, 0.5, 0.5},
                new double[]{0.0, 0.0, 0.0}, force, torque);
        for (int axis = 0; axis < 3; axis++) {
            assertTrue(Math.abs(force[axis]) <= 1.0e-3,
                    "force[" + axis + "]=" + force[axis] + " torque[" + axis + "]=" + torque[axis]);
            assertTrue(Math.abs(torque[axis]) <= 1.0e-3,
                    "force[" + axis + "]=" + force[axis] + " torque[" + axis + "]=" + torque[axis]);
        }
    }
}
