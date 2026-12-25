package dev.electromagnetic.sablecfs.fem;

public final class AxisymmetricFemSolution implements FieldSolution, VectorPotentialField {

    private static final double[] LOCAL = new double[2];
    private static final double[] FIELD = new double[2];
    private static final double[] GAUSS3 = {-0.7745966692414834, 0.0, 0.7745966692414834};
    private static final double[] WEIGHT3 = {5.0 / 9.0, 8.0 / 9.0, 5.0 / 9.0};

    private final AxisymmetricFieldProblem problem;
    private final double[] radial;
    private final double[] axial;
    private final int radialCount;
    private final int axialCount;
    private final double[][] vectorPotential;
    private final double[][] radialField;
    private final double[][] axialField;
    private final double[] cellMu;
    private final double energy;
    private final long versionStamp;
    private final int cells;

    AxisymmetricFemSolution(AxisymmetricFieldProblem problem, double[] radial, double[] axial, int[][] index,
                            double[] solution, double[] cellMu, int radialCount, int axialCount,
                            long versionStamp, int cells) {
        this.problem = problem;
        this.radial = radial;
        this.axial = axial;
        this.radialCount = radialCount;
        this.axialCount = axialCount;
        this.cellMu = cellMu;
        this.versionStamp = versionStamp;
        this.cells = cells;
        this.vectorPotential = new double[radialCount][axialCount];
        for (int i = 0; i < radialCount; i++) {
            for (int j = 0; j < axialCount; j++) {
                int row = index[i][j];
                if (row >= 0) {
                    vectorPotential[i][j] = solution[row];
                }
            }
        }
        this.radialField = new double[radialCount][axialCount];
        this.axialField = new double[radialCount][axialCount];
        recoverFields();
        this.energy = integrateEnergy();
    }

    private void recoverFields() {
        for (int i = 0; i < radialCount; i++) {
            for (int j = 0; j < axialCount; j++) {
                if (j > 0 && j < axialCount - 1) {
                    radialField[i][j] = -(vectorPotential[i][j + 1] - vectorPotential[i][j - 1])
                            / (axial[j + 1] - axial[j - 1]);
                } else if (j == 0) {
                    radialField[i][j] = -(vectorPotential[i][1] - vectorPotential[i][0])
                            / (axial[1] - axial[0]);
                } else {
                    radialField[i][j] = -(vectorPotential[i][j] - vectorPotential[i][j - 1])
                            / (axial[j] - axial[j - 1]);
                }
            }
        }
        for (int j = 0; j < axialCount; j++) {
            for (int i = 1; i < radialCount - 1; i++) {
                axialField[i][j] = (radial[i + 1] * vectorPotential[i + 1][j]
                        - radial[i - 1] * vectorPotential[i - 1][j])
                        / (radial[i] * (radial[i + 1] - radial[i - 1]));
            }
            axialField[0][j] = 2.0 * vectorPotential[1][j] / radial[1];
            axialField[radialCount - 1][j] = axialField[radialCount - 2][j];
        }
    }

    private double integrateEnergy() {
        double total = 0.0;
        for (int i = 0; i < radialCount - 1; i++) {
            double r0 = radial[i];
            double r1 = radial[i + 1];
            for (int j = 0; j < axialCount - 1; j++) {
                double z0 = axial[j];
                double z1 = axial[j + 1];
                double mu = cellMu[i * (axialCount - 1) + j];
                double a00 = vectorPotential[i][j];
                double a10 = vectorPotential[i + 1][j];
                double a11 = vectorPotential[i + 1][j + 1];
                double a01 = vectorPotential[i][j + 1];
                for (int xi = 0; xi < GAUSS3.length; xi++) {
                    for (int eta = 0; eta < GAUSS3.length; eta++) {
                        double r = 0.5 * (r0 + r1) + 0.5 * (r1 - r0) * GAUSS3[xi];
                        double z = 0.5 * (z0 + z1) + 0.5 * (z1 - z0) * GAUSS3[eta];
                        double sx = (r - r0) / (r1 - r0);
                        double sy = (z - z0) / (z1 - z0);
                        double n0 = (1 - sx) * (1 - sy);
                        double n1 = sx * (1 - sy);
                        double n2 = sx * sy;
                        double n3 = (1 - sx) * sy;
                        double nr0 = -(1 - sy) / (r1 - r0);
                        double nr1 = (1 - sy) / (r1 - r0);
                        double nr2 = sy / (r1 - r0);
                        double nr3 = -sy / (r1 - r0);
                        double nz0 = -(1 - sx) / (z1 - z0);
                        double nz1 = -sx / (z1 - z0);
                        double nz2 = sx / (z1 - z0);
                        double nz3 = (1 - sx) / (z1 - z0);
                        double a = n0 * a00 + n1 * a10 + n2 * a11 + n3 * a01;
                        double ar = nr0 * a00 + nr1 * a10 + nr2 * a11 + nr3 * a01;
                        double az = nz0 * a00 + nz1 * a10 + nz2 * a11 + nz3 * a01;
                        double br = -az;
                        double bz = (a + r * ar) / r;
                        double b2 = br * br + bz * bz;
                        total += 0.25 * (r1 - r0) * (z1 - z0) * WEIGHT3[xi] * WEIGHT3[eta]
                                * (b2 / (2.0 * mu)) * r;
                    }
                }
            }
        }
        return 2.0 * Math.PI * total;
    }

