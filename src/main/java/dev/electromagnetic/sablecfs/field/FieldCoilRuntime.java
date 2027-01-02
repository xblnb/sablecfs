package dev.electromagnetic.sablecfs.field;

import dev.electromagnetic.sablecfs.bridge.SableFemRuntime;
import dev.electromagnetic.sablecfs.bridge.SableFieldRegistry;
import dev.electromagnetic.sablecfs.fem.AxisymmetricFieldProblem;
import dev.electromagnetic.sablecfs.fem.TimeHarmonicAxisymmetricSolution;
import dev.electromagnetic.sablecfs.fem.TimeHarmonicAxisymmetricSolver;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** One solver-backed harmonic field source per player, controlled by FieldCoilItem. */
public final class FieldCoilRuntime {
    public static final double FREQUENCY_HZ = 100.0;

    private FieldCoilRuntime() {
    }

    public static String fieldId(final ServerPlayer player) {
        return "fieldcoil:" + player.getUUID();
    }

    public static boolean place(final ServerLevel level, final ServerPlayer player,
                                final Vec3 origin, final Vec3 axis) {
        final AxisymmetricFieldProblem problem = AxisymmetricFieldProblem.builder()
                .origin(origin.x, origin.y, origin.z)
                .axis(axis.x, axis.y, axis.z)
                .coil(0.45, 0.08, 1000.0, 10.0, 0.0)
                .conductor(0.0, 0.28, -0.5, 0.5, 1.0e5)
                .grid(40, 80)
                .build();
        final TimeHarmonicAxisymmetricSolution solution =
                new TimeHarmonicAxisymmetricSolver(problem, FREQUENCY_HZ).solve();
        if (!solution.converged()) {
            return false;
        }
        SableFemRuntime.publishHarmonicField(level, fieldId(player), solution, 0.0);
        return true;
    }

    public static boolean clear(final ServerLevel level, final ServerPlayer player) {
        return SableFieldRegistry.removeWorld(level, fieldId(player));
    }
}
