package dev.electromagnetic.sablecfs.client.fieldvision;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.electromagnetic.sablecfs.network.FieldVisionSamplesPayload;
import dev.electromagnetic.sablecfs.sablecfs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Draws server-sampled field lines as faded arrows; never runs a field solver client-side. */
@EventBusSubscriber(modid = sablecfs.MOD_ID, value = Dist.CLIENT)
public final class FieldVisionRenderer {
    private static final int ARROW_SPACING = 8;

    private FieldVisionRenderer() {
    }

    @SubscribeEvent
    static void onRenderLevel(final RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
                || !FieldVisionClientState.isActive()
                || !FieldVisionClientState.snapshotForCurrentLevel()) {
            return;
        }
        final FieldVisionSamplesPayload payload = FieldVisionClientState.snapshot();
        if (payload == null || payload.lines().isEmpty()) {
            return;
        }
        final FieldVisionMode mode = FieldVisionClientState.mode();
        final PoseStack poseStack = event.getPoseStack();
        final Vec3 camera = event.getCamera().getPosition();
        final MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        final VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        final PoseStack.Pose pose = poseStack.last();
        for (final FieldVisionSamplesPayload.Line line : payload.lines()) {
            if (line.channel() == 0 && !mode.showsMagnetic()
                    || line.channel() == 1 && !mode.showsElectric()) {
                continue;
            }
            drawLine(lines, pose, camera, payload, line);
        }
        poseStack.popPose();
        buffers.endBatch(RenderType.lines());
    }

    private static void drawLine(final VertexConsumer lines, final PoseStack.Pose pose,
                                 final Vec3 camera, final FieldVisionSamplesPayload payload,
                                 final FieldVisionSamplesPayload.Line line) {
        final boolean magnetic = line.channel() == 0;
        final int count = line.points().size();
        final Vec3[] world = new Vec3[count];
        final float[] color = new float[3];
        for (int i = 0; i < count; i++) {
            final FieldVisionSamplesPayload.Sample point = line.points().get(i);
            world[i] = new Vec3(payload.originX() + point.dx(),
                    payload.originY() + point.dy(), payload.originZ() + point.dz());
        }
        for (int i = 1; i < count; i++) {
            final Vec3 previous = world[i - 1];
            final Vec3 tip = world[i];
            colour(magnetic, line.points().get(i - 1).strength(), color);
            lines.addVertex(pose, (float) previous.x, (float) previous.y, (float) previous.z)
                    .setColor(color[0], color[1], color[2],
                            alpha(camera, previous, line.points().get(i - 1).strength()))
                    .setNormal(pose, 0.0F, 1.0F, 0.0F);
            colour(magnetic, line.points().get(i).strength(), color);
            lines.addVertex(pose, (float) tip.x, (float) tip.y, (float) tip.z)
                    .setColor(color[0], color[1], color[2],
                            alpha(camera, tip, line.points().get(i).strength()))
                    .setNormal(pose, 0.0F, 1.0F, 0.0F);
            final Vec3 tangentVector = tip.subtract(previous);
            if (tangentVector.lengthSqr() < 1.0e-9) {
                continue;
            }
            final Vec3 tangent = tangentVector.normalize();
            Vec3 side = tangent.cross(new Vec3(0.0, 1.0, 0.0));
            if (side.lengthSqr() < 1.0e-6) {
                side = tangent.cross(new Vec3(1.0, 0.0, 0.0));
            }
            if (side.lengthSqr() < 1.0e-6) {
                continue;
            }
            side = side.normalize().scale(0.085);
            final Vec3 back = tip.subtract(tangent.scale(0.16));
            final float alpha = alpha(camera, tip, line.points().get(i).strength());
            colour(magnetic, line.points().get(i).strength(), color);
            if ((i % ARROW_SPACING == 0 && i > 0) || i == count - 1) {
                arrow(lines, pose, tip, back.add(side), color, alpha);
                arrow(lines, pose, tip, back.subtract(side), color, alpha);
            }
        }
    }

    private static void arrow(final VertexConsumer lines, final PoseStack.Pose pose,
                              final Vec3 from, final Vec3 to, final float[] color, final float alpha) {
        lines.addVertex(pose, (float) from.x, (float) from.y, (float) from.z)
                .setColor(color[0], color[1], color[2], alpha)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
        lines.addVertex(pose, (float) to.x, (float) to.y, (float) to.z)
                .setColor(color[0], color[1], color[2], alpha)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    private static float alpha(final Vec3 camera, final Vec3 point, final float strength) {
        final double distance = point.distanceTo(camera);
        final double near = Math.max(0.0, Math.min(1.0, (distance - 0.45) / 0.9));
        final double far = Math.max(0.0, Math.min(1.0, (18.0 - distance) / 5.0));
        return (float) ((0.22 + 0.70 * strength) * near * far);
    }

    private static void colour(final boolean magnetic, final float strength, final float[] out) {
        if (magnetic) {
            out[0] = 0.22F + 0.28F * strength;
            out[1] = 0.58F + 0.34F * strength;
            out[2] = 0.92F + 0.08F * strength;
        } else {
            out[0] = 0.96F + 0.04F * strength;
            out[1] = 0.48F + 0.38F * strength;
            out[2] = 0.18F + 0.20F * strength;
        }
    }
}
