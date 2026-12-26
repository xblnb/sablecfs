package dev.electromagnetic.sablecfs.bridge;

import dev.electromagnetic.sablecfs.fem.ElectricPotentialSolution;
import dev.electromagnetic.sablecfs.fem.EmConstants;
import dev.electromagnetic.sablecfs.fem.VoxelGrid;
import dev.electromagnetic.sablecfs.mesh.AabbSolid;

import java.util.Objects;

/** Electrostatic Maxwell stress in air, integrated over an enclosing local box. */
public final class ElectricForceMath {
    private static final int FACE_SAMPLES = 8;
    private static final double SURFACE_MARGIN_IN_CELLS = 1.25;

    private ElectricForceMath() {
    }

    public static ForceMath.ForceTorque measure(final AabbSolid solid,
                                                final ElectricPotentialSolution solution,
                                                final double centerX,
                                                final double centerY,
                                                final double centerZ) {
        Objects.requireNonNull(solid, "solid");
        Objects.requireNonNull(solution, "solution");
        final VoxelGrid grid = solution.grid();
        final double margin = minimumCellWidth(grid) * SURFACE_MARGIN_IN_CELLS;
        final double hx = solid.halfExtentX() + margin;
        final double hy = solid.halfExtentY() + margin;
        final double hz = solid.halfExtentZ() + margin;
        if (!(hx > 0.0 && hy > 0.0 && hz > 0.0)
                || -hx < grid.minX() || hx > grid.maxX()
                || -hy < grid.minY() || hy > grid.maxY()
                || -hz < grid.minZ() || hz > grid.maxZ()) {
            throw new IllegalArgumentException("electric force surface lies outside the FEM domain");
        }

        final double[] field = new double[3];
        double fx = 0.0;
        double fy = 0.0;
        double fz = 0.0;
        double tx = 0.0;
        double ty = 0.0;
        double tz = 0.0;
        for (int face = 0; face < 6; face++) {
            final int axis = face / 2;
            final double sign = (face & 1) == 0 ? -1.0 : 1.0;
            final double uMin;
            final double uMax;
            final double vMin;
            final double vMax;
            final double fixed;
            if (axis == 0) {
                uMin = -hy;
                uMax = hy;
                vMin = -hz;
                vMax = hz;
                fixed = sign * hx;
            } else if (axis == 1) {
                uMin = -hx;
                uMax = hx;
                vMin = -hz;
                vMax = hz;
                fixed = sign * hy;
            } else {
                uMin = -hx;
                uMax = hx;
                vMin = -hy;
                vMax = hy;
                fixed = sign * hz;
            }
            final double du = (uMax - uMin) / FACE_SAMPLES;
            final double dv = (vMax - vMin) / FACE_SAMPLES;
            final double area = du * dv;
            for (int i = 0; i < FACE_SAMPLES; i++) {
                final double u = uMin + (i + 0.5) * du;
                for (int j = 0; j < FACE_SAMPLES; j++) {
                    final double v = vMin + (j + 0.5) * dv;
                    final double px;
                    final double py;
                    final double pz;
                    final double nx;
                    final double ny;
                    final double nz;
                    if (axis == 0) {
                        px = fixed;
                        py = u;
                        pz = v;
                        nx = sign;
                        ny = 0.0;
                        nz = 0.0;
                    } else if (axis == 1) {
                        px = u;
                        py = fixed;
                        pz = v;
                        nx = 0.0;
                        ny = sign;
                        nz = 0.0;
                    } else {
                        px = u;
                        py = v;
                        pz = fixed;
                        nx = 0.0;
                        ny = 0.0;
                        nz = sign;
                    }
                    solution.sampleE(px, py, pz, field);
                    final double ex = field[0];
                    final double ey = field[1];
                    final double ez = field[2];
                    final double en = ex * nx + ey * ny + ez * nz;
                    final double e2 = ex * ex + ey * ey + ez * ez;
                    final double tractionX = EmConstants.EPSILON_0 * (ex * en - 0.5 * e2 * nx);
                    final double tractionY = EmConstants.EPSILON_0 * (ey * en - 0.5 * e2 * ny);
                    final double tractionZ = EmConstants.EPSILON_0 * (ez * en - 0.5 * e2 * nz);
                    fx += tractionX * area;
                    fy += tractionY * area;
                    fz += tractionZ * area;
                    final double rx = px - centerX;
                    final double ry = py - centerY;
                    final double rz = pz - centerZ;
                    tx += (ry * tractionZ - rz * tractionY) * area;
                    ty += (rz * tractionX - rx * tractionZ) * area;
                    tz += (rx * tractionY - ry * tractionX) * area;
                }
            }
        }
        return new ForceMath.ForceTorque(fx, fy, fz, tx, ty, tz);
    }

    private static double minimumCellWidth(final VoxelGrid grid) {
        double minimum = Double.POSITIVE_INFINITY;
        for (int i = 0; i < grid.nx(); i++) {
            minimum = Math.min(minimum, grid.widthX(i));
        }
        for (int j = 0; j < grid.ny(); j++) {
            minimum = Math.min(minimum, grid.widthY(j));
        }
        for (int k = 0; k < grid.nz(); k++) {
            minimum = Math.min(minimum, grid.widthZ(k));
        }
        return minimum;
    }
}
