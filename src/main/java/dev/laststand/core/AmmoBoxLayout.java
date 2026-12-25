package dev.laststand.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Geometry of the ammo box as scaled blocks. Coordinates are blocks relative to the box's floor
 * centre: x across the front, y up, z towards the front.
 */
public final class AmmoBoxLayout {
    private AmmoBoxLayout() {}

    /** A box from its minimum corner and size. {@code block} is a Material name. */
    public record Part(String block, float x, float y, float z, float sx, float sy, float sz) {}

    public static final float WIDTH = 1.4f, DEPTH = 1.0f, HEIGHT = 0.70f;
    private static final float WALL = 0.07f, FLOOR = 0.08f;
    private static final int COLUMNS = 6, ROWS = 4;
    private static final float TIP = 0.09f, MIN_BODY = 0.05f, MAX_BODY = 0.56f;
    private static final String[] COLOURS = {
            "RED_CONCRETE", "YELLOW_CONCRETE", "LIME_CONCRETE", "LIGHT_BLUE_CONCRETE", "ORANGE_CONCRETE"};

    /** The wooden crate; never changes. */
    public static List<Part> crate() {
        float x0 = -WIDTH / 2, z0 = -DEPTH / 2;
        List<Part> parts = new ArrayList<>();
        parts.add(new Part("SPRUCE_PLANKS", x0, 0, z0, WIDTH, FLOOR, DEPTH));
        // Two slats per side with a gap, so the ammo shows through when it is low.
        for (float y : new float[]{FLOOR, 0.42f}) {
            float h = 0.28f;
            parts.add(new Part("OAK_PLANKS", x0, y, z0, WIDTH, h, WALL));                 // back
            parts.add(new Part("OAK_PLANKS", x0, y, -z0 - WALL, WIDTH, h, WALL));         // front
            parts.add(new Part("OAK_PLANKS", x0, y, z0, WALL, h, DEPTH));                 // left
            parts.add(new Part("OAK_PLANKS", -x0 - WALL, y, z0, WALL, h, DEPTH));         // right
        }
        for (float x : new float[]{x0 - 0.02f, -x0 - 0.10f}) {
            for (float z : new float[]{z0 - 0.02f, -z0 - 0.10f}) {
                parts.add(new Part("STRIPPED_DARK_OAK_LOG", x, 0, z, 0.12f, HEIGHT + 0.03f, 0.12f));
            }
        }
        return List.copyOf(parts);
    }

    /**
     * The cartridges, body then tip per cell. The list always has the same size and order, so each
     * entry maps to one display entity; an empty box gives zero-sized parts.
     */
    public static List<Part> cartridges(double fraction) {
        double f = Math.clamp(fraction, 0, 1);
        float innerW = WIDTH - 2 * WALL, innerD = DEPTH - 2 * WALL;
        float cellW = innerW / COLUMNS, cellD = innerD / ROWS;
        float w = cellW * 0.72f, d = cellD * 0.72f;
        List<Part> parts = new ArrayList<>(COLUMNS * ROWS * 2);
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                float x = -innerW / 2 + column * cellW + (cellW - w) / 2;
                float z = -innerD / 2 + row * cellD + (cellD - d) / 2;
                // Fixed per-cell unevenness so the fill reads as loose ammo, not a flat lid.
                float jitter = 1 - ((column * 5 + row * 3) % 4) * 0.06f;
                float body = f <= 0 ? 0 : (float) (MIN_BODY + (MAX_BODY - MIN_BODY) * f) * jitter;
                float shown = f <= 0 ? 0 : 1;
                String colour = COLOURS[(column + row * 2) % COLOURS.length];
                parts.add(new Part(colour, x, FLOOR, z, w * shown, body, d * shown));
                parts.add(new Part("GOLD_BLOCK", x + w * 0.2f, FLOOR + body, z + d * 0.2f,
                        w * 0.6f * shown, TIP * shown, d * 0.6f * shown));
            }
        }
        return parts;
    }
}
