package dev.electromagnetic.sablecfs.fem;

public final class VoxelGrid {

    private final double[] xCentres;
    private final double[] yCentres;
    private final double[] zCentres;
    private final double[] xWidths;
    private final double[] yWidths;
    private final double[] zWidths;
    private final int nx;
    private final int ny;
    private final int nz;

    VoxelGrid(double[] xCentres, double[] yCentres, double[] zCentres,
              double[] xWidths, double[] yWidths, double[] zWidths) {
        this.xCentres = xCentres;
        this.yCentres = yCentres;
        this.zCentres = zCentres;
        this.xWidths = xWidths;
        this.yWidths = yWidths;
        this.zWidths = zWidths;
        this.nx = xCentres.length;
        this.ny = yCentres.length;
        this.nz = zCentres.length;
    }

    static double[] buildCentres(double centre, double halfExtent, double spacing, int fineCount, int sides, double growth) {
        int total = fineCount + 2 * sides;
        double[] centres = new double[total];
        double[] widths = new double[total];
        for (int i = 0; i < fineCount; i++) {
            widths[sides + i] = spacing;
            centres[sides + i] = centre - halfExtent + (i + 0.5) * spacing;
        }
        double leftEdge = centre - halfExtent;
        double width = spacing;
        for (int k = 1; k <= sides; k++) {
            width *= growth;
            int index = sides - k;
            widths[index] = width;
            leftEdge -= width;
            centres[index] = leftEdge + 0.5 * width;
        }
        double rightEdge = centre + halfExtent;
        width = spacing;
        for (int k = 1; k <= sides; k++) {
            width *= growth;
            int index = sides + fineCount + k - 1;
            widths[index] = width;
            centres[index] = rightEdge + 0.5 * width;
            rightEdge += width;
        }
        return centres;
    }

    static double[] buildWidths(double spacing, int fineCount, int sides, double growth) {
        int total = fineCount + 2 * sides;
        double[] widths = new double[total];
        for (int i = 0; i < fineCount; i++) {
            widths[sides + i] = spacing;
        }
        double width = spacing;
        for (int k = 1; k <= sides; k++) {
            width *= growth;
            widths[sides - k] = width;
            widths[sides + fineCount + k - 1] = width;
        }
        return widths;
    }

    public int nx() {
        return nx;
    }

    public int ny() {
        return ny;
    }

    public int nz() {
        return nz;
    }

    public int cellCount() {
        return nx * ny * nz;
    }

    public int index(int i, int j, int k) {
        return (i * ny + j) * nz + k;
    }

    public double centreX(int i) {
        return xCentres[i];
    }

    public double centreY(int j) {
        return yCentres[j];
    }

    public double centreZ(int k) {
        return zCentres[k];
    }

    public double widthX(int i) {
        return xWidths[i];
    }

    public double widthY(int j) {
        return yWidths[j];
    }

    public double widthZ(int k) {
        return zWidths[k];
    }

    public double volume(int i, int j, int k) {
        return xWidths[i] * yWidths[j] * zWidths[k];
    }

    public double minX() {
        return xCentres[0] - 0.5 * xWidths[0];
    }

    public double maxX() {
        return xCentres[nx - 1] + 0.5 * xWidths[nx - 1];
    }

    public double minY() {
        return yCentres[0] - 0.5 * yWidths[0];
    }

    public double maxY() {
        return yCentres[ny - 1] + 0.5 * yWidths[ny - 1];
    }

    public double minZ() {
        return zCentres[0] - 0.5 * zWidths[0];
    }

    public double maxZ() {
        return zCentres[nz - 1] + 0.5 * zWidths[nz - 1];
    }

    public int locateX(double value) {
        return locate(xCentres, value);
    }

    public int locateY(double value) {
        return locate(yCentres, value);
    }

    public int locateZ(double value) {
        return locate(zCentres, value);
    }

    boolean contains(double x, double y, double z) {
        return x >= minX() && x <= maxX() && y >= minY() && y <= maxY() && z >= minZ() && z <= maxZ();
    }

    private static int locate(double[] centres, double value) {
        int count = centres.length;
        if (value <= centres[0]) {
            return 0;
        }
        if (value >= centres[count - 1]) {
            return count - 2;
        }
        int low = 0;
        int high = count - 1;
        while (high - low > 1) {
            int mid = (low + high) >>> 1;
            if (centres[mid] <= value) {
                low = mid;
            } else {
                high = mid;
            }
        }
        return low;
    }

    static double fraction(double value, double low, double high) {
        double f = (value - low) / (high - low);
        if (f < 0.0) {
            return 0.0;
        }
        if (f > 1.0) {
            return 1.0;
        }
        return f;
    }
}
