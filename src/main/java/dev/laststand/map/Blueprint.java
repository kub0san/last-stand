package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

/**
 * Mutable voxel blueprint: block positions mapped to block states. Generators write into a
 * blueprint in pure Java (no world access), so layouts can be unit-tested, quality-checked,
 * exported for preview rendering and only then flushed into a Bukkit world. Positions that were
 * never written are air.
 */
public final class Blueprint {
    private final Map<BlockPos, BlockSpec> blocks = new LinkedHashMap<>();

    // ---- placement ----

    public void set(int x, int y, int z, Material material) {
        place(x, y, z, BlockSpec.plain(material));
    }

    /** Places a block with raw block-state properties, e.g. {@code "facing=north,half=top"}. */
    public void set(int x, int y, int z, Material material, String props) {
        place(x, y, z, BlockSpec.of(material, props));
    }

    public void place(int x, int y, int z, BlockSpec spec) {
        blocks.put(new BlockPos(x, y, z), Objects.requireNonNull(spec, "spec"));
    }

    public void place(BlockPos pos, BlockSpec spec) {
        blocks.put(Objects.requireNonNull(pos, "pos"), Objects.requireNonNull(spec, "spec"));
    }

    public void remove(int x, int y, int z) {
        blocks.remove(new BlockPos(x, y, z));
    }

    public BlockSpec specAt(int x, int y, int z) {
        return blocks.get(new BlockPos(x, y, z));
    }

    public Material materialAt(int x, int y, int z) {
        BlockSpec spec = specAt(x, y, z);
        return spec == null ? null : spec.material();
    }

    public boolean isEmpty(int x, int y, int z) {
        return !blocks.containsKey(new BlockPos(x, y, z));
    }

    /** True when the cell holds a solid (collidable) block; empty cells and passable props are false. */
    public boolean isSolid(int x, int y, int z) {
        Material m = materialAt(x, y, z);
        return m != null && isSolidMaterial(m);
    }

    /**
     * Pure-Java solidity classification (Material#isSolid needs a live server registry, so tests
     * and the export tool cannot call it). Everything is solid except air, fluids and the usual
     * non-collidable props.
     */
    public static boolean isSolidMaterial(Material m) {
        return !isPassableMaterial(m);
    }

    public static boolean isPassableMaterial(Material m) {
        String n = m.name();
        if (n.endsWith("_CARPET") || n.endsWith("_BUTTON") || n.endsWith("_SIGN") || n.endsWith("_BANNER")
                || n.endsWith("_PRESSURE_PLATE") || n.endsWith("_SAPLING") || n.endsWith("_TORCH")
                || n.endsWith("_TULIP")) {
            return true;
        }
        return switch (n) {
            case "AIR", "CAVE_AIR", "VOID_AIR", "WATER", "LAVA", "LANTERN", "SOUL_LANTERN", "COPPER_LANTERN",
                 "DEAD_BUSH", "COBWEB", "SHORT_GRASS", "TALL_GRASS", "FERN", "LARGE_FERN", "DANDELION", "POPPY",
                 "BLUE_ORCHID", "ALLIUM", "AZURE_BLUET", "OXEYE_DAISY", "CORNFLOWER", "LILY_OF_THE_VALLEY",
                 "TORCHFLOWER", "RAIL", "POWERED_RAIL", "DETECTOR_RAIL", "ACTIVATOR_RAIL", "TRIPWIRE",
                 "IRON_CHAIN", "COPPER_CHAIN", "EXPOSED_COPPER_CHAIN", "WEATHERED_COPPER_CHAIN",
                 "OXIDIZED_COPPER_CHAIN", "WAXED_COPPER_CHAIN", "WAXED_EXPOSED_COPPER_CHAIN",
                 "WAXED_WEATHERED_COPPER_CHAIN", "WAXED_OXIDIZED_COPPER_CHAIN",
                 "TRIPWIRE_HOOK", "REDSTONE_WIRE", "LEVER", "LADDER", "VINE", "SNOW", "FIRE", "SOUL_FIRE",
                 "STRING", "GLOW_LICHEN", "SCULK_VEIN", "HANGING_ROOTS", "PALE_HANGING_MOSS" -> true;
            default -> false;
        };
    }

    /** True for full blocks that fences, walls, panes and bars visually connect to. */
    public static boolean occludes(Material m) {
        if (isPassableMaterial(m)) return false;
        String n = m.name();
        if (n.contains("GLASS") || isPane(m) || isFence(m) || isWall(m) || isGate(m)) return false;
        return !(n.endsWith("_TRAPDOOR") || n.endsWith("_DOOR") || n.endsWith("_SLAB") || n.endsWith("_STAIRS"));
    }

    /** True when the cell is empty or holds a non-solid block (air, water, signs, rails, ...). */
    public boolean isPassable(int x, int y, int z) {
        return !isSolid(x, y, z);
    }

    // ---- block-state helpers ----

    public void stairs(int x, int y, int z, Material material, BlockFace facing) {
        stairs(x, y, z, material, facing, false);
    }

    public void stairs(int x, int y, int z, Material material, BlockFace facing, boolean top) {
        place(x, y, z, BlockSpec.of(material,
                "facing=" + face(facing) + ",half=" + (top ? "top" : "bottom")));
    }

    public void slab(int x, int y, int z, Material material, boolean top) {
        place(x, y, z, BlockSpec.of(material, "type=" + (top ? "top" : "bottom")));
    }

