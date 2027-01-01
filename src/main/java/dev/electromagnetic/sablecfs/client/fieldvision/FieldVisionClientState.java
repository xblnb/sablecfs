package dev.electromagnetic.sablecfs.client.fieldvision;

import dev.electromagnetic.sablecfs.network.FieldVisionRequestPayload;
import dev.electromagnetic.sablecfs.network.FieldVisionSamplesPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Client render cache and lightweight refresh ping. No solver code runs on the client. */
public final class FieldVisionClientState {
    private static final int REFRESH_TICKS = 5;
    private static FieldVisionMode mode = FieldVisionMode.OFF;
    private static FieldVisionSamplesPayload snapshot;
    private static ClientLevel snapshotLevel;
    private static int refreshTicks;

    private FieldVisionClientState() {
    }

    public static FieldVisionMode mode() {
        return mode;
    }

    public static boolean isActive() {
        return mode != FieldVisionMode.OFF;
    }

    public static FieldVisionSamplesPayload snapshot() {
        return snapshot;
    }

    public static boolean snapshotForCurrentLevel() {
        final Minecraft minecraft = Minecraft.getInstance();
        return snapshot != null && snapshotLevel != null && minecraft.level == snapshotLevel;
    }

    public static void cycleMode() {
        mode = mode.next();
        snapshot = null;
        snapshotLevel = null;
        refreshTicks = 0;
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        minecraft.player.displayClientMessage(Component.translatable(
                "message.sablecfs.field_vision.mode." + mode.key()), true);
        if (mode != FieldVisionMode.OFF) {
            requestNow();
        }
    }

    public static void tick() {
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            snapshot = null;
            snapshotLevel = null;
            return;
        }
        if (snapshot != null && snapshotLevel != minecraft.level) {
            snapshot = null;
            snapshotLevel = null;
        }
        if (mode == FieldVisionMode.OFF || minecraft.getConnection() == null) {
            return;
        }
        if (refreshTicks++ >= REFRESH_TICKS) {
            refreshTicks = 0;
            requestNow();
        }
    }

    public static void requestNow() {
        if (mode == FieldVisionMode.OFF) {
            return;
        }
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.getConnection() != null) {
            PacketDistributor.sendToServer(new FieldVisionRequestPayload(mode.code()));
        }
    }

    public static void accept(final FieldVisionSamplesPayload payload) {
        if (mode == FieldVisionMode.OFF) {
            return;
        }
        snapshot = payload;
        snapshotLevel = Minecraft.getInstance().level;
    }

    public static Component statusText() {
        return Component.translatable("message.sablecfs.field_vision.mode." + mode.key());
    }
}
