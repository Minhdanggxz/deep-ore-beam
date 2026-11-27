package com.example.deeporebeam;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.BuiltinRegistries;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.CheckedRandom;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.Biome;
import net.minecraft.util.math.random.ChunkRandom;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.OrePlacedFeatures;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.util.PlacedFeatureIndexer;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Mô phỏng sinh quặng của vanilla 1.21.1 từ seed (giống OreSim của Meteor).
 * Chỉ mô phỏng ore_coal_lower và ore_emerald (coal upper ở y>=136 không bao giờ chạm deepslate).
 */
public final class OreSim {
    public enum Type { COAL, EMERALD }

    public static final class OreBlock {
        public final BlockPos pos;
        public final Type type;
        public boolean visible;

        OreBlock(BlockPos pos, Type type) {
            this.pos = pos;
            this.type = type;
        }
    }

    public static final class Vein {
        public final Type type;
        public final List<OreBlock> blocks = new ArrayList<>();
        public boolean notified;

        Vein(Type type) {
            this.type = type;
        }
    }

    private static final class Def {
        final Type type;
        final int count;
        final int size;
        final float discard;
        final int minY;
        final int maxY;
        int autoIndex = -1;
        Set<RegistryKey<Biome>> biomes;

        Def(Type type, int count, int size, float discard, int minY, int maxY) {
            this.type = type;
            this.count = count;
            this.size = size;
            this.discard = discard;
            this.minY = minY;
            this.maxY = maxY;
        }

        int index() {
            int override = type == Type.COAL ? Config.get().coalIndex : Config.get().emeraldIndex;
            return override >= 0 ? override : autoIndex;
        }

        // TrapezoidHeightProvider với plateau = 0
        int sampleY(ChunkRandom random) {
            int k = maxY - minY;
            int l = k / 2;
            int m = k - l;
            return minY + random.nextInt(m + 1) + random.nextInt(l + 1);
        }
    }

    private static final int STEP = GenerationStep.Feature.UNDERGROUND_ORES.ordinal();

    private static final Set<String> NON_OVERWORLD = Set.of(
            "nether_wastes", "soul_sand_valley", "crimson_forest", "warped_forest", "basalt_deltas",
            "the_end", "small_end_islands", "end_midlands", "end_highlands", "end_barrens", "the_void");

    private static final Def COAL = new Def(Type.COAL, 20, 17, 0.5f, 0, 192);
    private static final Def EMERALD = new Def(Type.EMERALD, 100, 3, 0.0f, -16, 480);
    private static final Def[] DEFS = {COAL, EMERALD};

    private static boolean initTried;
    private static boolean initOk;
    private static String error = "";

    private static final Map<Block, Integer> CLASS_CACHE = new HashMap<>();

    private OreSim() {}

    // ---------------------------------------------------------------- init

    public static boolean ensureInit() {
        if (!initTried) {
            initTried = true;
            try {
                init();
                initOk = true;
            } catch (Throwable t) {
                initOk = false;
                error = String.valueOf(t);
                t.printStackTrace();
            }
        }
        return initOk;
    }

    public static String getError() {
        return error;
    }

    public static String describe() {
        if (!initTried) return "chưa khởi tạo";
        if (!initOk) return "lỗi: " + error;
        return "coal index=" + COAL.index() + ", emerald index=" + EMERALD.index()
                + " (số biome có emerald: " + (EMERALD.biomes == null ? 0 : EMERALD.biomes.size()) + ")";
    }

    private static void init() {
        RegistryWrapper.WrapperLookup lookup = BuiltinRegistries.createWrapperLookup();
        RegistryWrapper.Impl<Biome> biomeReg = lookup.getWrapperOrThrow(RegistryKeys.BIOME);
        RegistryWrapper.Impl<PlacedFeature> featReg = lookup.getWrapperOrThrow(RegistryKeys.PLACED_FEATURE);

        List<RegistryEntry.Reference<Biome>> biomes = new ArrayList<>();
        biomeReg.streamEntries().forEach(e -> {
            if (!NON_OVERWORLD.contains(e.registryKey().getValue().getPath())) biomes.add(e);
        });

        List<PlacedFeatureIndexer.IndexedFeatures> sorted = PlacedFeatureIndexer.collectIndexedFeatures(
                List.copyOf(biomes), b -> b.value().getGenerationSettings().getFeatures(), true);
        PlacedFeatureIndexer.IndexedFeatures step = sorted.get(STEP);

        setup(COAL, OrePlacedFeatures.ORE_COAL_LOWER, featReg, biomes, step);
        setup(EMERALD, OrePlacedFeatures.ORE_EMERALD, featReg, biomes, step);
    }

