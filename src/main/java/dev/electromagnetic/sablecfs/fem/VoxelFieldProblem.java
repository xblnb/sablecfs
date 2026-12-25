package dev.electromagnetic.sablecfs.fem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class VoxelFieldProblem {

    public static final int DEFAULT_TARGET_UNKNOWNS = 24000;
    public static final double DEFAULT_OUTER_GROWTH = 1.6;

    public interface MaterialLookup {

        int materialAt(double x, double y, double z);
    }

    public interface MagnetisationLookup {

        void magnetisationAt(double x, double y, double z, double[] out);
    }

    public static final class Material {

        private final double muRelative;
        private final double saturationTesla;

        Material(double muRelative, double saturationTesla) {
            this.muRelative = muRelative;
            this.saturationTesla = saturationTesla;
        }

        public double muRelative() {
            return muRelative;
        }

        public double saturationTesla() {
            return saturationTesla;
        }
    }

    private final MagneticFieldSource source;
    private final List<Material> materials;
    private final MaterialLookup lookup;
    private final MagnetisationLookup magnetisation;
    private final double centreX;
    private final double centreY;
    private final double centreZ;
    private final double halfExtentX;
    private final double halfExtentY;
    private final double halfExtentZ;
    private final double fineSpacing;
    private final int fineCountX;
    private final int fineCountY;
    private final int fineCountZ;
    private final int sides;
    private final int targetUnknowns;
    private final double growth;
    private final boolean totalPotential;

    private VoxelFieldProblem(Builder builder) {
        this.source = builder.source;
        this.materials = Collections.unmodifiableList(new ArrayList<>(builder.materials));
        this.lookup = builder.lookup;
        this.magnetisation = builder.magnetisation;
        this.centreX = builder.centreX;
        this.centreY = builder.centreY;
        this.centreZ = builder.centreZ;
        this.halfExtentX = builder.halfExtentX;
        this.halfExtentY = builder.halfExtentY;
        this.halfExtentZ = builder.halfExtentZ;
        this.fineSpacing = builder.fineSpacing;
        this.fineCountX = Math.max(4, (int) Math.round(2.0 * halfExtentX / fineSpacing));
        this.fineCountY = Math.max(4, (int) Math.round(2.0 * halfExtentY / fineSpacing));
        this.fineCountZ = Math.max(4, (int) Math.round(2.0 * halfExtentZ / fineSpacing));
        this.targetUnknowns = builder.targetUnknowns;
        this.growth = builder.growth;
        this.totalPotential = source instanceof CurlFreeMagneticFieldSource;
        this.sides = builder.sides > 0 ? builder.sides : chooseSides();
        int unknown = (fineCountX + 2 * sides - 2) * (fineCountY + 2 * sides - 2)
                * (fineCountZ + 2 * sides - 2);
        if (unknown < 512 || unknown > 40000) {
            throw new IllegalArgumentException("voxel unknown count out of supported range: " + unknown);
        }
    }

    private int chooseSides() {
        int best = 2;
        for (int candidate = 1; candidate <= 12; candidate++) {
            int totalX = fineCountX + 2 * candidate;
            int totalY = fineCountY + 2 * candidate;
            int totalZ = fineCountZ + 2 * candidate;
            long unknown = (long) (totalX - 2) * (totalY - 2) * (totalZ - 2);
            if (unknown <= 40000) {
                best = candidate;
            }
            if (unknown >= targetUnknowns) {
                return candidate;
            }
        }
        return best;
    }

    public static Builder builder() {
        return new Builder();
    }

    public MagneticFieldSource source() {
        return source;
    }

    public List<Material> materials() {
        return materials;
    }

    public MaterialLookup lookup() {
        return lookup;
    }

    public MagnetisationLookup magnetisation() {
        return magnetisation;
    }

    public double centreX() {
        return centreX;
    }

    public double centreY() {
        return centreY;
    }

    public double centreZ() {
        return centreZ;
    }

    public double fineSpacing() {
        return fineSpacing;
    }

    public int sides() {
        return sides;
    }

    public double growth() {
        return growth;
    }

    public int targetUnknowns() {
        return targetUnknowns;
    }

    public boolean totalPotential() {
        return totalPotential;
    }

    public int fineCountX() {
        return fineCountX;
    }

    public int fineCountY() {
        return fineCountY;
    }

    public int fineCountZ() {
        return fineCountZ;
    }

    public VoxelGrid buildGrid() {
        double[] xCentres = VoxelGrid.buildCentres(centreX, halfExtentX, fineSpacing, fineCountX, sides, growth);
        double[] yCentres = VoxelGrid.buildCentres(centreY, halfExtentY, fineSpacing, fineCountY, sides, growth);
        double[] zCentres = VoxelGrid.buildCentres(centreZ, halfExtentZ, fineSpacing, fineCountZ, sides, growth);
        double[] xWidths = VoxelGrid.buildWidths(fineSpacing, fineCountX, sides, growth);
        double[] yWidths = VoxelGrid.buildWidths(fineSpacing, fineCountY, sides, growth);
        double[] zWidths = VoxelGrid.buildWidths(fineSpacing, fineCountZ, sides, growth);
        return new VoxelGrid(xCentres, yCentres, zCentres, xWidths, yWidths, zWidths);
    }

    public static final class Builder {

        private MagneticFieldSource source;
        private final List<Material> materials = new ArrayList<>();
        private MaterialLookup lookup;
        private MagnetisationLookup magnetisation;
        private double centreX;
        private double centreY;
        private double centreZ;
        private double halfExtentX = 0.6;
        private double halfExtentY = 0.6;
        private double halfExtentZ = 0.6;
        private double fineSpacing = 0.05;
        private int targetUnknowns = DEFAULT_TARGET_UNKNOWNS;
        private int sides;
        private double growth = DEFAULT_OUTER_GROWTH;

        private Builder() {
        }

        public Builder source(MagneticFieldSource source) {
            if (source == null) {
                throw new IllegalArgumentException("source must not be null");
            }
            this.source = source;
            return this;
        }

        public Builder material(double muRelative, double saturationTesla) {
            if (!(muRelative >= 1.0) || !Double.isFinite(muRelative)) {
                throw new IllegalArgumentException("muRelative must be finite and at least 1");
            }
            if (!(saturationTesla >= 0.0) || !Double.isFinite(saturationTesla)) {
                throw new IllegalArgumentException("saturationTesla must be finite and non negative");
            }
            materials.add(new Material(muRelative, saturationTesla));
            return this;
        }

        public Builder materialLookup(MaterialLookup lookup) {
            if (lookup == null) {
                throw new IllegalArgumentException("material lookup must not be null");
            }
            this.lookup = lookup;
            return this;
        }

        public Builder magnetisation(MagnetisationLookup lookup) {
            this.magnetisation = lookup;
            return this;
        }

        public Builder centre(double x, double y, double z) {
            this.centreX = x;
            this.centreY = y;
            this.centreZ = z;
            return this;
        }

        public Builder fineRegion(double halfExtent, double spacing) {
            return fineRegion(halfExtent, halfExtent, halfExtent, spacing);
        }

        public Builder fineRegion(double halfExtentX, double halfExtentY, double halfExtentZ, double spacing) {
            if (!(halfExtentX > 0.0) || !(halfExtentY > 0.0) || !(halfExtentZ > 0.0)) {
                throw new IllegalArgumentException("fine region extents must be positive");
            }
            if (!(spacing > 0.0)) {
                throw new IllegalArgumentException("spacing must be positive");
            }
            if (spacing >= 2.0 * Math.min(halfExtentX, Math.min(halfExtentY, halfExtentZ))) {
                throw new IllegalArgumentException("spacing too large for fine region");
            }
            this.halfExtentX = halfExtentX;
            this.halfExtentY = halfExtentY;
            this.halfExtentZ = halfExtentZ;
            this.fineSpacing = spacing;
            return this;
        }

        public Builder targetUnknowns(int target) {
            this.targetUnknowns = Math.max(8000, Math.min(32000, target));
            return this;
        }

        public Builder outerSides(int sides) {
            if (sides < 1) {
                throw new IllegalArgumentException("outer sides must be positive");
            }
            this.sides = sides;
            return this;
        }

        public Builder outerGrowth(double growth) {
            if (!(growth > 1.0) || !Double.isFinite(growth)) {
                throw new IllegalArgumentException("outer growth must exceed 1");
            }
            this.growth = growth;
            return this;
        }

        public VoxelFieldProblem build() {
            if (source == null) {
                throw new IllegalArgumentException("source must be provided");
            }
            if (materials.isEmpty()) {
                materials.add(new Material(1.0, 0.0));
            }
            if (lookup == null) {
                final int fixed = materials.size() - 1;
                this.lookup = (x, y, z) -> fixed;
            }
            return new VoxelFieldProblem(this);
        }
    }
}
