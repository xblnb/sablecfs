package dev.electromagnetic.sablecfs.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class MaterialTableTest {

    @Test
    void parsesBlocksDefaultsAndFallback() {
        final MaterialTable table = MaterialTable.parse("""
                {
                  "blocks": {
                    "minecraft:iron_block": {"mu": 1000.0, "sigma": 10000000.0, "epsilon": 1.0},
                    "sablecfs:custom": {"mu": 3.0, "saturation": 1.5}
                  },
                  "fallback": {"mu": 2.0, "sigma": 0.5, "epsilon": 4.0}
                }
                """);

        assertEquals(2, table.size());
        assertEquals(1000.0, table.resolve("minecraft:iron_block").relativePermeability());
        assertEquals(10000000.0, table.resolve("minecraft:iron_block").electricalConductivity());
        assertEquals(0.0, table.resolve("sablecfs:custom").electricalConductivity());
        assertEquals(1.0, table.resolve("sablecfs:custom").relativePermittivity());
        assertEquals(1.5, table.resolve("sablecfs:custom").saturationTesla());
        assertEquals(2.0, table.resolve("minecraft:stone").relativePermeability());
    }

    @Test
    void defaultsFallbackToAirAndRejectsBadNumbers() {
        final MaterialTable empty = MaterialTable.parse("{}");
        assertEquals(MaterialSpec.AIR, empty.resolve("minecraft:stone"));
        assertThrows(IllegalArgumentException.class,
                () -> new MaterialSpec(0.5, 0.0, 1.0, 0.0));
        assertThrows(IllegalArgumentException.class,
                () -> MaterialTable.parse("{\"blocks\":{\"x\":{\"mu\":0.5}}}"));
        assertThrows(IllegalArgumentException.class,
                () -> MaterialTable.parse("{\"blocks\":{\"x\":{\"sigma\":1}}}"));
        assertThrows(IllegalArgumentException.class,
                () -> MaterialTable.parse("{\"blocks\":{\"x\":{\"mu\":\"iron\"}}}"));
    }
}