    public double[] radialGrid() {
        return radial.clone();
    }

    public double[] axialGrid() {
        return axial.clone();
    }

    public int radialCount() {
        return radialCount;
    }

    public int axialCount() {
        return axialCount;
    }

    public int cells() {
        return cells;
    }

    public int nodeCount() {
        return radialCount * axialCount;
    }

    public double relativePermeabilityAt(double rho, double z) {
        return problem.relativePermeability(rho, z);
    }

    private void toLocal(double x, double y, double z, double[] out) {
        double dx = x - problem.originX();
        double dy = y - problem.originY();
        double dz = z - problem.originZ();
        double ux = problem.axisX();
        double uy = problem.axisY();
        double uz = problem.axisZ();
        double along = dx * ux + dy * uy + dz * uz;
        double px = dx - along * ux;
        double py = dy - along * uy;
        double pz = dz - along * uz;
        out[0] = Math.sqrt(px * px + py * py + pz * pz);
        out[1] = along;
    }

    private void sampleLocal(double rho, double z) {
        double clampedRho = Math.max(0.0, Math.min(radial[radialCount - 1], rho));
        double clampedZ = Math.max(axial[0], Math.min(axial[axialCount - 1], z));
        if (clampedRho <= 1.0e-12) {
            FIELD[0] = 0.0;
            double[] w = new double[3];
            int start = stencil(axial, clampedZ);
            lagrangeValue(axial, start, clampedZ, w);
            double a1 = w[0] * vectorPotential[1][start] + w[1] * vectorPotential[1][start + 1]
                    + w[2] * vectorPotential[1][start + 2];
            FIELD[1] = 2.0 * a1 / radial[1];
            return;
        }
        double[] wr = new double[3];
        double[] dwr = new double[3];
        double[] wz = new double[3];
        double[] dwz = new double[3];
        int rs = stencil(radial, clampedRho);
        int zs = stencil(axial, clampedZ);
        lagrangeValue(radial, rs, clampedRho, wr);
        lagrangeDerivative(radial, rs, clampedRho, dwr);
        lagrangeValue(axial, zs, clampedZ, wz);
        lagrangeDerivative(axial, zs, clampedZ, dwz);
        double dz = 0.0;
        double dg = 0.0;
        for (int b = 0; b < 3; b++) {
            double a0 = 0.0;
            double a1 = 0.0;
            double a2 = 0.0;
            a0 = vectorPotential[rs][zs + b];
            a1 = vectorPotential[rs + 1][zs + b];
            a2 = vectorPotential[rs + 2][zs + b];
            double aAtZ = wr[0] * a0 + wr[1] * a1 + wr[2] * a2;
            dz += wz[b] * (dwz[0] * 0.0);
            dz += wz[b] * 0.0;
            double g0 = radial[rs] * a0;
            double g1 = radial[rs + 1] * a1;
            double g2 = radial[rs + 2] * a2;
            double gAtZ = wz[b] * (wr[0] * g0 + wr[1] * g1 + wr[2] * g2);
            dg += gAtZ;
            if (b == 0) {
                FIELD[0] = 0.0;
            }
        }
        dg = 0.0;
        double radialDerivative = 0.0;
        double axialDerivative = 0.0;
        for (int b = 0; b < 3; b++) {
            double g0 = radial[rs] * vectorPotential[rs][zs + b];
            double g1 = radial[rs + 1] * vectorPotential[rs + 1][zs + b];
            double g2 = radial[rs + 2] * vectorPotential[rs + 2][zs + b];
            radialDerivative += wz[b] * (dwr[0] * g0 + dwr[1] * g1 + dwr[2] * g2);
        }
        for (int a = 0; a < 3; a++) {
            double a0 = vectorPotential[rs + a][zs];
            double a1 = vectorPotential[rs + a][zs + 1];
            double a2 = vectorPotential[rs + a][zs + 2];
            axialDerivative += wr[a] * (dwz[0] * a0 + dwz[1] * a1 + dwz[2] * a2);
        }
        FIELD[0] = -axialDerivative;
        FIELD[1] = radialDerivative / clampedRho;
    }

