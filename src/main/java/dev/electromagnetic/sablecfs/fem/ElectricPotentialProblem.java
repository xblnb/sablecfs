package dev.electromagnetic.sablecfs.fem;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Scalar electric potential on a cell-centred voxel grid. */
public final class ElectricPotentialProblem {

    @FunctionalInterface
    public interface PermittivityLookup {
        double relativePermittivityAt(double x, double y, double z);
    }

    @FunctionalInterface
    public interface ChargeDensityLookup {
        double chargeDensityAt(double x, double y, double z);
    }

    @FunctionalInterface
    public interface TerminalRegion {
        boolean contains(int i, int j, int k);
    }

    public record Terminal(String name, double voltage, TerminalRegion region) {
        public Terminal {
            if (name == null || name.isEmpty()) {
                throw new IllegalArgumentException("terminal name must not be empty");
            }
            if (!Double.isFinite(voltage)) {
                throw new IllegalArgumentException("terminal voltage must be finite");
            }
            Objects.requireNonNull(region, "region");
        }
    }

    private final VoxelGrid grid;
    private final double[] relativePermittivity;
    private final double[] chargeDensity;
    private final int[] terminalOfCell;
    private final String[] terminalNames;
    private final double[] terminalVoltages;

    private ElectricPotentialProblem(final Builder builder) {
        this.grid = builder.grid;
        final int count = grid.cellCount();
        this.relativePermittivity = new double[count];
        this.chargeDensity = new double[count];
        for (int i = 0; i < grid.nx(); i++) {
            for (int j = 0; j < grid.ny(); j++) {
                for (int k = 0; k < grid.nz(); k++) {
                    final int cell = grid.index(i, j, k);
                    final double eps = builder.permittivity.relativePermittivityAt(
                            grid.centreX(i), grid.centreY(j), grid.centreZ(k));
                    if (!(eps > 0.0) || !Double.isFinite(eps)) {
                        throw new IllegalArgumentException("relative permittivity must be finite and positive");
                    }
                    final double rho = builder.chargeDensity == null ? 0.0
                            : builder.chargeDensity.chargeDensityAt(
                                    grid.centreX(i), grid.centreY(j), grid.centreZ(k));
                    if (!Double.isFinite(rho)) {
                        throw new IllegalArgumentException("charge density must be finite");
                    }
                    relativePermittivity[cell] = eps;
                    chargeDensity[cell] = rho;
                }
            }
        }

        this.terminalNames = new String[builder.terminals.size()];
        this.terminalVoltages = new double[builder.terminals.size()];
        this.terminalOfCell = new int[count];
        Arrays.fill(terminalOfCell, -1);
        for (int terminal = 0; terminal < builder.terminals.size(); terminal++) {
            final Terminal definition = builder.terminals.get(terminal);
            terminalNames[terminal] = definition.name();
            terminalVoltages[terminal] = definition.voltage();
            int covered = 0;
            for (int i = 0; i < grid.nx(); i++) {
                for (int j = 0; j < grid.ny(); j++) {
                    for (int k = 0; k < grid.nz(); k++) {
                        if (!definition.region().contains(i, j, k)) {
                            continue;
                        }
                        final int cell = grid.index(i, j, k);
                        if (terminalOfCell[cell] >= 0) {
                            throw new IllegalArgumentException("terminal regions overlap at cell " + cell);
                        }
                        terminalOfCell[cell] = terminal;
                        covered++;
                    }
                }
            }
            if (covered == 0) {
                throw new IllegalArgumentException("terminal " + definition.name() + " covers no cells");
            }
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public VoxelGrid grid() {
        return grid;
    }

    public int terminalCount() {
        return terminalNames.length;
    }

    public String terminalName(final int terminal) {
        return terminalNames[terminal];
    }

    public double terminalVoltage(final int terminal) {
        return terminalVoltages[terminal];
    }

    double relativePermittivity(final int cell) {
        return relativePermittivity[cell];
    }

    double chargeDensity(final int cell) {
        return chargeDensity[cell];
    }

    int terminalOfCell(final int cell) {
        return terminalOfCell[cell];
    }

    public static final class Builder {
        private VoxelGrid grid;
        private PermittivityLookup permittivity = (x, y, z) -> 1.0;
        private ChargeDensityLookup chargeDensity;
        private final List<Terminal> terminals = new ArrayList<>();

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

        public Builder permittivityLookup(final PermittivityLookup lookup) {
            this.permittivity = Objects.requireNonNull(lookup, "lookup");
            return this;
        }

        public Builder chargeDensity(final ChargeDensityLookup lookup) {
            this.chargeDensity = Objects.requireNonNull(lookup, "lookup");
            return this;
        }

        public Builder terminal(final String name, final double voltage, final TerminalRegion region) {
            this.terminals.add(new Terminal(name, voltage, region));
            return this;
        }

        public ElectricPotentialProblem build() {
            if (grid == null) {
                throw new IllegalArgumentException("grid is required");
            }
            if (terminals.isEmpty()) {
                throw new IllegalArgumentException("at least one finite-potential terminal is required");
            }
            final Set<String> names = new HashSet<>();
            for (final Terminal terminal : terminals) {
                if (!names.add(terminal.name())) {
                    throw new IllegalArgumentException("duplicate terminal name: " + terminal.name());
                }
            }
            return new ElectricPotentialProblem(this);
        }
    }
}
