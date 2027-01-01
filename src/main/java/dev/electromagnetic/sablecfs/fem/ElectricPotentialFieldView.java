package dev.electromagnetic.sablecfs.fem;

import java.util.concurrent.atomic.AtomicLong;

/** FieldSolution view of static electrostatics: only E is populated (B and H stay zero). */
public final class ElectricPotentialFieldView implements FieldSolution {
    private static final AtomicLong VERSION = new AtomicLong();

    private final ElectricPotentialSolution solution;
    private final long version = VERSION.incrementAndGet();

    public ElectricPotentialFieldView(final ElectricPotentialSolution solution) {
        if (solution == null) {
            throw new IllegalArgumentException("solution is required");
        }
        this.solution = solution;
    }

    public ElectricPotentialSolution solution() {
        return solution;
    }

    @Override
    public long version() {
        return version;
    }

    @Override
    public boolean covers(final double x, final double y, final double z) {
        final VoxelGrid grid = solution.grid();
        return x >= grid.minX() && x <= grid.maxX()
                && y >= grid.minY() && y <= grid.maxY()
                && z >= grid.minZ() && z <= grid.maxZ();
    }

    @Override
    public void sampleB(final double x, final double y, final double z, final double[] out) {
        out[0] = 0.0;
        out[1] = 0.0;
        out[2] = 0.0;
    }

    @Override
    public void sampleH(final double x, final double y, final double z, final double[] out) {
        sampleB(x, y, z, out);
    }

    @Override
    public void sampleE(final double x, final double y, final double z, final double[] out) {
        solution.sampleE(x, y, z, out);
    }

    @Override
    public double energyJoules() {
        return solution.energyJoules();
    }

    @Override
    public double fluxThroughDisc(final double centreX, final double centreY, final double centreZ,
                                  final double normalX, final double normalY, final double normalZ,
                                  final double radius, final int turns) {
        return 0.0;
    }
}
