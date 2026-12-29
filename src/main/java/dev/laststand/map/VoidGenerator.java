package dev.laststand.map;

import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

/**
 * Genuine all-air generator for fresh map worlds: no noise, surface, bedrock, caves, decorations,
 * mobs or structures, and no vanilla spawn platform. Only {@link MapStarter} writes any blocks.
 * The biome provider fixes every column to {@code minecraft:the_void}.
 */
public final class VoidGenerator extends ChunkGenerator {
    private final BiomeProvider biomes = new VoidBiomeProvider();

    @Override public void generateNoise(WorldInfo worldInfo, Random random, int chunkX, int chunkZ, ChunkData chunkData) {}
    @Override public void generateSurface(WorldInfo worldInfo, Random random, int chunkX, int chunkZ, ChunkData chunkData) {}
    @Override public void generateBedrock(WorldInfo worldInfo, Random random, int chunkX, int chunkZ, ChunkData chunkData) {}
    @Override public void generateCaves(WorldInfo worldInfo, Random random, int chunkX, int chunkZ, ChunkData chunkData) {}

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo worldInfo) {
        return biomes;
    }

    @Override
    public int getBaseHeight(WorldInfo worldInfo, Random random, int x, int z, HeightMap heightMap) {
        return worldInfo.getMinHeight();
    }

    @Override
    public ChunkData generateChunkData(World world, Random random, int chunkX, int chunkZ, BiomeGrid biomeGrid) {
        return createChunkData(world);
    }

    @Override public boolean canSpawn(World world, int x, int z) { return true; }
    @Override public List<BlockPopulator> getDefaultPopulators(World world) { return Collections.emptyList(); }
    @Override public Location getFixedSpawnLocation(World world, Random random) { return null; }
    @Override public boolean isParallelCapable() { return true; }

    @Override public boolean shouldGenerateNoise() { return false; }
    @Override public boolean shouldGenerateNoise(WorldInfo worldInfo, Random random, int chunkX, int chunkZ) { return false; }
    @Override public boolean shouldGenerateSurface() { return false; }
    @Override public boolean shouldGenerateSurface(WorldInfo worldInfo, Random random, int chunkX, int chunkZ) { return false; }
    @Override public boolean shouldGenerateBedrock() { return false; }
    @Override public boolean shouldGenerateCaves() { return false; }
    @Override public boolean shouldGenerateCaves(WorldInfo worldInfo, Random random, int chunkX, int chunkZ) { return false; }
    @Override public boolean shouldGenerateDecorations() { return false; }
    @Override public boolean shouldGenerateDecorations(WorldInfo worldInfo, Random random, int chunkX, int chunkZ) { return false; }
    @Override public boolean shouldGenerateMobs() { return false; }
    @Override public boolean shouldGenerateMobs(WorldInfo worldInfo, Random random, int chunkX, int chunkZ) { return false; }
    @Override public boolean shouldGenerateStructures() { return false; }
    @Override public boolean shouldGenerateStructures(WorldInfo worldInfo, Random random, int chunkX, int chunkZ) { return false; }
}
