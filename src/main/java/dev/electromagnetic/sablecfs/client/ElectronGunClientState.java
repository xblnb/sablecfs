package dev.electromagnetic.sablecfs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.electromagnetic.sablecfs.beam.ElectronGunMuzzle;
import dev.electromagnetic.sablecfs.network.ElectronGunBeamPayload;
import dev.electromagnetic.sablecfs.network.ElectronGunSelectionPayload;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3d;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Client presentation state fed only by server-to-client electron-gun payloads. */
public final class ElectronGunClientState {
    private static final Map<UUID, Selection> SELECTIONS = new HashMap<>();
    private static final Map<UUID, Beam> BEAMS = new HashMap<>();
    private static ResourceKey<Level> dimension;

    private ElectronGunClientState() {
    }

    private record Selection(UUID subLevel, Vector3d localAnchor) {
        private Selection {
            localAnchor = new Vector3d(localAnchor);
        }

        @Override
        public Vector3d localAnchor() {
            return new Vector3d(localAnchor);
        }
    }

    private record Beam(List<Vec3> points, long startGameTime, int lifeTicks) {
        private Beam {
            points = List.copyOf(points);
        }
    }

    public static void acceptSelection(final ElectronGunSelectionPayload payload) {
        final ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        ensureDimension(level);
        if (!payload.active()) {
            SELECTIONS.remove(payload.shooter());
            return;
        }
        SELECTIONS.put(payload.shooter(), new Selection(payload.subLevel(), payload.localAnchor()));
    }

    public static void acceptBeam(final ElectronGunBeamPayload payload) {
        final ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        ensureDimension(level);
        BEAMS.put(payload.shooter(), new Beam(payload.points(), level.getGameTime(), payload.lifeTicks()));
    }

    private static void ensureDimension(final ClientLevel level) {
        if (!level.dimension().equals(dimension)) {
            SELECTIONS.clear();
            BEAMS.clear();
            dimension = level.dimension();
        }
    }

    public static void render(final RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        final PoseStack poseStack = event.getPoseStack();
        if (poseStack == null) {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        if (level == null) {
            return;
        }
        ensureDimension(level);
        final float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        final double now = level.getGameTime() + partialTick;
        BEAMS.values().removeIf(beam -> now >= beam.startGameTime() + beam.lifeTicks());
        if (SELECTIONS.isEmpty() && BEAMS.isEmpty()) {
            return;
        }

        final Camera camera = event.getCamera();
        final Vec3 cameraPosition = camera.getPosition();
        final MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        final ClientSubLevelContainer container = SubLevelContainer.getContainer(level);
        poseStack.pushPose();
        poseStack.translate(-cameraPosition.x, -cameraPosition.y, -cameraPosition.z);
        final PoseStack.Pose pose = poseStack.last();
        final VertexConsumer lines = buffers.getBuffer(RenderType.lines());

        final Iterator<Map.Entry<UUID, Selection>> selections = SELECTIONS.entrySet().iterator();
        while (selections.hasNext()) {
            final Map.Entry<UUID, Selection> entry = selections.next();
            final Player shooter = fieldPlayer(level, minecraft, entry.getKey());
            if (shooter == null) {
                selections.remove();
                continue;
            }
            final ClientSubLevel target = findSubLevel(container, entry.getValue().subLevel());
            if (target == null) {
                continue;
            }
            final Vector3d anchor = target.renderPose(partialTick)
                    .transformPosition(entry.getValue().localAnchor(), new Vector3d());
            drawSegment(lines, pose, ElectronGunMuzzle.at(shooter, partialTick),
                    new Vec3(anchor.x(), anchor.y(), anchor.z()),
                    0.55F, 0.85F, 1.0F, 0.38F);
        }

        for (final Map.Entry<UUID, Beam> entry : BEAMS.entrySet()) {
            final Beam beam = entry.getValue();
            if (fieldPlayer(level, minecraft, entry.getKey()) == null) {
                continue;
            }
            final double elapsed = Math.max(0.0, now - beam.startGameTime());
            final float alpha = (float) Math.max(0.0, Math.min(1.0, 1.0 - elapsed / beam.lifeTicks()));
            if (alpha <= 0.0F) {
                continue;
            }
            final List<Vec3> points = beam.points();
            for (int i = 1; i < points.size(); i++) {
                drawSegment(lines, pose, points.get(i - 1), points.get(i),
                        0.20F, 0.90F, 1.0F, alpha);
            }
        }

        poseStack.popPose();
        buffers.endBatch(RenderType.lines());
    }

    private static Player fieldPlayer(final ClientLevel level, final Minecraft minecraft, final UUID uuid) {
        final Player player = level.getPlayerByUUID(uuid);
        if (player != null) {
            return player;
        }
        return minecraft.player != null && minecraft.player.getUUID().equals(uuid) ? minecraft.player : null;
    }

    private static ClientSubLevel findSubLevel(final ClientSubLevelContainer container, final UUID uuid) {
        for (final ClientSubLevel subLevel : container.getAllSubLevels()) {
            if (subLevel.getUniqueId().equals(uuid)) {
                return subLevel;
            }
        }
        return null;
    }

    private static void drawSegment(final VertexConsumer lines, final PoseStack.Pose pose,
                                    final Vec3 from, final Vec3 to,
                                    final float red, final float green, final float blue, final float alpha) {
        if (from.distanceToSqr(to) < 1.0e-10) {
            return;
        }
        lines.addVertex(pose, (float) from.x, (float) from.y, (float) from.z)
                .setColor(red, green, blue, alpha)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
        lines.addVertex(pose, (float) to.x, (float) to.y, (float) to.z)
                .setColor(red, green, blue, alpha)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
