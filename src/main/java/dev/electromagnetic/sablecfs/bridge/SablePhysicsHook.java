package dev.electromagnetic.sablecfs.bridge;

import dev.electromagnetic.sablecfs.sablecfs;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import java.util.concurrent.atomic.AtomicLong;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * Minimal Sable physics entry point. Field sampling and force application will attach here.
 */
@EventBusSubscriber(modid = sablecfs.MOD_ID)
public final class SablePhysicsHook {

    private static final AtomicLong OBSERVED_TICKS = new AtomicLong();

    private SablePhysicsHook() {
    }

    public static long observedTicks() {
        return OBSERVED_TICKS.get();
    }

    @SubscribeEvent
    public static void onPrePhysicsTick(ForgeSablePrePhysicsTickEvent event) {
        OBSERVED_TICKS.incrementAndGet();
        SableFemRuntime.drain(event.getPhysicsSystem(), event.getTimeStep());
    }
}
