package dev.electromagnetic.sablecfs.bridge;

import dev.electromagnetic.sablecfs.fem.ElectricCurrentProblem;
import dev.electromagnetic.sablecfs.fem.FloatingElectrostaticProblem;
import dev.electromagnetic.sablecfs.fem.VoxelGrid;
import dev.electromagnetic.sablecfs.material.BlockMaterials;
import dev.electromagnetic.sablecfs.material.MaterialSpec;
import dev.electromagnetic.sablecfs.material.MaterialTable;
import dev.electromagnetic.sablecfs.mesh.AabbSolid;
import dev.electromagnetic.sablecfs.mesh.SubLevelAABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Maps Sable sub-level blocks and MaterialTable properties to the floating-electrostatic
 * and steady-conduction problems. Coordinates use the same centred plot frame as the magnetic
 * and fixed-terminal electric bridges.
 */
public final class SableQuasistaticBridge {
    private static final int DEFAULT_FINE_CELLS = 24;
    private static final double ELECTRODE_PERMITTIVITY = 1.0e12;
    private static final double MIN_ELECTRODE_CONDUCTIVITY = 1.0e5;

    public record FloatingChargeRule(String name, double totalChargeCoulombs,
                                     Predicate<String> blockIds) {
        public FloatingChargeRule {
            validate(name, totalChargeCoulombs, blockIds);
        }
    }

    /** netCurrentAmperes is injected from this floating electrode into the conductor. */
    public record FloatingCurrentRule(String name, double netCurrentAmperes,
                                      Predicate<String> blockIds) {
        public FloatingCurrentRule {
            validate(name, netCurrentAmperes, blockIds);
        }
    }

    private SableQuasistaticBridge() {
    }

