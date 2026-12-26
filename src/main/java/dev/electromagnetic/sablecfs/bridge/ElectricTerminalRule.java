package dev.electromagnetic.sablecfs.bridge;

import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/** A terminal voltage applied to blocks whose registry ids match the predicate. */
public record ElectricTerminalRule(String name, double voltage, Predicate<String> blockIds) {

    public ElectricTerminalRule {
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("terminal name must not be empty");
        }
        if (!Double.isFinite(voltage)) {
            throw new IllegalArgumentException("terminal voltage must be finite");
        }
        Objects.requireNonNull(blockIds, "blockIds");
    }

    public static ElectricTerminalRule ofBlocks(final String name, final double voltage,
                                                final String... blockIds) {
        Objects.requireNonNull(blockIds, "blockIds");
        if (blockIds.length == 0) {
            throw new IllegalArgumentException("at least one block id is required");
        }
        final Set<String> ids = Set.of(blockIds);
        return new ElectricTerminalRule(name, voltage, ids::contains);
    }
}
