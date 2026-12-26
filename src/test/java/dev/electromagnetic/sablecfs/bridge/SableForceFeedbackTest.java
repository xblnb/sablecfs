package dev.electromagnetic.sablecfs.bridge;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.electromagnetic.sablecfs.fem.UniformMagneticFieldSource;
import dev.electromagnetic.sablecfs.fem.VoxelFemSolution;
import dev.electromagnetic.sablecfs.fem.VoxelFemSolver;
import dev.electromagnetic.sablecfs.fem.VoxelFieldProblem;
import dev.electromagnetic.sablecfs.mesh.AabbSolid;
import dev.electromagnetic.sablecfs.mesh.Box3d;
import java.util.List;
import org.junit.jupiter.api.Test;

class SableForceFeedbackTest {

    @Test
    void symmetricBoxHasFiniteNearZeroForceAndTorque() {
        final AabbSolid solid = AabbSolid.fromBoxes(List.of(
                new Box3d(-0.25, -0.25, -0.25, 0.25, 0.25, 0.25)));
        final VoxelFieldProblem problem = SableFemBridge.buildProblem(
                solid,
                UniformMagneticFieldSource.fromFluxDensity(0.0, 0.0, 0.1),
                1000.0,
                0.0);
        final VoxelFemSolver.Result result = new VoxelFemSolver(problem).solve();
        assertTrue(result.converged());

        final ForceMath.ForceTorque forceTorque = ForceMath.measureAt(
                solid, result.solution(), 0.0, 0.0, 0.0);
        assertTrue(forceTorque.isFinite());
        final double force = Math.sqrt(
                forceTorque.forceX() * forceTorque.forceX()
                        + forceTorque.forceY() * forceTorque.forceY()
                        + forceTorque.forceZ() * forceTorque.forceZ());
        final double torque = Math.sqrt(
                forceTorque.torqueX() * forceTorque.torqueX()
                        + forceTorque.torqueY() * forceTorque.torqueY()
                        + forceTorque.torqueZ() * forceTorque.torqueZ());
        assertTrue(force < 1.0e-3, "force=" + force + " torque=" + torque);
        assertTrue(torque < 1.0e-3, "force=" + force + " torque=" + torque);
    }

    @Test
    void rejectsInvalidImpulseParameters() {
        final ForceMath.ForceTorque valid = new ForceMath.ForceTorque(1, 2, 3, 4, 5, 6);
        assertNull(ForceMath.impulseForStep(valid, 0.0));
        assertNull(ForceMath.impulseForStep(valid, Double.NaN));
        assertNull(ForceMath.impulseForStep(
                new ForceMath.ForceTorque(Double.NaN, 0, 0, 0, 0, 0), 0.05));
        assertNull(ForceMath.fromArrays(new double[3], new double[2]));
        assertNull(ForceMath.fromArrays(
                new double[]{Double.POSITIVE_INFINITY, 0, 0}, new double[3]));
    }
}
