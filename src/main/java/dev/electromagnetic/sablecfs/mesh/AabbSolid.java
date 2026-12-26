package dev.electromagnetic.sablecfs.mesh;

import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/** Union of collision boxes, recentred on the centre of its bounding box. */
public final class AabbSolid {
    private final List<Box3d> localBoxes;
    private final double originX;
    private final double originY;
    private final double originZ;
    private final double halfExtentX;
    private final double halfExtentY;
    private final double halfExtentZ;

    private AabbSolid(final List<Box3d> localBoxes, final double originX, final double originY,
                      final double originZ, final double halfExtentX, final double halfExtentY,
                      final double halfExtentZ) {
        this.localBoxes = localBoxes;
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.halfExtentX = halfExtentX;
        this.halfExtentY = halfExtentY;
        this.halfExtentZ = halfExtentZ;
    }

    /** Copies finite, positive-volume boxes and subtracts the centre of their overall bounds. */
    public static AabbSolid centred(final Collection<AABB> plotBoxes) {
        final List<Box3d> boxes = new ArrayList<>();
        for (final AABB box : Objects.requireNonNull(plotBoxes, "plotBoxes")) {
            Objects.requireNonNull(box, "box");
            boxes.add(new Box3d(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ));
        }
        return fromBoxes(boxes);
    }

    public static AabbSolid fromBoxes(final Collection<Box3d> plotBoxes) {
        Objects.requireNonNull(plotBoxes, "plotBoxes");
        final List<Box3d> valid = new ArrayList<>();
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        for (final Box3d box : plotBoxes) {
            Objects.requireNonNull(box, "box");
            if (!box.isFinite()) {
                throw new IllegalArgumentException("collision box is not finite");
            }
            if (!box.isPositiveVolume()) {
                continue;
            }
            valid.add(box);
            minX = Math.min(minX, box.minX());
            minY = Math.min(minY, box.minY());
            minZ = Math.min(minZ, box.minZ());
            maxX = Math.max(maxX, box.maxX());
            maxY = Math.max(maxY, box.maxY());
            maxZ = Math.max(maxZ, box.maxZ());
        }
        if (valid.isEmpty()) {
            throw new IllegalArgumentException("solid has no collision boxes");
        }

        final double originX = 0.5 * (minX + maxX);
        final double originY = 0.5 * (minY + maxY);
        final double originZ = 0.5 * (minZ + maxZ);
        final List<Box3d> local = new ArrayList<>(valid.size());
        for (final Box3d box : valid) {
            local.add(new Box3d(
                    box.minX() - originX, box.minY() - originY, box.minZ() - originZ,
                    box.maxX() - originX, box.maxY() - originY, box.maxZ() - originZ));
        }
        return new AabbSolid(List.copyOf(local), originX, originY, originZ,
                0.5 * (maxX - minX), 0.5 * (maxY - minY), 0.5 * (maxZ - minZ));
    }

    public List<Box3d> localBoxes() {
        return localBoxes;
    }

    public double originX() {
        return originX;
    }

    public double originY() {
        return originY;
    }

    public double originZ() {
        return originZ;
    }

    public double halfExtentX() {
        return halfExtentX;
    }

    public double halfExtentY() {
        return halfExtentY;
    }

    public double halfExtentZ() {
        return halfExtentZ;
    }

    public boolean contains(final double x, final double y, final double z) {
        for (final Box3d box : localBoxes) {
            if (box.contains(x, y, z)) {
                return true;
            }
        }
        return false;
    }
}
