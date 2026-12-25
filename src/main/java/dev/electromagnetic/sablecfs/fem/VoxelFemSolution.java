package dev.electromagnetic.sablecfs.fem;

public final class VoxelFemSolution implements FieldSolution {

    private final VoxelFieldProblem problem;
    private final VoxelGrid grid;
    private final double[] bField;
    private final double[] hField;
    private final double[] cellMu;
    private final double energy;
    private final long versionStamp;
    private final int nonlinearIterations;

    VoxelFemSolution(VoxelFieldProblem problem, VoxelGrid grid, double[] bField, double[] hField,
                     double[] cellMu, double energy, long versionStamp, int nonlinearIterations) {
        this.problem = problem;
        this.grid = grid;
        this.bField = bField;
        this.hField = hField;
        this.cellMu = cellMu;
        this.energy = energy;
        this.versionStamp = versionStamp;
        this.nonlinearIterations = nonlinearIterations;
    }

    public VoxelGrid grid() {
        return grid;
    }

    public int cells() {
        return grid.cellCount();
    }

    public int nonlinearIterations() {
        return nonlinearIterations;
    }

    public double relativePermeabilityAt(double x, double y, double z) {
        if (!grid.contains(x, y, z)) {
            return 1.0;
        }
        int i = grid.locateX(x);
        int j = grid.locateY(y);
        int k = grid.locateZ(z);
        int cell = grid.index(i, j, k);
        return cellMu[cell] / EmConstants.MU_0;
    }

    private double interpolate(double[] field, double x, double y, double z, int component) {
        int i = grid.locateX(x);
        int j = grid.locateY(y);
        int k = grid.locateZ(z);
        double fx = VoxelGrid.fraction(x, grid.centreX(i), grid.centreX(i + 1));
        double fy = VoxelGrid.fraction(y, grid.centreY(j), grid.centreY(j + 1));
        double fz = VoxelGrid.fraction(z, grid.centreZ(k), grid.centreZ(k + 1));
        int ny = grid.ny();
        int base = grid.index(i, j, k);
        int dx = ny * grid.nz();
        int dy = grid.nz();
        double c000 = field[(base) * 3 + component];
        double c100 = field[(base + dx) * 3 + component];
        double c010 = field[(base + dy) * 3 + component];
        double c110 = field[(base + dx + dy) * 3 + component];
        double c001 = field[(base + 1) * 3 + component];
        double c101 = field[(base + dx + 1) * 3 + component];
        double c011 = field[(base + dy + 1) * 3 + component];
        double c111 = field[(base + dx + dy + 1) * 3 + component];
        double c00 = c000 + (c100 - c000) * fx;
        double c10 = c010 + (c110 - c010) * fx;
        double c01 = c001 + (c101 - c001) * fx;
        double c11 = c011 + (c111 - c011) * fx;
        double c0 = c00 + (c10 - c00) * fy;
        double c1 = c01 + (c11 - c01) * fy;
        return c0 + (c1 - c0) * fz;
    }

    @Override
    public long version() {
        return versionStamp;
    }

    @Override
    public boolean covers(double x, double y, double z) {
        return grid.contains(x, y, z);
    }

    @Override
    public void sampleB(double x, double y, double z, double[] out) {
        if (!grid.contains(x, y, z)) {
            out[0] = 0.0;
            out[1] = 0.0;
            out[2] = 0.0;
            return;
        }
        out[0] = interpolate(bField, x, y, z, 0);
        out[1] = interpolate(bField, x, y, z, 1);
        out[2] = interpolate(bField, x, y, z, 2);
    }

    @Override
    public void sampleH(double x, double y, double z, double[] out) {
        if (!grid.contains(x, y, z)) {
            out[0] = 0.0;
            out[1] = 0.0;
            out[2] = 0.0;
            return;
        }
        out[0] = interpolate(hField, x, y, z, 0);
        out[1] = interpolate(hField, x, y, z, 1);
        out[2] = interpolate(hField, x, y, z, 2);
    }

    @Override
    public void sampleE(double x, double y, double z, double[] out) {
        out[0] = 0.0;
        out[1] = 0.0;
        out[2] = 0.0;
    }

    @Override
    public double energyJoules() {
        return energy;
    }

    @Override
    public double fluxThroughDisc(double centreX, double centreY, double centreZ,
                                  double normalX, double normalY, double normalZ,
                                  double radius, int turns) {
        if (!(radius > 0.0)) {
            return 0.0;
        }
        double normalLength = Math.sqrt(normalX * normalX + normalY * normalY + normalZ * normalZ);
        if (!(normalLength > 0.0)) {
            return 0.0;
        }
        double nx = normalX / normalLength;
        double ny = normalY / normalLength;
        double nz = normalZ / normalLength;
        double helperX = Math.abs(nx) < 0.9 ? 1.0 : 0.0;
        double helperY = Math.abs(nx) < 0.9 ? 0.0 : 1.0;
        double ex = -nz * helperY;
        double ey = nz * helperX;
        double ez = nx * helperY - ny * helperX;
        double basis = Math.sqrt(ex * ex + ey * ey + ez * ez);
        ex /= basis;
        ey /= basis;
        ez /= basis;
        double fx = ny * ez - nz * ey;
        double fy = nz * ex - nx * ez;
        double fz = nx * ey - ny * ex;
        int rings = 4;
        int spokes = 12;
        double[] sample = new double[3];
        double total = 0.0;
        for (int ring = 1; ring <= rings; ring++) {
            double r = radius * ring / rings;
            double weight = (2.0 * ring - 1.0) / (double) (rings * rings);
            double area = Math.PI * radius * radius * weight;
            for (int spoke = 0; spoke < spokes; spoke++) {
                double angle = 2.0 * Math.PI * spoke / spokes;
                double cos = Math.cos(angle);
                double sin = Math.sin(angle);
                double px = centreX + r * (cos * ex + sin * fx);
                double py = centreY + r * (cos * ey + sin * fy);
                double pz = centreZ + r * (cos * ez + sin * fz);
                sampleB(px, py, pz, sample);
                total += (sample[0] * nx + sample[1] * ny + sample[2] * nz) * area / spokes;
            }
        }
        return total * turns;
    }

    public VoxelFieldProblem problem() {
        return problem;
    }
}
