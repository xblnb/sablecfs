package dev.electromagnetic.sablecfs.mesh;

/** Double-precision axis-aligned box independent of Minecraft's AABB. */
public record Box3d(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {

    public boolean contains(final double x, final double y, final double z) {
        return x >= minX && x <= maxX
                && y >= minY && y <= maxY
                && z >= minZ && z <= maxZ;
    }

    public boolean isPositiveVolume() {
        return maxX > minX && maxY > minY && maxZ > minZ;
    }

    public boolean isFinite() {
        return Double.isFinite(minX) && Double.isFinite(minY) && Double.isFinite(minZ)
                && Double.isFinite(maxX) && Double.isFinite(maxY) && Double.isFinite(maxZ);
    }

}
