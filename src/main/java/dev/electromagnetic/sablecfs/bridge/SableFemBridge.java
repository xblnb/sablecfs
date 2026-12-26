package dev.electromagnetic.sablecfs.bridge;

import dev.electromagnetic.sablecfs.fem.FieldSolveService;
import dev.electromagnetic.sablecfs.fem.MagneticFieldSource;
import dev.electromagnetic.sablecfs.fem.VoxelFieldProblem;
import dev.electromagnetic.sablecfs.material.MaterialSpec;
import dev.electromagnetic.sablecfs.mesh.AabbSolid;
import dev.electromagnetic.sablecfs.mesh.SubLevelAABB;

import java.util.Objects;

/**
 * Builds voxel FEM problems from plot-local collision boxes. The problem's frame is centred on
 * the solid's local origin; the sub-level pose is kept on {@link Prepared#entry()} and is not
 * applied here.
 */
public final class SableFemBridge {
    private static final int TARGET_UNKNOWNS = 24000;
    private static final int MAX_UNKNOWNS = 40000;
    private static final int DEFAULT_FINE_CELLS = 24;
    private static final int MAX_OUTER_SIDES = 12;

    public record Prepared(SubLevelAABB.Entry entry, AabbSolid solid, VoxelFieldProblem problem) {
    }

    private SableFemBridge() {
    }

    public static Prepared prepare(final SubLevelAABB.Entry entry,
                                   final MagneticFieldSource localSource,
                                   final double muRelative,
                                   final double saturationTesla) {
        Objects.requireNonNull(entry, "entry");
        final AabbSolid solid = AabbSolid.centred(SubLevelAABB.collectPlotCollisionBoxes(entry));
        return new Prepared(entry, solid, buildProblem(solid, localSource, muRelative, saturationTesla));
    }

    public static VoxelFieldProblem buildProblem(final AabbSolid solid,
                                                  final MagneticFieldSource localSource,
                                                  final double muRelative,
                                                  final double saturationTesla) {
        return buildProblem(solid, localSource, muRelative, saturationTesla, DEFAULT_FINE_CELLS);
    }

    public static VoxelFieldProblem buildProblem(final AabbSolid solid,
                                                  final MagneticFieldSource localSource,
                                                  final MaterialSpec bodyMaterial) {
        return buildProblem(solid, localSource, bodyMaterial.relativePermeability(),
                bodyMaterial.saturationTesla(), DEFAULT_FINE_CELLS);
    }

    /**
     * Requests a resolution along the longest axis; the unknown budget takes precedence.
     * The source is evaluated in the same centred plot-local frame as the solid.
     */
    public static VoxelFieldProblem buildProblem(final AabbSolid solid,
                                                  final MagneticFieldSource localSource,
                                                  final double muRelative,
                                                  final double saturationTesla,
                                                  final int fineCellsAlongLongestAxis) {
        Objects.requireNonNull(solid, "solid");
        Objects.requireNonNull(localSource, "localSource");
        final int requestedCells = Math.max(4, fineCellsAlongLongestAxis);
        final double longestHalf = Math.max(solid.halfExtentX(),
                Math.max(solid.halfExtentY(), solid.halfExtentZ()));
        double spacing = Math.max(2.0 * longestHalf / requestedCells, 1.0e-6);

        for (int attempt = 0; attempt < 200; attempt++) {
            final double halfX = Math.max(solid.halfExtentX() + 2.0 * spacing, 2.0 * spacing);
            final double halfY = Math.max(solid.halfExtentY() + 2.0 * spacing, 2.0 * spacing);
            final double halfZ = Math.max(solid.halfExtentZ() + 2.0 * spacing, 2.0 * spacing);
            final int nx = fineCount(halfX, spacing);
            final int ny = fineCount(halfY, spacing);
            final int nz = fineCount(halfZ, spacing);
            final int sides = chooseSides(nx, ny, nz);
            final long unknowns = (long) (nx + 2 * sides - 2)
                    * (ny + 2 * sides - 2)
                    * (nz + 2 * sides - 2);
            if (unknowns >= 512 && unknowns <= MAX_UNKNOWNS) {
                return VoxelFieldProblem.builder()
                        .source(localSource)
                        .material(1.0, 0.0)
                        .material(muRelative, saturationTesla)
                        .materialLookup((x, y, z) -> solid.contains(x, y, z) ? 1 : 0)
                        .centre(0.0, 0.0, 0.0)
                        .fineRegion(halfX, halfY, halfZ, spacing)
                        .targetUnknowns(TARGET_UNKNOWNS)
                        .outerSides(sides)
                        .build();
            }
            spacing *= 1.1;
        }
        throw new IllegalStateException("could not fit the voxel grid within " + MAX_UNKNOWNS + " unknowns");
    }

    public static void submit(final FieldSolveService service, final Prepared prepared) {
        Objects.requireNonNull(service, "service");
        Objects.requireNonNull(prepared, "prepared");
        service.submitVoxel(prepared.problem());
    }

    private static int fineCount(final double halfExtent, final double spacing) {
        return Math.max(4, (int) Math.round(2.0 * halfExtent / spacing));
    }

    private static int chooseSides(final int nx, final int ny, final int nz) {
        int best = 2;
        for (int sides = 1; sides <= MAX_OUTER_SIDES; sides++) {
            final long unknowns = (long) (nx + 2 * sides - 2)
                    * (ny + 2 * sides - 2)
                    * (nz + 2 * sides - 2);
            if (unknowns <= MAX_UNKNOWNS) {
                best = sides;
            }
            if (unknowns >= TARGET_UNKNOWNS) {
                return sides;
            }
        }
        return best;
    }
}
