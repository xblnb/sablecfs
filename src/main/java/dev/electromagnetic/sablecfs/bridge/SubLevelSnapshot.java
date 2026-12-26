package dev.electromagnetic.sablecfs.bridge;

import dev.electromagnetic.sablecfs.mesh.AabbSolid;
import dev.electromagnetic.sablecfs.mesh.SubLevelAABB;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import org.joml.Vector3d;

import java.util.List;
import java.util.Objects;

/** Server-thread state copied before an asynchronous solve. */
public record SubLevelSnapshot(
        SubLevelAABB.Entry entry,
        AabbSolid solid,
        List<SubLevelAABB.BlockBox> blocks,
        Vector3d linearVelocity,
        Vector3d angularVelocity,
        Vector3d centerOfMassLocal) {

    public SubLevelSnapshot {
        Objects.requireNonNull(entry, "entry");
        Objects.requireNonNull(solid, "solid");
        Objects.requireNonNull(blocks, "blocks");
        Objects.requireNonNull(linearVelocity, "linearVelocity");
        Objects.requireNonNull(angularVelocity, "angularVelocity");
        Objects.requireNonNull(centerOfMassLocal, "centerOfMassLocal");
        linearVelocity = new Vector3d(linearVelocity);
        angularVelocity = new Vector3d(angularVelocity);
        centerOfMassLocal = new Vector3d(centerOfMassLocal);
        blocks = List.copyOf(blocks);
    }

    @Override
    public Vector3d linearVelocity() {
        return new Vector3d(linearVelocity);
    }

    @Override
    public Vector3d angularVelocity() {
        return new Vector3d(angularVelocity);
    }

    @Override
    public Vector3d centerOfMassLocal() {
        return new Vector3d(centerOfMassLocal);
    }

    public static SubLevelSnapshot capture(final ServerSubLevel subLevel) {
        Objects.requireNonNull(subLevel, "subLevel");
        final SubLevelAABB.Entry entry = SubLevelAABB.snapshot(subLevel);
        final List<SubLevelAABB.BlockBox> blocks = SubLevelAABB.collectPlotCollisionBlocks(entry);
        final AabbSolid solid = AabbSolid.centred(
                blocks.stream().map(SubLevelAABB.BlockBox::box).toList());

        final Vector3d linear = new Vector3d();
        final Vector3d angular = new Vector3d();
        final RigidBodyHandle handle = RigidBodyHandle.of(subLevel);
        if (handle != null && handle.isValid()) {
            handle.getLinearVelocity(linear);
            handle.getAngularVelocity(angular);
        }

        final Vector3d centerOfMass = new Vector3d();
        final MassData mass = subLevel.getMassTracker();
        if (mass != null && !mass.isInvalid() && mass.getMass() > 0.0 && Double.isFinite(mass.getMass())) {
            centerOfMass.set(mass.getCenterOfMass());
            centerOfMass.x -= solid.originX();
            centerOfMass.y -= solid.originY();
            centerOfMass.z -= solid.originZ();
        }
        return new SubLevelSnapshot(entry, solid, blocks, linear, angular, centerOfMass);
    }
}
