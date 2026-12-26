package dev.electromagnetic.sablecfs.client;

import dev.electromagnetic.sablecfs.sablecfs;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = sablecfs.MOD_ID, value = Dist.CLIENT)
public final class ElectronGunRenderer {
    private ElectronGunRenderer() {
    }

    @SubscribeEvent
    static void onRenderLevel(final RenderLevelStageEvent event) {
        ElectronGunClientState.render(event);
    }
}
