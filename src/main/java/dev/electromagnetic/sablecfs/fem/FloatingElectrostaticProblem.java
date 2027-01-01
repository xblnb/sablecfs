package dev.electromagnetic.sablecfs.fem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Electrostatics with grounded/fixed-potential electrodes and floating equipotential
 * conductors whose total charge is prescribed. The floating potentials are unknowns.
 */
public final class FloatingElectrostaticProblem {
    public record FixedElectrode(String name, double voltage,
                                 ElectricPotentialProblem.TerminalRegion region) {
        public FixedElectrode {
            if (name == null || name.isEmpty()) {
                throw new IllegalArgumentException("electrode name must not be empty");
            }
            if (!Double.isFinite(voltage)) {
                throw new IllegalArgumentException("electrode voltage must be finite");
            }
            Objects.requireNonNull(region, "region");
        }
    }

    public record FloatingConductor(String name, double totalChargeCoulombs,
                                    ElectricPotentialProblem.TerminalRegion region) {
        public FloatingConductor {
            if (name == null || name.isEmpty()) {
                throw new IllegalArgumentException("conductor name must not be empty");
            }
            if (!Double.isFinite(totalChargeCoulombs)) {
                throw new IllegalArgumentException("conductor charge must be finite");
            }
            Objects.requireNonNull(region, "region");
        }
    }

    private final VoxelGrid grid;
    private final ElectricPotentialProblem.PermittivityLookup permittivity;
    private final ElectricPotentialProblem.ChargeDensityLookup chargeDensity;
    private final List<FixedElectrode> fixedElectrodes;
    private final List<FloatingConductor> floatingConductors;

    private FloatingElectrostaticProblem(final Builder builder) {
        this.grid = builder.grid;
        this.permittivity = builder.permittivity;
        this.chargeDensity = builder.chargeDensity;
        this.fixedElectrodes = List.copyOf(builder.fixed);
        this.floatingConductors = List.copyOf(builder.floating);
    }

    public static Builder builder() {
        return new Builder();
    }

    public VoxelGrid grid() {
        return grid;
    }

    public List<FixedElectrode> fixedElectrodes() {
        return fixedElectrodes;
    }

    public List<FloatingConductor> floatingConductors() {
        return floatingConductors;
    }

    ElectricPotentialProblem.PermittivityLookup permittivity() {
        return permittivity;
    }

    ElectricPotentialProblem.ChargeDensityLookup chargeDensity() {
        return chargeDensity;
    }

    public static final class Builder {
        private VoxelGrid grid;
        private ElectricPotentialProblem.PermittivityLookup permittivity = (x, y, z) -> 1.0;
        private ElectricPotentialProblem.ChargeDensityLookup chargeDensity;
        private final List<FixedElectrode> fixed = new ArrayList<>();
        private final List<FloatingConductor> floating = new ArrayList<>();

        private Builder() {
        }

        public Builder grid(final VoxelGrid grid) {
            this.grid = Objects.requireNonNull(grid, "grid");
            return this;
        }

        public Builder permittivity(final double relativePermittivity) {
            if (!(relativePermittivity > 0.0) || !Double.isFinite(relativePermittivity)) {
                throw new IllegalArgumentException("relative permittivity must be finite and positive");
            }
            this.permittivity = (x, y, z) -> relativePermittivity;
            return this;
        }

        public Builder permittivityLookup(final ElectricPotentialProblem.PermittivityLookup lookup) {
            this.permittivity = Objects.requireNonNull(lookup, "lookup");
            return this;
        }

        public Builder chargeDensity(final ElectricPotentialProblem.ChargeDensityLookup lookup) {
            this.chargeDensity = Objects.requireNonNull(lookup, "lookup");
            return this;
        }

        public Builder fixed(final String name, final double voltage,
                             final ElectricPotentialProblem.TerminalRegion region) {
            fixed.add(new FixedElectrode(name, voltage, region));
            return this;
        }

        public Builder floating(final String name, final double totalChargeCoulombs,
                                final ElectricPotentialProblem.TerminalRegion region) {
            floating.add(new FloatingConductor(name, totalChargeCoulombs, region));
            return this;
        }

        public FloatingElectrostaticProblem build() {
            if (grid == null) {
                throw new IllegalArgumentException("grid is required");
            }
            if (fixed.isEmpty()) {
                throw new IllegalArgumentException("at least one fixed-potential electrode is required");
            }
            if (floating.isEmpty()) {
                throw new IllegalArgumentException("at least one floating conductor is required");
            }
            final Set<String> names = new HashSet<>();
            for (final FixedElectrode electrode : fixed) {
                if (!names.add(electrode.name())) {
                    throw new IllegalArgumentException("duplicate electrode name: " + electrode.name());
                }
            }
            for (final FloatingConductor conductor : floating) {
                if (!names.add(conductor.name())) {
                    throw new IllegalArgumentException("duplicate electrode name: " + conductor.name());
                }
            }
            return new FloatingElectrostaticProblem(this);
        }
    }
}
