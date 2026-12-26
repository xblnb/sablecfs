package dev.electromagnetic.sablecfs.bridge;

import dev.electromagnetic.sablecfs.fem.ElectricPotentialProblem;
import dev.electromagnetic.sablecfs.fem.VoxelGrid;
import dev.electromagnetic.sablecfs.material.BlockMaterials;
import dev.electromagnetic.sablecfs.material.MaterialSpec;
import dev.electromagnetic.sablecfs.material.MaterialTable;
import dev.electromagnetic.sablecfs.mesh.AabbSolid;
import dev.electromagnetic.sablecfs.mesh.SubLevelAABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Maps Sable collision blocks and terminal rules to a scalar electric-potential problem. */
public final class SableElectricBridge {
    private static final int DEFAULT_FINE_CELLS = 24;
    private static final int MAX_CELLS = 40000;
    private static final int MAX_OUTER_SIDES = 6;
    private static final double OUTER_GROWTH = 1.6;
    private static final double CONDUCTOR_RELATIVE_PERMITTIVITY = 1.0e12;

    public record Prepared(SubLevelSnapshot snapshot, ElectricPotentialProblem problem) {
        public Prepared {
            Objects.requireNonNull(snapshot, "snapshot");
            Objects.requireNonNull(problem, "problem");
        }
    }

    private SableElectricBridge() {
    }

    public static Prepared prepare(final SubLevelSnapshot snapshot,
                                   final MaterialTable materials,
                                   final List<ElectricTerminalRule> terminals) {
        return new Prepared(snapshot, buildProblem(snapshot, materials, terminals));
    }

    public static ElectricPotentialProblem buildProblem(final SubLevelSnapshot snapshot,
                                                         final MaterialTable materials,
                                                         final List<ElectricTerminalRule> terminals) {
        return buildProblem(snapshot, materials, terminals, DEFAULT_FINE_CELLS);
    }

    public static ElectricPotentialProblem buildProblem(final SubLevelSnapshot snapshot,
                                                         final MaterialTable materials,
                                                         final List<ElectricTerminalRule> terminals,
                                                         final int fineCellsAlongLongestAxis) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(materials, "materials");
        Objects.requireNonNull(terminals, "terminals");
        if (terminals.isEmpty()) {
            throw new IllegalArgumentException("at least one terminal rule is required");
        }
        final VoxelGrid grid = buildGrid(snapshot.solid(), fineCellsAlongLongestAxis);
        final AabbSolid solid = snapshot.solid();
        final List<LocalBlock> localBlocks = new ArrayList<>(snapshot.blocks().size());
        for (final SubLevelAABB.BlockBox block : snapshot.blocks()) {
            final String blockId = BlockMaterials.blockId(block.state());
            int terminal = -1;
            for (int rule = 0; rule < terminals.size(); rule++) {
                if (terminals.get(rule).blockIds().test(blockId)) {
                    if (terminal >= 0) {
                        throw new IllegalArgumentException(
                                "block id matches more than one terminal rule: " + blockId);
                    }
                    terminal = rule;
                }
            }
            final MaterialSpec material = BlockMaterials.resolve(materials, block.state());
            final var box = block.box();
            localBlocks.add(new LocalBlock(
                    box.minX - solid.originX(), box.minY - solid.originY(), box.minZ - solid.originZ(),
                    box.maxX - solid.originX(), box.maxY - solid.originY(), box.maxZ - solid.originZ(),
                    terminal, material.relativePermittivity()));
        }
        final List<LocalBlock> blocks = List.copyOf(localBlocks);
        final ElectricPotentialProblem.Builder builder = ElectricPotentialProblem.builder()
                .grid(grid)
                .permittivityLookup((x, y, z) -> permittivityAt(blocks, x, y, z));
        for (int rule = 0; rule < terminals.size(); rule++) {
            final int terminal = rule;
            builder.terminal(terminals.get(rule).name(), terminals.get(rule).voltage(),
                    (i, j, k) -> matchesTerminal(blocks, terminal,
                            grid.centreX(i), grid.centreY(j), grid.centreZ(k)));
        }
        return builder.build();
    }

    private static VoxelGrid buildGrid(final AabbSolid solid, final int fineCells) {
        final int requested = Math.max(4, fineCells);
        final double longestHalf = Math.max(solid.halfExtentX(),
                Math.max(solid.halfExtentY(), solid.halfExtentZ()));
        double spacing = Math.max(2.0 * longestHalf / requested, 1.0e-6);
        for (int attempt = 0; attempt < 200; attempt++) {
            final double halfX = Math.max(solid.halfExtentX() + 2.0 * spacing, 2.0 * spacing);
            final double halfY = Math.max(solid.halfExtentY() + 2.0 * spacing, 2.0 * spacing);
            final double halfZ = Math.max(solid.halfExtentZ() + 2.0 * spacing, 2.0 * spacing);
            final int nx = fineCount(halfX, spacing);
            final int ny = fineCount(halfY, spacing);
            final int nz = fineCount(halfZ, spacing);
            for (int sides = MAX_OUTER_SIDES; sides >= 0; sides--) {
                final long cells = (long) (nx + 2 * sides)
                        * (ny + 2 * sides) * (nz + 2 * sides);
                if (cells <= MAX_CELLS) {
                    return VoxelGrid.rectangular(0.0, 0.0, 0.0,
                            halfX, halfY, halfZ, spacing, sides, OUTER_GROWTH);
                }
            }
            spacing *= 1.1;
        }
        throw new IllegalStateException("could not fit the electric grid within " + MAX_CELLS + " cells");
    }

    private static double permittivityAt(final List<LocalBlock> blocks,
                                         final double x, final double y, final double z) {
        double materialPermittivity = 1.0;
        boolean foundMaterial = false;
        for (final LocalBlock block : blocks) {
            if (!block.contains(x, y, z)) {
                continue;
            }
            if (block.terminal() >= 0) {
                return CONDUCTOR_RELATIVE_PERMITTIVITY;
            }
            if (!foundMaterial) {
                materialPermittivity = block.relativePermittivity();
                foundMaterial = true;
            }
        }
        return materialPermittivity;
    }

    private static boolean matchesTerminal(final List<LocalBlock> blocks, final int terminal,
                                            final double x, final double y, final double z) {
        for (final LocalBlock block : blocks) {
            if (block.terminal() == terminal && block.contains(x, y, z)) {
                return true;
            }
        }
        return false;
    }

    private static int fineCount(final double halfExtent, final double spacing) {
        return Math.max(4, (int) Math.round(2.0 * halfExtent / spacing));
    }

    private record LocalBlock(double minX, double minY, double minZ,
                              double maxX, double maxY, double maxZ,
                              int terminal, double relativePermittivity) {
        private boolean contains(final double x, final double y, final double z) {
            return x >= minX && x <= maxX
                    && y >= minY && y <= maxY
                    && z >= minZ && z <= maxZ;
        }
    }
}
