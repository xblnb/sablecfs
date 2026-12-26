package dev.electromagnetic.sablecfs.beam;

import dev.electromagnetic.sablecfs.content.item.ElectronGunItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Shared world-space muzzle point for the server trajectory and the client selection line. */
public final class ElectronGunMuzzle {
    private ElectronGunMuzzle() {
    }

    public static Vec3 at(final Player player, final float partialTick) {
        final Vec3 eye = player.getEyePosition(partialTick);
        final Vec3 look = player.getViewVector(partialTick).normalize();
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() < 1.0e-8) {
            right = new Vec3(1.0, 0.0, 0.0);
        } else {
            right = right.normalize();
        }
        final double side = player.getMainHandItem().getItem() instanceof ElectronGunItem ? 1.0 : -1.0;
        return eye.add(right.scale(0.28 * side))
                .add(0.0, -0.16, 0.0)
                .add(look.scale(0.30));
    }
}