    private static int stencil(double[] grid, double value) {
        int i = AxisymmetricFemSolver.locateInterval(grid, value);
        int count = grid.length;
        if (i >= count - 2) {
            return count - 3;
        }
        if (i <= 0) {
            return 0;
        }
        double left = value - grid[i];
        double right = grid[i + 1] - value;
        return left <= right ? i - 1 : i;
    }

    private static void lagrangeValue(double[] grid, int start, double x, double[] out) {
        double x0 = grid[start];
        double x1 = grid[start + 1];
        double x2 = grid[start + 2];
        out[0] = (x - x1) * (x - x2) / ((x0 - x1) * (x0 - x2));
        out[1] = (x - x0) * (x - x2) / ((x1 - x0) * (x1 - x2));
        out[2] = (x - x0) * (x - x1) / ((x2 - x0) * (x2 - x1));
    }

    private static void lagrangeDerivative(double[] grid, int start, double x, double[] out) {
        double x0 = grid[start];
        double x1 = grid[start + 1];
        double x2 = grid[start + 2];
        out[0] = (2.0 * x - x1 - x2) / ((x0 - x1) * (x0 - x2));
        out[1] = (2.0 * x - x0 - x2) / ((x1 - x0) * (x1 - x2));
        out[2] = (2.0 * x - x0 - x1) / ((x2 - x0) * (x2 - x1));
    }

    @Override
    public long version() {
        return versionStamp;
    }

    @Override
    public boolean covers(double x, double y, double z) {
        toLocal(x, y, z, LOCAL);
        if (radialCount < 2 || axialCount < 2) {
            return false;
        }
        return LOCAL[0] >= radial[0] && LOCAL[0] <= radial[radialCount - 1]
                && LOCAL[1] >= axial[0] && LOCAL[1] <= axial[axialCount - 1];
    }

    public double[] coverageBox() {
        if (radialCount < 2 || axialCount < 2) {
            return null;
        }
        double axialMin = axial[0];
        double axialMax = axial[axialCount - 1];
        double radius = radial[radialCount - 1];
        double axialCentre = 0.5 * (axialMin + axialMax);
        double axialHalf = 0.5 * (axialMax - axialMin);
        double[] box = new double[6];
        for (int axis = 0; axis < 3; axis++) {
            double origin = axis == 0 ? problem.originX()
                    : (axis == 1 ? problem.originY() : problem.originZ());
            double direction = axis == 0 ? problem.axisX()
                    : (axis == 1 ? problem.axisY() : problem.axisZ());
            double centre = origin + direction * axialCentre;
            double half = radius + Math.abs(direction) * axialHalf;
            box[axis] = centre - half;
            box[axis + 3] = centre + half;
        }
        return box;
    }

    @Override
    public void sampleB(double x, double y, double z, double[] out) {
        toLocal(x, y, z, LOCAL);
        sampleLocal(LOCAL[0], LOCAL[1]);
        if (LOCAL[0] <= 1.0e-12) {
            out[0] = FIELD[1] * problem.axisX();
            out[1] = FIELD[1] * problem.axisY();
            out[2] = FIELD[1] * problem.axisZ();
            return;
        }
        double dx = x - problem.originX();
        double dy = y - problem.originY();
        double dz = z - problem.originZ();
        double along = LOCAL[1];
        double px = dx - along * problem.axisX();
        double py = dy - along * problem.axisY();
        double pz = dz - along * problem.axisZ();
        double inverse = FIELD[0] / LOCAL[0];
        out[0] = FIELD[1] * problem.axisX() + inverse * px;
        out[1] = FIELD[1] * problem.axisY() + inverse * py;
        out[2] = FIELD[1] * problem.axisZ() + inverse * pz;
    }

