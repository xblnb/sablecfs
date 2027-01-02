package dev.electromagnetic.sablecfs.bridge;

import dev.electromagnetic.sablecfs.beam.ElectronBeam;
import dev.electromagnetic.sablecfs.fem.FieldSolution;
import dev.electromagnetic.sablecfs.mesh.AabbSolid;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.joml.Vector3d;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stores solved fields in the same coordinate systems as their solver inputs. Local sub-level
 * fields use the centred plot frame of SubLevelSnapshot; world fields stay in world coordinates.
 */
public final class SableFieldRegistry {
    private record LocalField(ServerSubLevel subLevel, AabbSolid solid, FieldSolution field) {
    }

    private record WorldKey(ResourceKey<Level> dimension, String id) {
    }

    private static final Map<UUID, LocalField> LOCAL_FIELDS = new ConcurrentHashMap<>();
    private static final Map<UUID, LocalField> LOCAL_ELECTRIC_FIELDS = new ConcurrentHashMap<>();
    private static final Map<WorldKey, FieldSolution> WORLD_FIELDS = new ConcurrentHashMap<>();

    private SableFieldRegistry() {
    }

    public static void publishLocal(final SubLevelSnapshot snapshot, final FieldSolution field) {
        LOCAL_FIELDS.put(localId(snapshot), localField(snapshot, field));
    }

    /** Publishes an electric-only FieldSolution (for example ElectricPotentialFieldView). */
    public static void publishLocalElectric(final SubLevelSnapshot snapshot, final FieldSolution field) {
        LOCAL_ELECTRIC_FIELDS.put(localId(snapshot), localField(snapshot, field));
    }

    private static UUID localId(final SubLevelSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        if (!(snapshot.entry().subLevel() instanceof ServerSubLevel serverSubLevel)) {
            throw new IllegalArgumentException("local fields require a ServerSubLevel snapshot");
        }
        return serverSubLevel.getUniqueId();
    }

    private static LocalField localField(final SubLevelSnapshot snapshot, final FieldSolution field) {
        Objects.requireNonNull(field, "field");
        final ServerSubLevel serverSubLevel = (ServerSubLevel) snapshot.entry().subLevel();
        return new LocalField(serverSubLevel, snapshot.solid(), field);
    }

    public static Optional<FieldSolution> localField(final ServerSubLevel subLevel) {
        final LocalField local = LOCAL_FIELDS.get(subLevel.getUniqueId());
        if (local == null || local.subLevel().isRemoved()) {
            LOCAL_FIELDS.remove(subLevel.getUniqueId());
            return Optional.empty();
        }
        return Optional.of(local.field());
    }

    public static void forget(final ServerSubLevel subLevel) {
        LOCAL_FIELDS.remove(subLevel.getUniqueId());
        LOCAL_ELECTRIC_FIELDS.remove(subLevel.getUniqueId());
    }

