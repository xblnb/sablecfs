package dev.electromagnetic.sablecfs.mesh;

import dev.ryanhcode.sable.api.block.BlockSubLevelCollisionShape;
import dev.ryanhcode.sable.api.physics.collider.SableCollisionContext;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Sable sub-level queries and plot-local static collision boxes. World queries take world AABBs. */
public final class SubLevelAABB {
    private SubLevelAABB() {
    }

    /** Snapshot fields are copied; subLevel remains live. */
    public record Entry(
            UUID id,
            @Nullable String name,
            Pose3dc logicalPose,
            BoundingBox3d worldBounds,
            SubLevelAccess subLevel) {
        public Entry {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(logicalPose, "logicalPose");
            Objects.requireNonNull(worldBounds, "worldBounds");
            Objects.requireNonNull(subLevel, "subLevel");
            worldBounds = copyOf(worldBounds);
        }

        @Override
        public BoundingBox3d worldBounds() {
            return copyOf(worldBounds);
        }

        public Vector3d toWorld(final Vector3dc plotPosition) {
            return logicalPose.transformPosition(plotPosition, new Vector3d());
        }

        public Vector3d toPlot(final Vector3dc worldPosition) {
            return logicalPose.transformPositionInverse(worldPosition, new Vector3d());
        }
    }

    public static List<Entry> intersecting(final Level level, final AABB worldArea) {
        Objects.requireNonNull(worldArea, "worldArea");
        return intersecting(level, new BoundingBox3d(worldArea));
    }

    public static List<Entry> intersecting(final Level level, final BoundingBox3dc worldArea) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(worldArea, "worldArea");

        final BoundingBox3d query = copyOf(worldArea);
        final List<Entry> found = new ArrayList<>();
        for (final SubLevelAccess subLevel : SableCompanion.INSTANCE.getAllIntersecting(level, query)) {
            if (subLevel == null) {
                continue;
            }
            final BoundingBox3dc bounds = subLevel.boundingBox();
            if (bounds == null) {
                continue;
            }
            found.add(snapshot(subLevel));
        }
        return List.copyOf(found);
    }

    public static Entry snapshot(final SubLevelAccess subLevel) {
        Objects.requireNonNull(subLevel, "subLevel");
        return new Entry(
                subLevel.getUniqueId(),
                subLevel.getName(),
                subLevel.logicalPose(),
                copyOf(subLevel.boundingBox()),
                subLevel);
    }

    /** Uses stored plot coordinates, not a projected world position. */
    public static @Nullable SubLevelAccess containingInPlot(
            final Level level,
            final Vector3dc plotPosition) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(plotPosition, "plotPosition");
        return SableCompanion.INSTANCE.getContaining(level, plotPosition);
    }

    /** Inclusive plot-local block bounds; BoundingBox3i.EMPTY has min greater than max. */
    public static BoundingBox3ic plotBounds(final Entry entry) {
        Objects.requireNonNull(entry, "entry");
        return asSubLevel(entry).getPlot().getBoundingBox();
    }

    public record BlockBox(BlockPos plotPos, BlockState state, AABB box) {
    }

    /** Static collision boxes plus their source block state, in plot coordinates. */
    public static List<BlockBox> collectPlotCollisionBlocks(final Entry entry) {
        Objects.requireNonNull(entry, "entry");

        final SubLevel sableSubLevel = asSubLevel(entry);
        final Level level = sableSubLevel.getLevel();
        final LevelPlot plot = sableSubLevel.getPlot();
        final BoundingBox3ic bounds = plot.getBoundingBox();
        if (bounds.minX() > bounds.maxX()
                || bounds.minY() > bounds.maxY()
                || bounds.minZ() > bounds.maxZ()) {
            return List.of();
        }

        final List<BlockBox> boxes = new ArrayList<>();
        final IsolatedBlockGetter getter = new IsolatedBlockGetter(level);
        for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
            for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
                for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                    final BlockPos plotPos = new BlockPos(x, y, z);
                    final BlockState state = level.getBlockState(plotPos);
                    if (state.isAir()) {
                        continue;
                    }
                    getter.setup(state, plotPos);
                    final VoxelShape shape = state.getBlock() instanceof BlockSubLevelCollisionShape subLevelShape
                            ? subLevelShape.getSubLevelCollisionShape(getter, state)
                            : state.getCollisionShape(getter, plotPos, SableCollisionContext.get());
                    if (shape.isEmpty()) {
                        continue;
                    }
                    shape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> {
                        final double x0 = Math.max(minX, 0.0);
                        final double y0 = Math.max(minY, 0.0);
                        final double z0 = Math.max(minZ, 0.0);
                        final double x1 = Math.min(maxX, 1.0);
                        final double y1 = Math.min(maxY, 1.0);
                        final double z1 = Math.min(maxZ, 1.0);
                        if (x0 >= x1 || y0 >= y1 || z0 >= z1) {
                            return;
                        }
                        boxes.add(new BlockBox(plotPos, state, new AABB(
                                plotPos.getX() + x0, plotPos.getY() + y0, plotPos.getZ() + z0,
                                plotPos.getX() + x1, plotPos.getY() + y1, plotPos.getZ() + z1)));
                    });
                }
            }
        }
        return List.copyOf(boxes);
    }

    public static List<AABB> collectPlotCollisionBoxes(final Entry entry) {
        final List<BlockBox> blocks = collectPlotCollisionBlocks(entry);
        final List<AABB> boxes = new ArrayList<>(blocks.size());
        for (final BlockBox block : blocks) {
            boxes.add(block.box());
        }
        return List.copyOf(boxes);
    }

    private static BoundingBox3d copyOf(final BoundingBox3dc box) {
        return new BoundingBox3d(
                box.minX(), box.minY(), box.minZ(),
                box.maxX(), box.maxY(), box.maxZ());
    }

    private static SubLevel asSubLevel(final Entry entry) {
        if (entry.subLevel() instanceof SubLevel subLevel) {
            return subLevel;
        }
        throw new IllegalArgumentException(
                "Sable returned a non-SubLevel SubLevelAccess implementation: "
                        + entry.subLevel().getClass().getName());
    }

    private static final class IsolatedBlockGetter implements BlockGetter {
        private final Level heights;
        private BlockState state = Blocks.AIR.defaultBlockState();
        private BlockPos position = BlockPos.ZERO;

        private IsolatedBlockGetter(final Level heights) {
            this.heights = heights;
        }

        private void setup(final BlockState state, final BlockPos position) {
            this.state = state;
            this.position = position;
        }

        @Override
        public BlockEntity getBlockEntity(final BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(final BlockPos pos) {
            return pos.equals(this.position) ? this.state : Blocks.AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(final BlockPos pos) {
            return pos.equals(this.position) ? this.state.getFluidState() : Fluids.EMPTY.defaultFluidState();
        }

        @Override
        public int getHeight() {
            return this.heights.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return this.heights.getMinBuildHeight();
        }
    }
}
