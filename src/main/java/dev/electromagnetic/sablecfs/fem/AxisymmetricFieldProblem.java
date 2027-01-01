package dev.electromagnetic.sablecfs.fem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class AxisymmetricFieldProblem {

    public static final int DEFAULT_RADIAL_NODES = 40;
    public static final int DEFAULT_AXIAL_NODES = 80;

    public static final class Sheet {

        private final double radius;
        private final double zMin;
        private final double zMax;
        private final double surfaceCurrent;

        Sheet(double radius, double zMin, double zMax, double surfaceCurrent) {
            this.radius = radius;
            this.zMin = zMin;
            this.zMax = zMax;
            this.surfaceCurrent = surfaceCurrent;
        }

        public double radius() {
            return radius;
        }

        public double zMin() {
            return zMin;
        }

        public double zMax() {
            return zMax;
        }

        public double surfaceCurrent() {
            return surfaceCurrent;
        }
    }

    public static final class Region {

        private final double radialMin;
        private final double radialMax;
        private final double zMin;
        private final double zMax;
        private final double muRelative;

        Region(double radialMin, double radialMax, double zMin, double zMax, double muRelative) {
            this.radialMin = radialMin;
            this.radialMax = radialMax;
            this.zMin = zMin;
            this.zMax = zMax;
            this.muRelative = muRelative;
        }

        public double radialMin() {
            return radialMin;
        }

        public double radialMax() {
            return radialMax;
        }

        public double zMin() {
            return zMin;
        }

        public double zMax() {
            return zMax;
        }

        public double muRelative() {
            return muRelative;
        }

        boolean contains(double rho, double z) {
            return rho >= radialMin && rho <= radialMax && z >= zMin && z <= zMax;
        }
    }

    /** An axisymmetric conducting region for the time-harmonic eddy-current formulation. */
    public static final class Conductor {
        private final double radialMin;
        private final double radialMax;
        private final double zMin;
        private final double zMax;
        private final double conductivity;

        Conductor(double radialMin, double radialMax, double zMin, double zMax, double conductivity) {
            this.radialMin = radialMin;
            this.radialMax = radialMax;
            this.zMin = zMin;
            this.zMax = zMax;
            this.conductivity = conductivity;
        }

        public double radialMin() {
            return radialMin;
        }

        public double radialMax() {
            return radialMax;
        }

        public double zMin() {
            return zMin;
        }

        public double zMax() {
            return zMax;
        }

        public double conductivity() {
            return conductivity;
        }

        boolean contains(double rho, double z) {
            return rho >= radialMin && rho <= radialMax && z >= zMin && z <= zMax;
        }
    }

    private final double originX;
    private final double originY;
    private final double originZ;
    private final double axisX;
    private final double axisY;
    private final double axisZ;
    private final List<Sheet> sheets;
    private final List<Region> regions;
    private final List<Conductor> conductors;
    private final double outerExtent;
    private final int radialNodes;
    private final int axialNodes;
    private final java.util.List<Double> axialAnchors;

    private AxisymmetricFieldProblem(Builder builder) {
        this.originX = builder.originX;
        this.originY = builder.originY;
        this.originZ = builder.originZ;
        double axisLength = Math.sqrt(builder.axisX * builder.axisX + builder.axisY * builder.axisY
                + builder.axisZ * builder.axisZ);
        if (!(axisLength > 0.0)) {
            this.axisX = 0.0;
            this.axisY = 0.0;
            this.axisZ = 1.0;
        } else {
            this.axisX = builder.axisX / axisLength;
            this.axisY = builder.axisY / axisLength;
            this.axisZ = builder.axisZ / axisLength;
        }
        this.sheets = Collections.unmodifiableList(new ArrayList<>(builder.sheets));
        this.regions = Collections.unmodifiableList(new ArrayList<>(builder.regions));
        this.conductors = Collections.unmodifiableList(new ArrayList<>(builder.conductors));
        this.radialNodes = builder.radialNodes > 0 ? builder.radialNodes : DEFAULT_RADIAL_NODES;
        this.axialNodes = builder.axialNodes > 0 ? builder.axialNodes : DEFAULT_AXIAL_NODES;
        this.axialAnchors = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(builder.axialAnchors));
        double feature = 0.0;
        for (Sheet sheet : sheets) {
            feature = Math.max(feature, Math.max(sheet.radius, Math.max(Math.abs(sheet.zMin), Math.abs(sheet.zMax))));
        }
        for (Region region : regions) {
            feature = Math.max(feature, Math.max(region.radialMax, Math.max(Math.abs(region.zMin), Math.abs(region.zMax))));
        }
        double computed = Math.max(3.0, 12.0 * feature);
        this.outerExtent = builder.outerExtent > 0.0 ? Math.max(builder.outerExtent, feature * 1.5) : computed;
    }

    public static Builder builder() {
        return new Builder();
    }

    public double originX() {
        return originX;
    }

    public double originY() {
        return originY;
    }

    public double originZ() {
        return originZ;
    }

    public double axisX() {
        return axisX;
    }

    public double axisY() {
        return axisY;
    }

    public double axisZ() {
        return axisZ;
    }

    public List<Sheet> sheets() {
        return sheets;
    }

    public List<Region> regions() {
        return regions;
    }

    public List<Conductor> conductors() {
        return conductors;
    }

    /** Conductivity in S/m, or zero in an insulator. The first matching conductor wins. */
    public double conductivity(double rho, double z) {
        for (Conductor conductor : conductors) {
            if (conductor.contains(rho, z)) {
                return conductor.conductivity;
            }
        }
        return 0.0;
    }

    public double outerExtent() {
        return outerExtent;
    }

    public int radialNodes() {
        return radialNodes;
    }

    public int axialNodes() {
        return axialNodes;
    }

    public java.util.List<Double> axialAnchors() {
        return axialAnchors;
    }

    public double relativePermeability(double rho, double z) {
        for (Region region : regions) {
            if (region.contains(rho, z)) {
                return region.muRelative();
            }
        }
        return 1.0;
    }

    public double maxFeatureExtent() {
        double feature = 0.0;
        for (Sheet sheet : sheets) {
            feature = Math.max(feature, Math.max(sheet.radius, Math.max(Math.abs(sheet.zMin), Math.abs(sheet.zMax))));
        }
        for (Region region : regions) {
            feature = Math.max(feature, Math.max(region.radialMax, Math.max(Math.abs(region.zMin), Math.abs(region.zMax))));
        }
        return feature;
    }

    public static final class Builder {

        private double originX;
        private double originY;
        private double originZ;
        private double axisX;
        private double axisY;
        private double axisZ = 1.0;
        private final List<Sheet> sheets = new ArrayList<>();
        private final List<Region> regions = new ArrayList<>();
        private final List<Conductor> conductors = new ArrayList<>();
        private double outerExtent;
        private int radialNodes;
        private int axialNodes;
        private final java.util.List<Double> axialAnchors = new java.util.ArrayList<>();

        private Builder() {
        }

        public Builder origin(double x, double y, double z) {
            requireFinite(x);
            requireFinite(y);
            requireFinite(z);
            this.originX = x;
            this.originY = y;
            this.originZ = z;
            return this;
        }

        public Builder axis(double x, double y, double z) {
            requireFinite(x);
            requireFinite(y);
            requireFinite(z);
            this.axisX = x;
            this.axisY = y;
            this.axisZ = z;
            return this;
        }

        public Builder coil(double radius, double halfLength, double turns, double current, double axialCentre) {
            if (!(radius > 0.0) || !(halfLength > 0.0) || !Double.isFinite(radius) || !Double.isFinite(halfLength)) {
                throw new IllegalArgumentException("invalid coil geometry");
            }
            requireFinite(turns);
            requireFinite(current);
            requireFinite(axialCentre);
            double surfaceCurrent = turns * current / (2.0 * halfLength);
            sheets.add(new Sheet(radius, axialCentre - halfLength, axialCentre + halfLength, surfaceCurrent));
            return this;
        }

        public Builder thickCoil(double innerRadius, double outerRadius, double halfLength,
                                 double turns, double current, double axialCentre, int layers) {
            if (!(outerRadius > innerRadius) || !(innerRadius >= 0.0)) {
                throw new IllegalArgumentException("require 0 <= inner < outer");
            }
            if (layers < 1) {
                throw new IllegalArgumentException("layers must be at least 1");
            }
            if (layers == 1) {
                return coil(0.5 * (innerRadius + outerRadius), halfLength, turns, current, axialCentre);
            }
            requireFinite(turns);
            requireFinite(current);
            requireFinite(axialCentre);
            double totalSurface = turns * current / (2.0 * halfLength);
            double sheetCurrent = totalSurface / layers;
            double width = (outerRadius - innerRadius) / layers;
            for (int layer = 0; layer < layers; layer++) {
                double radius = innerRadius + layer * width;
                sheets.add(new Sheet(radius, axialCentre - halfLength, axialCentre + halfLength, sheetCurrent));
            }
            return this;
        }

        public Builder ironCylinder(double radialMin, double radialMax, double zMin, double zMax, double muRelative) {
            if (!(radialMax > radialMin) || !(radialMin >= 0.0)) {
                throw new IllegalArgumentException("require 0 <= radialMin < radialMax");
            }
            if (!(zMax > zMin)) {
                throw new IllegalArgumentException("require zMin < zMax");
            }
            if (!(muRelative >= 1.0) || !Double.isFinite(muRelative)) {
                throw new IllegalArgumentException("muRelative must be finite and at least 1");
            }
            regions.add(new Region(radialMin, radialMax, zMin, zMax, muRelative));
            return this;
        }

        /** Conducting cylindrical region for the time-harmonic solver; ignored by the static solver. */
        public Builder conductor(double radialMin, double radialMax, double zMin, double zMax,
                                 double conductivity) {
            if (!(radialMax > radialMin) || !(radialMin >= 0.0)) {
                throw new IllegalArgumentException("require 0 <= radialMin < radialMax");
            }
            if (!(zMax > zMin)) {
                throw new IllegalArgumentException("require zMin < zMax");
            }
            if (!(conductivity >= 0.0) || !Double.isFinite(conductivity)) {
                throw new IllegalArgumentException("conductivity must be finite and non negative");
            }
            conductors.add(new Conductor(radialMin, radialMax, zMin, zMax, conductivity));
            return this;
        }

        public Builder axialAnchor(double z) {
            requireFinite(z);
            axialAnchors.add(Math.abs(z));
            return this;
        }

        public Builder outerExtent(double extent) {
            if (!(extent > 0.0) || !Double.isFinite(extent)) {
                throw new IllegalArgumentException("outer extent must be positive");
            }
            this.outerExtent = extent;
            return this;
        }

        public Builder grid(int radialNodes, int axialNodes) {
            if (radialNodes < 8 || axialNodes < 8) {
                throw new IllegalArgumentException("grid must have at least 8 nodes per axis");
            }
            this.radialNodes = radialNodes;
            this.axialNodes = axialNodes;
            return this;
        }

        public AxisymmetricFieldProblem build() {
            if (sheets.isEmpty() && regions.isEmpty()) {
                throw new IllegalArgumentException("problem has neither sources nor materials");
            }
            return new AxisymmetricFieldProblem(this);
        }

        private static void requireFinite(double value) {
            if (!Double.isFinite(value)) {
                throw new IllegalArgumentException("value must be finite");
            }
        }
    }
}
