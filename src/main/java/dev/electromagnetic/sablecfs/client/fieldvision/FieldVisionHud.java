package dev.electromagnetic.sablecfs.client.fieldvision;

import dev.electromagnetic.sablecfs.network.FieldVisionSamplesPayload;
import dev.electromagnetic.sablecfs.sablecfs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/** Small readout in the top-left; deliberately no circuit/source clutter. */
public final class FieldVisionHud {
    private FieldVisionHud() {
    }

    public static void register(final RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(sablecfs.MOD_ID, "field_vision"),
                (graphics, deltaTracker) -> render(graphics));
    }

    public static void render(final GuiGraphics graphics) {
        final Minecraft minecraft = Minecraft.getInstance();
        if (!FieldVisionClientState.isActive() || minecraft.player == null
                || minecraft.options == null || minecraft.options.hideGui) {
            return;
        }
        final FieldVisionMode mode = FieldVisionClientState.mode();
        final int x = 6;
        final int y = 6;
        graphics.drawString(minecraft.font, FieldVisionClientState.statusText(), x, y, 0xFFFFFF, true);
        if (!FieldVisionClientState.snapshotForCurrentLevel()) {
            graphics.drawString(minecraft.font,
                    Component.translatable("message.sablecfs.field_vision.waiting"),
                    x, y + 11, 0xAAAAAA, true);
            return;
        }
        final FieldVisionSamplesPayload payload = FieldVisionClientState.snapshot();
        int line = y + 11;
        if (mode.showsMagnetic()) {
            graphics.drawString(minecraft.font, Component.literal("|B| " + format(payload.eyeBMagnitude())
                    + " T"), x, line, 0x7FD9FF, true);
            line += 10;
        }
        if (mode.showsElectric()) {
            graphics.drawString(minecraft.font, Component.literal("|E| " + format(payload.eyeEMagnitude())
                    + " V/m"), x, line, 0xFFB85C, true);
            line += 10;
        }
        if (payload.lines().isEmpty()) {
            graphics.drawString(minecraft.font,
                    Component.translatable("message.sablecfs.field_vision.no_field"),
                    x, line, 0xAAAAAA, true);
        } else {
            graphics.drawString(minecraft.font,
                    Component.translatable("message.sablecfs.field_vision.lines", payload.lines().size()),
                    x, line, 0x9A9A9A, true);
        }
    }

    private static String format(final double value) {
        final double magnitude = Math.abs(value);
        if (magnitude >= 0.01 || magnitude == 0.0) {
            return String.format(java.util.Locale.ROOT, "%.3f", value);
        }
        return String.format(java.util.Locale.ROOT, "%.2e", value);
    }
}
