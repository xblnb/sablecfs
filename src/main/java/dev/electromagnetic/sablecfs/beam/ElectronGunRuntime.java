package dev.electromagnetic.sablecfs.beam;

import dev.electromagnetic.sablecfs.sablecfs;
import dev.electromagnetic.sablecfs.content.item.ElectronGunItem;
import dev.electromagnetic.sablecfs.mesh.SubLevelAABB;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Selects a local anchor on a Sable sub-level and draws the electron-gun experiment. */
@EventBusSubscriber(modid = sablecfs.MOD_ID)
public final class ElectronGunRuntime {
    public static final double ACCELERATION_VOLTS = 1000.0;
    public static final double FIELD_Y_TESLA = 2.0e-4;
    public static final double MAX_BEAM_LENGTH = 4.0;
    public static final int BEAM_SAMPLES = 160;
    private static final int SELECTION_SAMPLES = 12;

    private static final Map<UUID, Selection> SELECTIONS = new HashMap<>();

    public record Selection(ServerSubLevel subLevel, Vector3d localAnchor) {
        public Selection {
            if (subLevel == null || localAnchor == null) {
                throw new IllegalArgumentException("selection must be complete");
            }
            if (!(Double.isFinite(localAnchor.x) && Double.isFinite(localAnchor.y)
                    && Double.isFinite(localAnchor.z))) {
                throw new IllegalArgumentException("anchor must be finite");
            }
            localAnchor = new Vector3d(localAnchor);
        }

        @Override
        public Vector3d localAnchor() {
            return new Vector3d(localAnchor);
        }
    }

    private ElectronGunRuntime() {
    }

    public static Optional<Selection> select(final ServerLevel level,
                                             final ServerPlayer player,
                                             final Vec3 hit) {
        final AABB query = new AABB(
                hit.x - 0.1, hit.y - 0.1, hit.z - 0.1,
                hit.x + 0.1, hit.y + 0.1, hit.z + 0.1);
        for (final SubLevelAABB.Entry entry : SubLevelAABB.intersecting(level, query)) {
            final BoundingBox3d bounds = entry.worldBounds();
            if (hit.x < bounds.minX() - 1.0e-6 || hit.x > bounds.maxX() + 1.0e-6
                    || hit.y < bounds.minY() - 1.0e-6 || hit.y > bounds.maxY() + 1.0e-6
                    || hit.z < bounds.minZ() - 1.0e-6 || hit.z > bounds.maxZ() + 1.0e-6
                    || !(entry.subLevel() instanceof ServerSubLevel serverSubLevel)) {
                continue;
            }
            final Selection selection = new Selection(serverSubLevel,
                    entry.toPlot(new Vector3d(hit.x, hit.y, hit.z)));
            SELECTIONS.put(player.getUUID(), selection);
            final String name = entry.name() == null || entry.name().isBlank()
                    ? "Sable sub-level" : entry.name();
            player.displayClientMessage(
                    Component.translatable("message.sablecfs.electron_gun.selected", name), true);
            return Optional.of(selection);
        }
        SELECTIONS.remove(player.getUUID());
        player.displayClientMessage(
                Component.translatable("message.sablecfs.electron_gun.not_sable"), true);
        return Optional.empty();
    }

    public static void clear(final ServerPlayer player) {
        SELECTIONS.remove(player.getUUID());
        player.displayClientMessage(
                Component.translatable("message.sablecfs.electron_gun.cleared"), true);
    }

    public static void fire(final ServerLevel level, final ServerPlayer player, final Selection selection) {
        final Vector3d localTarget = selection.localAnchor();
        final Vector3d worldTarget = selection.subLevel().logicalPose()
                .transformPosition(localTarget, new Vector3d());
        final Vec3 target = new Vec3(worldTarget.x(), worldTarget.y(), worldTarget.z());
        final Vec3 eye = player.getEyePosition();
        final Vec3 toTarget = target.subtract(eye);
        if (!(toTarget.length() > 0.05)) {
            return;
        }
        final Vec3 direction = toTarget.normalize();
        final Vec3 start = eye.add(direction.scale(0.25));
        final double range = Math.min(MAX_BEAM_LENGTH,
                Math.max(1.0, target.distanceTo(start)));
        final ElectronBeam.Trajectory trajectory = ElectronBeam.uniformField(
                new ElectronBeam.Point(start.x(), start.y(), start.z()),
                direction.x(), direction.y(), direction.z(),
                ACCELERATION_VOLTS,
                0.0, FIELD_Y_TESLA, 0.0,
                range, BEAM_SAMPLES);
        for (final ElectronBeam.Point point : trajectory.points()) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    point.x(), point.y(), point.z(), 1, 0.0, 0.0, 0.0, 0.0);
        }
        final ElectronBeam.Point end = trajectory.points().get(trajectory.points().size() - 1);
        level.sendParticles(ParticleTypes.END_ROD, end.x(), end.y(), end.z(),
                3, 0.03, 0.03, 0.03, 0.01);
        player.displayClientMessage(Component.translatable(
                "message.sablecfs.electron_gun.fire",
                String.format(Locale.ROOT, "%.1f", ACCELERATION_VOLTS / 1000.0),
                String.format(Locale.ROOT, "%.2f", FIELD_Y_TESLA * 1000.0),
                String.format(Locale.ROOT, "%.2f", trajectory.durationSeconds() * 1.0e9)), true);
        level.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT,
                SoundSource.PLAYERS, 0.55F, 1.1F);
    }

    @SubscribeEvent
    public static void onServerTick(final ServerTickEvent.Post event) {
        for (final ServerLevel level : event.getServer().getAllLevels()) {
            for (final ServerPlayer player : List.copyOf(level.players())) {
                final Selection selection = SELECTIONS.get(player.getUUID());
                if (selection == null) {
                    continue;
                }
                if (!isHoldingGun(player)
                        || selection.subLevel().isRemoved()
                        || selection.subLevel().getLevel() != level) {
                    SELECTIONS.remove(player.getUUID());
                    continue;
                }
                drawSelection(level, player, selection);
            }
        }
    }

    private static boolean isHoldingGun(final ServerPlayer player) {
        return player.getMainHandItem().getItem() instanceof ElectronGunItem
                || player.getOffhandItem().getItem() instanceof ElectronGunItem;
    }

    private static void drawSelection(final ServerLevel level, final ServerPlayer player,
                                      final Selection selection) {
        final Vector3d worldAnchor = selection.subLevel().logicalPose()
                .transformPosition(selection.localAnchor(), new Vector3d());
        final Vec3 end = new Vec3(worldAnchor.x(), worldAnchor.y(), worldAnchor.z());
        final Vec3 eye = player.getEyePosition();
        final Vec3 delta = end.subtract(eye);
        for (int i = 1; i <= SELECTION_SAMPLES; i++) {
            final Vec3 point = eye.add(delta.scale((double) i / SELECTION_SAMPLES));
            level.sendParticles(ParticleTypes.END_ROD,
                    point.x(), point.y(), point.z(), 1, 0.0, 0.0, 0.0, 0.0);
        }
    }
}