    public static void publishWorld(final ServerLevel level, final String id, final FieldSolution field) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(field, "field");
        WORLD_FIELDS.put(new WorldKey(level.dimension(), id), field);
    }

    public static boolean removeWorld(final ServerLevel level, final String id) {
        return WORLD_FIELDS.remove(new WorldKey(level.dimension(), id)) != null;
    }

    public static void clearAll() {
        LOCAL_FIELDS.clear();
        LOCAL_ELECTRIC_FIELDS.clear();
        WORLD_FIELDS.clear();
    }

    public static boolean hasMagneticField(final ServerLevel level) {
        for (final LocalField local : LOCAL_FIELDS.values()) {
            if (!local.subLevel().isRemoved() && local.subLevel().getLevel() == level) {
                return true;
            }
        }
        for (final WorldKey key : WORLD_FIELDS.keySet()) {
            if (key.dimension().equals(level.dimension())) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasElectricField(final ServerLevel level) {
        for (final LocalField local : LOCAL_ELECTRIC_FIELDS.values()) {
            if (!local.subLevel().isRemoved() && local.subLevel().getLevel() == level) {
                return true;
            }
        }
        for (final WorldKey key : WORLD_FIELDS.keySet()) {
            if (key.dimension().equals(level.dimension())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Samples and sums all magnetic fields registered for the level at a world position.
     * Local fields are transformed from solver space through the live Sable pose.
     */
    public static boolean sampleWorldB(final ServerLevel level, final double x, final double y,
                                       final double z, final double[] out) {
        Arrays.fill(out, 0.0);
        boolean covered = false;
        final Vector3d world = new Vector3d(x, y, z);
        final Vector3d plot = new Vector3d();
        final double[] sample = new double[3];
        for (final LocalField local : LOCAL_FIELDS.values()) {
            final ServerSubLevel subLevel = local.subLevel();
            if (subLevel.isRemoved() || subLevel.getLevel() != level) {
                continue;
            }
            final Pose3dc pose = subLevel.logicalPose();
            pose.transformPositionInverse(world, plot);
            final double lx = plot.x() - local.solid().originX();
            final double ly = plot.y() - local.solid().originY();
            final double lz = plot.z() - local.solid().originZ();
            if (!local.field().covers(lx, ly, lz)) {
                continue;
            }
            local.field().sampleB(lx, ly, lz, sample);
            final Vector3d rotated = pose.transformNormal(
                    new Vector3d(sample[0], sample[1], sample[2]), new Vector3d());
            out[0] += rotated.x();
            out[1] += rotated.y();
            out[2] += rotated.z();
            covered = true;
        }
        for (final Map.Entry<WorldKey, FieldSolution> entry : WORLD_FIELDS.entrySet()) {
            if (!entry.getKey().dimension().equals(level.dimension())) {
                continue;
            }
            final FieldSolution field = entry.getValue();
            if (!field.covers(x, y, z)) {
                continue;
            }
            field.sampleB(x, y, z, sample);
            out[0] += sample[0];
            out[1] += sample[1];
            out[2] += sample[2];
            covered = true;
        }
        return covered;
    }

    public static boolean sampleWorldE(final ServerLevel level, final double x, final double y,
                                       final double z, final double[] out) {
        Arrays.fill(out, 0.0);
        boolean covered = false;
        final Vector3d world = new Vector3d(x, y, z);
        final Vector3d plot = new Vector3d();
        final double[] sample = new double[3];
        for (final LocalField local : LOCAL_ELECTRIC_FIELDS.values()) {
            final ServerSubLevel subLevel = local.subLevel();
            if (subLevel.isRemoved() || subLevel.getLevel() != level) {
                continue;
            }
            final Pose3dc pose = subLevel.logicalPose();
            pose.transformPositionInverse(world, plot);
            final double lx = plot.x() - local.solid().originX();
            final double ly = plot.y() - local.solid().originY();
            final double lz = plot.z() - local.solid().originZ();
            if (!local.field().covers(lx, ly, lz)) {
                continue;
            }
            local.field().sampleE(lx, ly, lz, sample);
            final Vector3d rotated = pose.transformNormal(
                    new Vector3d(sample[0], sample[1], sample[2]), new Vector3d());
            out[0] += rotated.x();
            out[1] += rotated.y();
            out[2] += rotated.z();
            covered = true;
        }
        for (final Map.Entry<WorldKey, FieldSolution> entry : WORLD_FIELDS.entrySet()) {
            if (!entry.getKey().dimension().equals(level.dimension())) {
                continue;
            }
            final FieldSolution field = entry.getValue();
            if (!field.covers(x, y, z)) {
                continue;
            }
            field.sampleE(x, y, z, sample);
            out[0] += sample[0];
            out[1] += sample[1];
            out[2] += sample[2];
            covered = true;
        }
        return covered;
    }

    public static ElectronBeam.FieldSampler magneticSampler(final ServerLevel level) {
        return (x, y, z, out) -> sampleWorldB(level, x, y, z, out);
    }
}
