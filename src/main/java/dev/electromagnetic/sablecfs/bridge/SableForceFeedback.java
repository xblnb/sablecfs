package dev.electromagnetic.sablecfs.bridge;

import dev.electromagnetic.sablecfs.mesh.AabbSolid;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.electromagnetic.sablecfs.fem.VoxelFemSolution;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Sable adapter for measured local force/torque and time-scaled impulses. */
public final class SableForceFeedback {
    private SableForceFeedback() {
    }

    public static ForceMath.ForceTorque measure(final AabbSolid solid,
                                                final VoxelFemSolution solution,
                                                final Vector3dc centreOfMassLocal) {
        return ForceMath.measureAt(solid, solution,
                centreOfMassLocal.x(), centreOfMassLocal.y(), centreOfMassLocal.z());
    }

    public static boolean applyDirectional(final RigidBodyHandle handle,
                                           final ForceMath.ForceTorque forceTorque,
                                           final double timeStep) {
        if (handle == null || !handle.isValid()) {
            return false;
        }
        final ForceMath.ForceTorque impulse = ForceMath.impulseForStep(forceTorque, timeStep);
        if (impulse == null) {
            return false;
        }
        handle.applyLinearAndAngularImpulse(
                new Vector3d(impulse.forceX(), impulse.forceY(), impulse.forceZ()),
                new Vector3d(impulse.torqueX(), impulse.torqueY(), impulse.torqueZ()),
                true);
        return true;
    }

    public static boolean applyDirectional(final RigidBodyHandle handle,
                                           final double[] force,
                                           final double[] torque,
                                           final double timeStep) {
        return applyDirectional(handle, ForceMath.fromArrays(force, torque), timeStep);
    }
}
