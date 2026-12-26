package dev.electromagnetic.sablecfs.bridge;

import dev.electromagnetic.sablecfs.fem.VoxelFemSolution;
import dev.electromagnetic.sablecfs.mesh.AabbSolid;

import java.util.Objects;

/** Pure force measurement and Newton-second conversion in the centred plot-local frame. */
public final class ForceMath {
    // Two interpolation cell centres must stay in air, not only the surface itself.
    private static final double SURFACE_MARGIN_IN_CELLS = 1.25;

    public record ForceTorque(
            double forceX, double forceY, double forceZ,
            double torqueX, double torqueY, double torqueZ) {

        public boolean isFinite() {
            return Double.isFinite(forceX) && Double.isFinite(forceY) && Double.isFinite(forceZ)
                    && Double.isFinite(torqueX) && Double.isFinite(torqueY) && Double.isFinite(torqueZ);
        }
    }

    private ForceMath() {
    }

    public static ForceTorque measureAt(final AabbSolid solid,
                                        final VoxelFemSolution solution,
                                        final double centerX,
                                        final double centerY,
                                        final double centerZ) {
        Objects.requireNonNull(solid, "solid");
        Objects.requireNonNull(solution, "solution");
        if (!(Double.isFinite(centerX) && Double.isFinite(centerY) && Double.isFinite(centerZ))) {
            throw new IllegalArgumentException("centre of mass must be finite");
        }

        final double margin = solution.problem().fineSpacing() * SURFACE_MARGIN_IN_CELLS;
        final double hx = solid.halfExtentX() + margin;
        final double hy = solid.halfExtentY() + margin;
        final double hz = solid.halfExtentZ() + margin;
        for (final double sx : new double[]{-1.0, 1.0}) {
            for (final double sy : new double[]{-1.0, 1.0}) {
                for (final double sz : new double[]{-1.0, 1.0}) {
                    if (!solution.covers(sx * hx, sy * hy, sz * hz)) {
                        throw new IllegalArgumentException("force surface lies outside the FEM domain");
                    }
                }
            }
        }

        final double[] force = new double[3];
        final double[] torque = new double[3];
        solution.bodyForceAndTorque(
                new double[]{-hx, -hy, -hz, hx, hy, hz},
                new double[]{centerX, centerY, centerZ},
                force, torque);
        return new ForceTorque(force[0], force[1], force[2], torque[0], torque[1], torque[2]);
    }

    /** Returns the impulse J = F dt and angular impulse tau dt, or null for invalid input. */
    public static ForceTorque impulseForStep(final ForceTorque forceTorque, final double timeStep) {
        if (forceTorque == null || !forceTorque.isFinite()
                || !(timeStep > 0.0) || !Double.isFinite(timeStep)) {
            return null;
        }
        final ForceTorque impulse = new ForceTorque(
                forceTorque.forceX() * timeStep,
                forceTorque.forceY() * timeStep,
                forceTorque.forceZ() * timeStep,
                forceTorque.torqueX() * timeStep,
                forceTorque.torqueY() * timeStep,
                forceTorque.torqueZ() * timeStep);
        return impulse.isFinite() ? impulse : null;
    }

    public static ForceTorque fromArrays(final double[] force, final double[] torque) {
        if (force == null || torque == null || force.length != 3 || torque.length != 3) {
            return null;
        }
        final ForceTorque value = new ForceTorque(
                force[0], force[1], force[2], torque[0], torque[1], torque[2]);
        return value.isFinite() ? value : null;
    }
}
