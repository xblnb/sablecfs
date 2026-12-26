package dev.electromagnetic.sablecfs.bridge;

import dev.electromagnetic.sablecfs.sablecfs;
import dev.electromagnetic.sablecfs.fem.ElectricPotentialProblem;
import dev.electromagnetic.sablecfs.fem.ElectricPotentialSolution;
import dev.electromagnetic.sablecfs.fem.ElectricPotentialSolver;
import dev.electromagnetic.sablecfs.fem.MagneticFieldSource;
import dev.electromagnetic.sablecfs.fem.VoxelFemSolver;
import dev.electromagnetic.sablecfs.fem.VoxelFieldProblem;
import dev.electromagnetic.sablecfs.material.MaterialTable;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/** One background solver thread; completed impulses are drained on Sable's pre-physics tick. */
public final class SableFemRuntime {
    private static final ExecutorService SOLVER = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "sablecfs-fem");
        thread.setDaemon(true);
        return thread;
    });
    private static final Set<UUID> IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static final ConcurrentLinkedQueue<CompletedForce> COMPLETED = new ConcurrentLinkedQueue<>();

    public record CompletedForce(ServerSubLevel subLevel, UUID id, ForceMath.ForceTorque forceTorque) {
    }

    private SableFemRuntime() {
    }

    /** Must be called on the server thread; the solve itself runs on the worker. */
    public static boolean submit(final ServerSubLevel subLevel,
                                  final MagneticFieldSource localSource,
                                  final double muRelative,
                                  final double saturationTesla) {
        Objects.requireNonNull(subLevel, "subLevel");
        Objects.requireNonNull(localSource, "localSource");
        if (subLevel.isRemoved() || IN_FLIGHT.contains(subLevel.getUniqueId())) {
            return false;
        }
        final SubLevelSnapshot snapshot = SubLevelSnapshot.capture(subLevel);
        return enqueue(subLevel, () -> solveMagnetic(snapshot, localSource, muRelative, saturationTesla));
    }

    public static boolean submitElectric(final ServerSubLevel subLevel,
                                          final MaterialTable materials,
                                          final List<ElectricTerminalRule> terminals) {
        Objects.requireNonNull(subLevel, "subLevel");
        Objects.requireNonNull(materials, "materials");
        Objects.requireNonNull(terminals, "terminals");
        if (subLevel.isRemoved() || IN_FLIGHT.contains(subLevel.getUniqueId())) {
            return false;
        }
        final SubLevelSnapshot snapshot = SubLevelSnapshot.capture(subLevel);
        return enqueue(subLevel, () -> solveElectric(snapshot, materials, terminals));
    }

    private static boolean enqueue(final ServerSubLevel subLevel,
                                   final Supplier<ForceMath.ForceTorque> work) {
        final UUID id = subLevel.getUniqueId();
        if (!IN_FLIGHT.add(id)) {
            return false;
        }
        try {
            SOLVER.execute(() -> {
                try {
                    final ForceMath.ForceTorque forceTorque = work.get();
                    if (forceTorque != null && forceTorque.isFinite()) {
                        COMPLETED.add(new CompletedForce(subLevel, id, forceTorque));
                    }
                } catch (RuntimeException error) {
                    sablecfs.LOGGER.warn("SableCFS FEM solve failed for {}", id, error);
                } finally {
                    IN_FLIGHT.remove(id);
                }
            });
            return true;
        } catch (RuntimeException error) {
            IN_FLIGHT.remove(id);
            throw error;
        }
    }

    private static ForceMath.ForceTorque solveMagnetic(final SubLevelSnapshot snapshot,
                                                        final MagneticFieldSource localSource,
                                                        final double muRelative,
                                                        final double saturationTesla) {
        final VoxelFieldProblem problem = SableFemBridge.buildProblem(
                snapshot.solid(), localSource, muRelative, saturationTesla);
        final VoxelFemSolver.Result result = new VoxelFemSolver(problem).solve();
        if (!result.converged() || result.solution() == null) {
            return null;
        }
        return ForceMath.measureAt(snapshot.solid(), result.solution(),
                snapshot.centerOfMassLocal().x(),
                snapshot.centerOfMassLocal().y(),
                snapshot.centerOfMassLocal().z());
    }

    private static ForceMath.ForceTorque solveElectric(final SubLevelSnapshot snapshot,
                                                       final MaterialTable materials,
                                                       final List<ElectricTerminalRule> terminals) {
        final ElectricPotentialProblem problem = SableElectricBridge.buildProblem(
                snapshot, materials, terminals);
        final ElectricPotentialSolution solution = new ElectricPotentialSolver(problem).solve();
        if (!solution.converged()) {
            return null;
        }
        return ElectricForceMath.measure(snapshot.solid(), solution,
                snapshot.centerOfMassLocal().x(),
                snapshot.centerOfMassLocal().y(),
                snapshot.centerOfMassLocal().z());
    }

    /** Applies queued impulses to the handles owned by this physics system. */
    public static int drain(final SubLevelPhysicsSystem physicsSystem, final double timeStep) {
        Objects.requireNonNull(physicsSystem, "physicsSystem");
        int applied = 0;
        CompletedForce completed;
        while ((completed = COMPLETED.poll()) != null) {
            final ServerSubLevel subLevel = completed.subLevel();
            if (subLevel.isRemoved() || subLevel.getLevel() != physicsSystem.getLevel()) {
                continue;
            }
            final RigidBodyHandle handle = physicsSystem.getPhysicsHandle(subLevel);
            if (SableForceFeedback.applyDirectional(handle, completed.forceTorque(), timeStep)) {
                applied++;
            }
        }
        return applied;
    }

    public static int pendingSolves() {
        return IN_FLIGHT.size();
    }
}