    @Override
    public void sampleH(double x, double y, double z, double[] out) {
        sampleB(x, y, z, out);
        toLocal(x, y, z, LOCAL);
        double mu = EmConstants.MU_0 * problem.relativePermeability(LOCAL[0], LOCAL[1]);
        out[0] /= mu;
        out[1] /= mu;
        out[2] /= mu;
    }

    @Override
    public void sampleE(double x, double y, double z, double[] out) {
        out[0] = 0.0;
        out[1] = 0.0;
        out[2] = 0.0;
    }

    @Override
    public void sampleVectorPotential(double x, double y, double z, double[] out) {
        double dx = x - problem.originX();
        double dy = y - problem.originY();
        double dz = z - problem.originZ();
        double along = dx * problem.axisX() + dy * problem.axisY() + dz * problem.axisZ();
        double px = dx - along * problem.axisX();
        double py = dy - along * problem.axisY();
        double pz = dz - along * problem.axisZ();
        double radius = Math.sqrt(px * px + py * py + pz * pz);
        if (radius <= 1.0e-12) {
            out[0] = 0.0;
            out[1] = 0.0;
            out[2] = 0.0;
            return;
        }
        double potential = AxisymmetricFemSolver.interpolate(vectorPotential, radial, axial, radius, along);
        double scale = potential / radius;
        out[0] = scale * (problem.axisY() * pz - problem.axisZ() * py);
        out[1] = scale * (problem.axisZ() * px - problem.axisX() * pz);
        out[2] = scale * (problem.axisX() * py - problem.axisY() * px);
    }

    @Override
    public double energyJoules() {
        return energy;
    }

    public double inductanceHenries(double current) {
        if (!(Math.abs(current) > 0.0)) {
            throw new IllegalArgumentException("current must not be zero");
        }
        return 2.0 * energy / (current * current);
    }

    public double linkedFluxWebers(double current) {
        return inductanceHenries(current) * current;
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
        toLocal(centreX, centreY, centreZ, LOCAL);
        double normalAxial = nx * problem.axisX() + ny * problem.axisY() + nz * problem.axisZ();
        if (LOCAL[0] <= 1.0e-9 && Math.abs(normalAxial) >= 0.999) {
            double a = Math.min(radius, radial[radialCount - 1]);
            double potential = AxisymmetricFemSolver.interpolate(vectorPotential, radial, axial, a, LOCAL[1]);
            return turns * normalAxial * 2.0 * Math.PI * a * potential;
        }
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

    public double axialForceOnCylinder(double radialMin, double radialMax, double zMin, double zMax) {
        double inner = Math.max(0.0, Math.min(radialMin, radial[radialCount - 1]));
        double outer = Math.max(inner, Math.min(radialMax, radial[radialCount - 1]));
        double low = Math.max(axial[0], Math.min(zMin, zMax));
        double high = Math.min(axial[axialCount - 1], Math.max(zMin, zMax));
        int radialSteps = 48;
        int axialSteps = 64;
        double top = 0.0;
        double bottom = 0.0;
        for (int i = 0; i < radialSteps; i++) {
            double r = inner + (outer - inner) * (i + 0.5) / radialSteps;
            double dr = (outer - inner) / radialSteps;
            sampleLocal(r, high);
            top += (FIELD[1] * FIELD[1] - FIELD[0] * FIELD[0]) / (2.0 * EmConstants.MU_0)
                    * 2.0 * Math.PI * r * dr;
            sampleLocal(r, low);
            bottom += (FIELD[1] * FIELD[1] - FIELD[0] * FIELD[0]) / (2.0 * EmConstants.MU_0)
                    * 2.0 * Math.PI * r * dr;
        }
        double side = 0.0;
        for (int j = 0; j < axialSteps; j++) {
            double z = low + (high - low) * (j + 0.5) / axialSteps;
            double dz = (high - low) / axialSteps;
            if (outer > 0.0) {
                sampleLocal(outer, z);
                side += (FIELD[0] * FIELD[1] / EmConstants.MU_0) * 2.0 * Math.PI * outer * dz;
            }
            if (inner > 0.0) {
                sampleLocal(inner, z);
                side -= (FIELD[0] * FIELD[1] / EmConstants.MU_0) * 2.0 * Math.PI * inner * dz;
            }
        }
        return top - bottom + side;
    }
}
