package dev.electromagnetic.sablecfs;

import dev.electromagnetic.sablecfs.client.fieldvision.FieldVisionClientState;
import dev.electromagnetic.sablecfs.client.fieldvision.FieldVisionHud;
import dev.electromagnetic.sablecfs.client.fieldvision.FieldVisionKeys;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@Mod(value = sablecfs.MOD_ID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = sablecfs.MOD_ID, value = Dist.CLIENT)
public final class sablecfsClient {

    public sablecfsClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener(FieldVisionKeys::register);
        modBus.addListener(FieldVisionHud::register);
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        sablecfs.LOGGER.debug("SableCFS client setup complete");
    }

    @SubscribeEvent
    static void onClientTick(final ClientTickEvent.Post event) {
        FieldVisionKeys.poll();
        FieldVisionClientState.tick();
    }
}
