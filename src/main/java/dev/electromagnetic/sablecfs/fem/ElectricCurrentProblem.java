package dev.electromagnetic.sablecfs.fem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Static conduction: div(sigma grad(phi)) = 0, J = -sigma grad(phi). */
public final class ElectricCurrentProblem {

    @FunctionalInterface
    public interface Region {
        boolean contains(int i, int j, int k);
    }

    @FunctionalInterface
    public interface ConductivityLookup {
        double conductivityAt(double x, double y, double z);
    }

    public record FixedElectrode(String name, double voltage, Region region) {
        public FixedElectrode {
            requireName(name);
            if (!Double.isFinite(voltage)) {
                throw new IllegalArgumentException("electrode voltage must be finite");
            }
            Objects.requireNonNull(region, "region");
        }
    }

    /** netCurrentAmperes is the current injected from this electrode into the conductor. */
    public record FloatingElectrode(String name, double netCurrentAmperes, Region region) {
        public FloatingElectrode {
            requireName(name);
            if (!Double.isFinite(netCurrentAmperes)) {
                throw new IllegalArgumentException("electrode current must be finite");
            }
            Objects.requireNonNull(region, "region");
        }
    }

    private final VoxelGrid grid;
    private final double[] conductivity;
    private final List<FixedElectrode> fixedElectrodes;
    private final List<FloatingElectrode> floatingElectrodes;

    private ElectricCurrentProblem(final Builder builder) {
        this.grid = builder.grid;
        this.conductivity = new double[grid.cellCount()];
        for (int i = 0; i < grid.nx(); i++) {
            for (int j = 0; j < grid.ny(); j++) {
                for (int k = 0; k < grid.nz(); k++) {
                    final double value = builder.conductivity.conductivityAt(
                            grid.centreX(i), grid.centreY(j), grid.centreZ(k));
                    if (!(value >= 0.0) || !Double.isFinite(value)) {
                        throw new IllegalArgumentException("conductivity must be finite and non negative");
                    }
                    conductivity[grid.index(i, j, k)] = value;
                }
            }
        }
        this.fixedElectrodes = List.copyOf(builder.fixed);
        this.floatingElectrodes = List.copyOf(builder.floating);
    }

    private static void requireName(final String name) {
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("electrode name must not be empty");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public VoxelGrid grid() {
        return grid;
    }

    public double conductivityAtCell(final int cell) {
        return conductivity[cell];
    }

    public List<FixedElectrode> fixedElectrodes() {
        return fixedElectrodes;
    }

    public List<FloatingElectrode> floatingElectrodes() {
        return floatingElectrodes;
    }

    public int electrodeCount() {
        return fixedElectrodes.size() + floatingElectrodes.size();
    }

    public static final class Builder {
        private VoxelGrid grid;
        private ConductivityLookup conductivity = (x, y, z) -> 1.0;
        private final List<FixedElectrode> fixed = new ArrayList<>();
        private final List<FloatingElectrode> floating = new ArrayList<>();

        private Builder() {
        }

        public Builder grid(final VoxelGrid grid) {
            this.grid = Objects.requireNonNull(grid, "grid");
            return this;
        }

        public Builder conductivity(final double siemensPerMetre) {
            if (!(siemensPerMetre >= 0.0) || !Double.isFinite(siemensPerMetre)) {
                throw new IllegalArgumentException("conductivity must be finite and non negative");
            }
            this.conductivity = (x, y, z) -> siemensPerMetre;
            return this;
        }

        public Builder conductivityLookup(final ConductivityLookup lookup) {
            this.conductivity = Objects.requireNonNull(lookup, "lookup");
            return this;
        }

        public Builder fixed(final String name, final double voltage, final Region region) {
            fixed.add(new FixedElectrode(name, voltage, region));
            return this;
        }

        public Builder floating(final String name, final double netCurrentAmperes, final Region region) {
            floating.add(new FloatingElectrode(name, netCurrentAmperes, region));
            return this;
        }

        public ElectricCurrentProblem build() {
            if (grid == null) {
                throw new IllegalArgumentException("grid is required");
            }
            if (fixed.isEmpty()) {
                throw new IllegalArgumentException("at least one fixed-voltage electrode is required");
            }
            final Set<String> names = new HashSet<>();
            for (final FixedElectrode electrode : fixed) {
                if (!names.add(electrode.name())) {
                    throw new IllegalArgumentException("duplicate electrode name: " + electrode.name());
                }
            }
            for (final FloatingElectrode electrode : floating) {
                if (!names.add(electrode.name())) {
                    throw new IllegalArgumentException("duplicate electrode name: " + electrode.name());
                }
            }
            return new ElectricCurrentProblem(this);
        }
    }
}