    private static void validate(final String name, final double value,
                                 final Predicate<String> blockIds) {
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("electrode name must not be empty");
        }
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("electrode constraint must be finite");
        }
        Objects.requireNonNull(blockIds, "blockIds");
    }

    public static FloatingElectrostaticProblem buildFloatingProblem(
            final SubLevelSnapshot snapshot, final MaterialTable materials,
            final List<ElectricTerminalRule> fixedTerminals,
            final List<FloatingChargeRule> floatingConductors) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(materials, "materials");
        Objects.requireNonNull(fixedTerminals, "fixedTerminals");
        Objects.requireNonNull(floatingConductors, "floatingConductors");
        final List<Block> blocks = buildBlocks(snapshot, materials, fixedTerminals, floatingConductors,
                ElectricTerminalRule::blockIds, FloatingChargeRule::blockIds);
        final VoxelGrid grid = SableElectricBridge.buildGrid(snapshot.solid(), DEFAULT_FINE_CELLS);
        final FloatingElectrostaticProblem.Builder builder = FloatingElectrostaticProblem.builder()
                .grid(grid)
                .permittivityLookup((x, y, z) -> {
                    for (final Block block : blocks) {
                        if (block.contains(x, y, z)) {
                            return block.electrode() ? ELECTRODE_PERMITTIVITY
                                    : block.material().relativePermittivity();
                        }
                    }
                    return 1.0;
                });
        for (int rule = 0; rule < fixedTerminals.size(); rule++) {
            final int index = rule;
            builder.fixed(fixedTerminals.get(rule).name(), fixedTerminals.get(rule).voltage(),
                    (i, j, k) -> matches(blocks, index, false, grid.centreX(i),
                            grid.centreY(j), grid.centreZ(k)));
        }
        for (int rule = 0; rule < floatingConductors.size(); rule++) {
            final int index = rule;
            builder.floating(floatingConductors.get(rule).name(),
                    floatingConductors.get(rule).totalChargeCoulombs(),
                    (i, j, k) -> matches(blocks, index, true, grid.centreX(i),
                            grid.centreY(j), grid.centreZ(k)));
        }
        return builder.build();
    }

    public static ElectricCurrentProblem buildCurrentProblem(
            final SubLevelSnapshot snapshot, final MaterialTable materials,
            final List<ElectricTerminalRule> fixedElectrodes,
            final List<FloatingCurrentRule> floatingElectrodes) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(materials, "materials");
        Objects.requireNonNull(fixedElectrodes, "fixedElectrodes");
        Objects.requireNonNull(floatingElectrodes, "floatingElectrodes");
        final List<Block> blocks = buildBlocks(snapshot, materials, fixedElectrodes, floatingElectrodes,
                ElectricTerminalRule::blockIds, FloatingCurrentRule::blockIds);
        final VoxelGrid grid = SableElectricBridge.buildGrid(snapshot.solid(), DEFAULT_FINE_CELLS);
        final ElectricCurrentProblem.Builder builder = ElectricCurrentProblem.builder()
                .grid(grid)
                .conductivityLookup((x, y, z) -> {
                    for (final Block block : blocks) {
                        if (block.contains(x, y, z)) {
                            final double sigma = block.material().electricalConductivity();
                            return block.electrode() ? Math.max(sigma, MIN_ELECTRODE_CONDUCTIVITY) : sigma;
                        }
                    }
                    return 0.0;
                });
        for (int rule = 0; rule < fixedElectrodes.size(); rule++) {
            final int index = rule;
            builder.fixed(fixedElectrodes.get(rule).name(), fixedElectrodes.get(rule).voltage(),
                    (i, j, k) -> matches(blocks, index, false, grid.centreX(i),
                            grid.centreY(j), grid.centreZ(k)));
        }
        for (int rule = 0; rule < floatingElectrodes.size(); rule++) {
            final int index = rule;
            builder.floating(floatingElectrodes.get(rule).name(),
                    floatingElectrodes.get(rule).netCurrentAmperes(),
                    (i, j, k) -> matches(blocks, index, true, grid.centreX(i),
                            grid.centreY(j), grid.centreZ(k)));
        }
        return builder.build();
    }

    private static <F, R> List<Block> buildBlocks(
            final SubLevelSnapshot snapshot, final MaterialTable materials,
            final List<F> fixed, final List<R> floating,
            final java.util.function.Function<F, Predicate<String>> fixedIds,
            final java.util.function.Function<R, Predicate<String>> floatingIds) {
        final AabbSolid solid = snapshot.solid();
        final List<Block> blocks = new ArrayList<>(snapshot.blocks().size());
        for (final SubLevelAABB.BlockBox block : snapshot.blocks()) {
            final String id = BlockMaterials.blockId(block.state());
            int matchedFixed = -1;
            int matchedFloating = -1;
            int matches = 0;
            for (int rule = 0; rule < fixed.size(); rule++) {
                if (fixedIds.apply(fixed.get(rule)).test(id)) {
                    matchedFixed = rule;
                    matches++;
                }
            }
            for (int rule = 0; rule < floating.size(); rule++) {
                if (floatingIds.apply(floating.get(rule)).test(id)) {
                    matchedFloating = rule;
                    matches++;
                }
            }
            if (matches > 1) {
                throw new IllegalArgumentException("block id matches more than one electrode: " + id);
            }
            final MaterialSpec material = BlockMaterials.resolve(materials, block.state());
            final var box = block.box();
            blocks.add(new Block(
                    box.minX - solid.originX(), box.minY - solid.originY(), box.minZ - solid.originZ(),
                    box.maxX - solid.originX(), box.maxY - solid.originY(), box.maxZ - solid.originZ(),
                    matchedFixed, matchedFloating, material));
        }
        return List.copyOf(blocks);
    }

    private static boolean matches(final List<Block> blocks, final int index, final boolean floating,
                                   final double x, final double y, final double z) {
        for (final Block block : blocks) {
            final int matched = floating ? block.floating() : block.fixed();
            if (matched == index && block.contains(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    private record Block(double minX, double minY, double minZ,
                         double maxX, double maxY, double maxZ,
                         int fixed, int floating, MaterialSpec material) {
        private boolean electrode() {
            return fixed >= 0 || floating >= 0;
        }

        private boolean contains(final double x, final double y, final double z) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }
}
