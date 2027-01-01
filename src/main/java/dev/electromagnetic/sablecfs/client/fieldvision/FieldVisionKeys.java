package dev.electromagnetic.sablecfs.client.fieldvision;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

public final class FieldVisionKeys {
    public static final String CATEGORY = "key.categories.sablecfs";
    private static KeyMapping fieldVision;

    private FieldVisionKeys() {
    }

    public static void register(final RegisterKeyMappingsEvent event) {
        fieldVision = new KeyMapping("key.sablecfs.field_vision", InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_V, CATEGORY);
        event.register(fieldVision);
    }

    public static void poll() {
        if (fieldVision == null) {
            return;
        }
        while (fieldVision.consumeClick()) {
            FieldVisionClientState.cycleMode();
        }
    }
}
