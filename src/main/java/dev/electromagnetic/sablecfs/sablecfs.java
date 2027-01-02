package dev.electromagnetic.sablecfs;

import com.mojang.logging.LogUtils;
import dev.electromagnetic.sablecfs.content.item.ElectronGunItem;
import dev.electromagnetic.sablecfs.content.item.FieldCoilItem;
import dev.electromagnetic.sablecfs.network.ElectronGunNetwork;
import dev.electromagnetic.sablecfs.network.FieldVisionNetwork;
import dev.electromagnetic.sablecfs.bridge.SableFieldRegistry;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;

@Mod(sablecfs.MOD_ID)
public final class sablecfs {

    public static final String MOD_ID = "sablecfs";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredItem<ElectronGunItem> ELECTRON_GUN = ITEMS.registerItem(
            "electron_gun", ElectronGunItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<FieldCoilItem> FIELD_COIL = ITEMS.registerItem(
            "field_coil", FieldCoilItem::new, new Item.Properties().stacksTo(1));

    public sablecfs(IEventBus modEventBus, ModContainer modContainer) {
        ITEMS.register(modEventBus);
        modEventBus.addListener(ElectronGunNetwork::onRegisterPayloads);
        modEventBus.addListener(FieldVisionNetwork::onRegisterPayloads);
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::addCreative);
        NeoForge.EVENT_BUS.register(this);
    }

    private void addCreative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(ELECTRON_GUN);
            event.accept(FIELD_COIL);
        }
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("SableCFS common setup complete");
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        LOGGER.info("SableCFS server starting");
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        SableFieldRegistry.clearAll();
    }

}