    private static void setup(Def def, RegistryKey<PlacedFeature> key,
                              RegistryWrapper.Impl<PlacedFeature> featReg,
                              List<RegistryEntry.Reference<Biome>> biomes,
                              PlacedFeatureIndexer.IndexedFeatures step) {
        PlacedFeature pf = featReg.getOrThrow(key).value();
        def.autoIndex = step.features().indexOf(pf);
        Set<RegistryKey<Biome>> allowed = new HashSet<>();
        for (RegistryEntry.Reference<Biome> b : biomes) {
            boolean has = false;
            for (var list : b.value().getGenerationSettings().getFeatures()) {
                if (list.stream().anyMatch(e -> e.value().equals(pf))) {
                    has = true;
                    break;
                }
            }
            if (has) allowed.add(b.registryKey());
        }
        def.biomes = allowed;
    }

    // ---------------------------------------------------------------- block classes

    /** 0 = không phải target, 1 = target đá thường, 2 = target deepslate. */
    public static int classify(BlockState state) {
        return CLASS_CACHE.computeIfAbsent(state.getBlock(), OreSim::classifyBlock);
    }

    private static int classifyBlock(Block b) {
        if (b == Blocks.DEEPSLATE || b == Blocks.INFESTED_DEEPSLATE) return 2;
        if (b == Blocks.STONE || b == Blocks.GRANITE || b == Blocks.DIORITE || b == Blocks.ANDESITE
                || b == Blocks.INFESTED_STONE) return 1;
        String path = Registries.BLOCK.getId(b).getPath();
        if (path.endsWith("_ore")) return path.startsWith("deepslate_") ? 2 : 1;
        return 0;
    }

    // ---------------------------------------------------------------- simulation

