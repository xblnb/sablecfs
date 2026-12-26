package dev.electromagnetic.sablecfs.mesh;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class AabbSolidTest {

    @Test
    void recentresBoxesAndReportsContainment() {
        final AabbSolid solid = AabbSolid.fromBoxes(List.of(
                new Box3d(0, 0, 0, 1, 1, 1),
                new Box3d(1, 0, 0, 3, 2, 1)));

        assertEquals(1.5, solid.originX());
        assertEquals(1.0, solid.originY());
        assertEquals(0.5, solid.originZ());
        assertEquals(1.5, solid.halfExtentX());
        assertEquals(1.0, solid.halfExtentY());
        assertEquals(0.5, solid.halfExtentZ());
        assertEquals(2, solid.localBoxes().size());
        assertEquals(-1.5, solid.localBoxes().get(0).minX());

        assertTrue(solid.contains(0.0, 0.0, 0.0));
        assertTrue(solid.contains(1.49, 0.99, 0.49));
        assertFalse(solid.contains(-1.6, 0.0, 0.0));
        assertFalse(solid.contains(0.0, 1.01, 0.0));
    }

    @Test
    void rejectsInvalidOrEmptyBoxes() {
        assertThrows(IllegalArgumentException.class, () -> AabbSolid.fromBoxes(List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> AabbSolid.fromBoxes(List.of(new Box3d(0, 0, 0, 0, 1, 1))));
        assertThrows(IllegalArgumentException.class,
                () -> AabbSolid.fromBoxes(List.of(new Box3d(Double.NaN, 0, 0, 1, 1, 1))));
    }
}