    /** Places a full double slab block. */
    public void doubleSlab(int x, int y, int z, Material material) {
        place(x, y, z, BlockSpec.of(material, "type=double"));
    }

    public void trapdoor(int x, int y, int z, Material material, BlockFace facing, boolean open, boolean top) {
        place(x, y, z, BlockSpec.of(material,
                "facing=" + face(facing) + ",half=" + (top ? "top" : "bottom") + ",open=" + open));
    }

    /** Places a two-block-high door: lower half at {@code y}, upper half at {@code y + 1}. */
    public void door(int x, int y, int z, Material material, BlockFace facing, boolean open, boolean hingeRight) {
        String base = "facing=" + face(facing) + ",hinge=" + (hingeRight ? "right" : "left") + ",open=" + open;
        place(x, y, z, BlockSpec.of(material, base + ",half=lower"));
        place(x, y + 1, z, BlockSpec.of(material, base + ",half=upper"));
    }

    public void fenceGate(int x, int y, int z, Material material, BlockFace facing, boolean open) {
        place(x, y, z, BlockSpec.of(material, "facing=" + face(facing) + ",open=" + open + ",in_wall=false"));
    }

    public void log(int x, int y, int z, Material material, Axis axis) {
        place(x, y, z, BlockSpec.of(material, "axis=" + axis(axis)));
    }

    public void lantern(int x, int y, int z, Material material, boolean hanging) {
        place(x, y, z, BlockSpec.of(material, "hanging=" + hanging));
    }

    public void chain(int x, int y, int z, Material material, Axis axis) {
        place(x, y, z, BlockSpec.of(material, "axis=" + axis(axis)));
    }

    public void ladder(int x, int y, int z, Material material, BlockFace facing) {
        place(x, y, z, BlockSpec.of(material, "facing=" + face(facing)));
    }

    public void campfire(int x, int y, int z, Material material, BlockFace facing, boolean lit) {
        place(x, y, z, BlockSpec.of(material, "facing=" + face(facing) + ",lit=" + lit));
    }

    public void waterloggedSlab(int x, int y, int z, Material material) {
        place(x, y, z, BlockSpec.of(material, "type=bottom,waterlogged=true"));
    }

    // ---- queries ----

    public Map<BlockPos, BlockSpec> blocks() {
        return Collections.unmodifiableMap(blocks);
    }

    public int size() {
        return blocks.size();
    }

    /** Inclusive bounding box of every placed block, or null when the blueprint is empty. */
    public Cuboid bounds() {
        if (blocks.isEmpty()) return null;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos p : blocks.keySet()) {
            minX = Math.min(minX, p.x()); minY = Math.min(minY, p.y()); minZ = Math.min(minZ, p.z());
            maxX = Math.max(maxX, p.x()); maxY = Math.max(maxY, p.y()); maxZ = Math.max(maxZ, p.z());
        }
        return new Cuboid(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
    }

    // ---- shape auto-connection ----

    /**
     * Fills in connection properties for fences, walls, panes and iron bars from the blueprint's
     * own neighbours (the server does not recompute shapes for physics-free placements). Call once
     * after the layout is complete and before flushing to a world; idempotent.
     */
    public void connectShapes() {
        java.util.List<Map.Entry<BlockPos, BlockSpec>> snapshot = new java.util.ArrayList<>(blocks.entrySet());
        for (Map.Entry<BlockPos, BlockSpec> entry : snapshot) {
            BlockPos p = entry.getKey();
            BlockSpec spec = entry.getValue();
            Material m = spec.material();
            if (isFence(m)) {
                place(p, BlockSpec.of(m, sides(p, m, true)));
            } else if (isWall(m)) {
                Material above = materialAt(p.x(), p.y() + 1, p.z());
                boolean post = above == null || !occludes(above);
                place(p, BlockSpec.of(m, "up=" + post + "," + sides(p, m, false)));
            } else if (isPane(m)) {
                place(p, BlockSpec.of(m, sides(p, m, true)));
            }
        }
    }

    private String sides(BlockPos p, Material self, boolean boolValues) {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
            boolean connect = connectsTo(materialAt(p.x() + face.getModX(), p.y(), p.z() + face.getModZ()), self);
            if (!first) sb.append(',');
            first = false;
            sb.append(face(face)).append('=').append(boolValues ? Boolean.toString(connect) : (connect ? "tall" : "none"));
        }
        return sb.toString();
    }

    private static boolean connectsTo(Material neighbor, Material self) {
        if (neighbor == null) return false;
        if (isFence(neighbor) || isWall(neighbor) || isPane(neighbor) || isGate(neighbor)) return true;
        if (neighbor == self) return true;
        return occludes(neighbor);
    }

    public static boolean isFence(Material m) {
        return m.name().endsWith("_FENCE");
    }

    public static boolean isWall(Material m) {
        return m.name().endsWith("_WALL");
    }

    public static boolean isPane(Material m) {
        return m == Material.IRON_BARS || m.name().endsWith("_PANE");
    }

    public static boolean isGate(Material m) {
        return m.name().endsWith("_FENCE_GATE");
    }

    // ---- property text helpers ----

    public static String face(BlockFace face) {
        return switch (face) {
            case NORTH -> "north";
            case SOUTH -> "south";
            case EAST -> "east";
            case WEST -> "west";
            case UP -> "up";
            case DOWN -> "down";
            default -> throw new IllegalArgumentException("Unsupported facing: " + face);
        };
    }

    public static String axis(Axis axis) {
        return switch (axis) {
            case X -> "x";
            case Y -> "y";
            case Z -> "z";
        };
    }
}