    public static boolean neighborsLoaded(ClientWorld world, int cx, int cz) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (world.getChunkManager().getWorldChunk(cx + dx, cz + dz) == null) return false;
            }
        }
        return true;
    }

    public static List<Vein> simulate(ClientWorld world, int cx, int cz, long seed) {
        List<Vein> result = new ArrayList<>();
        Config cfg = Config.get();
        ChunkRandom random = new ChunkRandom(new CheckedRandom(0L));
        int startX = cx << 4;
        int startZ = cz << 4;
        long popSeed = random.setPopulationSeed(seed, startX, startZ);

        for (Def def : DEFS) {
            boolean want = def.type == Type.COAL
                    ? (cfg.showCoal || cfg.notifyCoal)
                    : (cfg.showEmerald || cfg.notifyEmerald);
            if (!want || def.index() < 0) continue;

            random.setDecoratorSeed(popSeed, def.index(), STEP);
            Set<Long> placed = new HashSet<>();
            for (int n = 0; n < def.count; n++) {
                int x = random.nextInt(16) + startX;
                int z = random.nextInt(16) + startZ;
                int y = def.sampleY(random);
                BlockPos origin = new BlockPos(x, y, z);

                if (def.biomes != null) {
                    Optional<RegistryKey<Biome>> key = world.getBiome(origin).getKey();
                    if (key.isEmpty() || !def.biomes.contains(key.get())) continue;
                }

                Vein vein = generate(world, random, origin, def, placed);
                if (vein != null && !vein.blocks.isEmpty()) result.add(vein);
            }
        }
        return result;
    }

    private static Vein generate(ClientWorld world, ChunkRandom random, BlockPos origin, Def def, Set<Long> placed) {
        float f = random.nextFloat() * (float) Math.PI;
        float g = (float) def.size / 8.0F;
        int i = MathHelper.ceil(((float) def.size / 16.0F * 2.0F + 1.0F) / 2.0F);
        double startX = origin.getX() + Math.sin(f) * g;
        double endX = origin.getX() - Math.sin(f) * g;
        double startZ = origin.getZ() + Math.cos(f) * g;
        double endZ = origin.getZ() - Math.cos(f) * g;
        double startY = origin.getY() + random.nextInt(3) - 2;
        double endY = origin.getY() + random.nextInt(3) - 2;
        int ox = origin.getX() - MathHelper.ceil(g) - i;
        int oy = origin.getY() - 2 - i;
        int oz = origin.getZ() - MathHelper.ceil(g) - i;
        int hSize = 2 * (MathHelper.ceil(g) + i);
        int vSize = 2 * (2 + i);

        for (int s = ox; s <= ox + hSize; s++) {
            for (int t = oz; t <= oz + hSize; t++) {
                if (oy <= world.getTopY(Heightmap.Type.OCEAN_FLOOR, s, t)) {
                    return veinPart(world, random, def, placed, startX, endX, startZ, endZ, startY, endY,
                            ox, oy, oz, hSize, vSize);
                }
            }
        }
        return null;
    }

    private static Vein veinPart(ClientWorld world, ChunkRandom random, Def def, Set<Long> placed,
                                 double sx, double ex, double sz, double ez, double sy, double ey,
                                 int ox, int oy, int oz, int hSize, int vSize) {
        Vein vein = new Vein(def.type);
        BitSet bits = new BitSet(hSize * vSize * hSize);
        BlockPos.Mutable mutable = new BlockPos.Mutable();
        int size = def.size;
        double[] ds = new double[size * 4];

        for (int k = 0; k < size; k++) {
            float f = (float) k / (float) size;
            double px = MathHelper.lerp((double) f, sx, ex);
            double py = MathHelper.lerp((double) f, sy, ey);
            double pz = MathHelper.lerp((double) f, sz, ez);
            double h = random.nextDouble() * (double) size / 16.0;
            double l = ((double) (MathHelper.sin((float) Math.PI * f) + 1.0F) * h + 1.0) / 2.0;
            ds[k * 4] = px;
            ds[k * 4 + 1] = py;
            ds[k * 4 + 2] = pz;
            ds[k * 4 + 3] = l;
        }

        for (int k = 0; k < size - 1; k++) {
            if (ds[k * 4 + 3] <= 0.0) continue;
            for (int m = k + 1; m < size; m++) {
                if (ds[m * 4 + 3] <= 0.0) continue;
                double a = ds[k * 4] - ds[m * 4];
                double b = ds[k * 4 + 1] - ds[m * 4 + 1];
                double c = ds[k * 4 + 2] - ds[m * 4 + 2];
                double r = ds[k * 4 + 3] - ds[m * 4 + 3];
                if (r * r > a * a + b * b + c * c) {
                    if (r > 0.0) ds[m * 4 + 3] = -1.0;
                    else ds[k * 4 + 3] = -1.0;
                }
            }
        }

        for (int k = 0; k < size; k++) {
            double rad = ds[k * 4 + 3];
            if (rad < 0.0) continue;
            double cx = ds[k * 4];
            double cy = ds[k * 4 + 1];
            double cz = ds[k * 4 + 2];
            int minX = Math.max(MathHelper.floor(cx - rad), ox);
            int minY = Math.max(MathHelper.floor(cy - rad), oy);
            int minZ = Math.max(MathHelper.floor(cz - rad), oz);
            int maxX = Math.max(MathHelper.floor(cx + rad), minX);
            int maxY = Math.max(MathHelper.floor(cy + rad), minY);
            int maxZ = Math.max(MathHelper.floor(cz + rad), minZ);

            for (int bx = minX; bx <= maxX; bx++) {
                double u = ((double) bx + 0.5 - cx) / rad;
                if (u * u >= 1.0) continue;
                for (int by = minY; by <= maxY; by++) {
                    double w = ((double) by + 0.5 - cy) / rad;
                    if (u * u + w * w >= 1.0) continue;
                    for (int bz = minZ; bz <= maxZ; bz++) {
                        double v = ((double) bz + 0.5 - cz) / rad;
                        if (u * u + w * w + v * v >= 1.0 || world.isOutOfHeightLimit(by)) continue;

                        int idx = bx - ox + (by - oy) * hSize + (bz - oz) * hSize * vSize;
                        if (bits.get(idx)) continue;
                        bits.set(idx);

                        mutable.set(bx, by, bz);
                        long packed = mutable.asLong();
                        if (placed.contains(packed)) continue;

                        int kind = classify(world.getBlockState(mutable));
                        if (kind == 0) continue;

                        float chance = def.discard;
                        boolean place;
                        if (chance <= 0.0f) {
                            place = true;
                        } else if (chance >= 1.0f) {
                            place = !adjacentToAir(world, mutable);
                        } else {
                            place = random.nextFloat() >= chance || !adjacentToAir(world, mutable);
                        }

                        if (place) {
                            placed.add(packed);
                            if (kind == 2) vein.blocks.add(new OreBlock(mutable.toImmutable(), def.type));
                        }
                    }
                }
            }
        }
        return vein;
    }

    private static boolean adjacentToAir(ClientWorld world, BlockPos pos) {
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (Direction d : Direction.values()) {
            m.set(pos, d);
            if (world.getBlockState(m).isAir()) return true;
        }
        return false;
    }
}
