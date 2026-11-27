package com.example.deeporebeam;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class DeepOreBeamClient implements ClientModInitializer {
    /** Danh sách ore đang hiển thị (cập nhật mỗi 10 tick trên client thread). */
    public static volatile List<OreSim.OreBlock> renderList = new ArrayList<>();

    public static volatile BlockPos testPos;
    public static volatile long testUntil;

    private static final Map<Long, List<OreSim.Vein>> CACHE = new HashMap<>();
    private static ClientWorld lastWorld;
    private static long cachedSeed;
    private static int tickCounter;
    private static boolean initErrorShown;
    private static KeyBinding toggleKey;

    @Override
    public void onInitializeClient() {
        Config.load();
        cachedSeed = Config.get().seed;

        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.deeporebeam.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.deeporebeam"));

        ClientTickEvents.END_CLIENT_TICK.register(DeepOreBeamClient::onTick);
        WorldRenderEvents.LAST.register(BeamRenderer::render);
        HudRenderCallback.EVENT.register(DeepOreBeamClient::onHud);
        ClientCommandRegistrationCallback.EVENT.register(Commands::register);
    }

    public static void startTest() {
        ClientPlayerEntity p = MinecraftClient.getInstance().player;
        if (p == null) return;
        testPos = BlockPos.ofFloored(p.getPos().add(p.getRotationVec(1.0f).multiply(3.0)));
        testUntil = System.currentTimeMillis() + 15000L;
    }

    public static List<String> debugInfo() {
        List<String> out = new ArrayList<>();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return out;
        Vec3d pp = mc.player.getPos();
        int veins = 0, blocks = 0, vis = 0;
        double best = Double.MAX_VALUE;
        OreSim.OreBlock bestOb = null;
        for (List<OreSim.Vein> l : CACHE.values()) {
            for (OreSim.Vein v : l) {
                veins++;
                for (OreSim.OreBlock ob : v.blocks) {
                    blocks++;
                    if (ob.visible) vis++;
                    double dx = ob.pos.getX() + 0.5 - pp.x, dy = ob.pos.getY() + 0.5 - pp.y, dz = ob.pos.getZ() + 0.5 - pp.z;
                    double d = dx * dx + dy * dy + dz * dz;
                    if (d < best) { best = d; bestOb = ob; }
                }
            }
        }
        out.add("Chunk đã sim: " + CACHE.size() + " | vein: " + veins + " | block: " + blocks + " | visible: " + vis
                + " | đang vẽ: " + renderList.size() + " | y người chơi: " + (int) pp.y);
        if (bestOb != null) {
            String now = Registries.BLOCK.getId(mc.world.getBlockState(bestOb.pos).getBlock()).getPath();
            out.add("Gần nhất: " + bestOb.type + " " + bestOb.pos.getX() + " " + bestOb.pos.getY() + " " + bestOb.pos.getZ()
                    + " (cách " + (int) Math.sqrt(best) + ") | hiện tại là: " + now + " | visible=" + bestOb.visible);
        } else {
            out.add("Chưa có block sim nào.");
        }
        return out;
    }

    public static void clearSim() {
        CACHE.clear();
        renderList = new ArrayList<>();
    }

    private static void clearAll() {
        clearSim();
        MinedTracker.clear();
        lastWorld = null;
    }

    private static void onTick(MinecraftClient mc) {
        Config cfg = Config.get();

        while (toggleKey.wasPressed()) {
            cfg.enabled = !cfg.enabled;
            Config.save();
            if (mc.player != null) {
                mc.player.sendMessage(Text.literal("§7[DeepOre] " + (cfg.enabled ? "§aBẬT" : "§cTẮT")), true);
            }
        }

        ClientWorld world = mc.world;
        ClientPlayerEntity player = mc.player;
        if (world == null || player == null) {
            if (lastWorld != null) clearAll();
            return;
        }
        if (world != lastWorld) {
            clearAll();
            lastWorld = world;
        }

        tickCounter++;

        if (tickCounter % 4 == 0) MinedTracker.tick(world, player);

        if (world.getRegistryKey() != World.OVERWORLD || !cfg.enabled) {
            if (!renderList.isEmpty()) renderList = new ArrayList<>();
            return;
        }

        if (cachedSeed != cfg.seed) {
            CACHE.clear();
            cachedSeed = cfg.seed;
        }

        boolean wantCoal = cfg.showCoal || cfg.notifyCoal;
        boolean wantEmerald = cfg.showEmerald || cfg.notifyEmerald;
        if (!wantCoal && !wantEmerald) {
            if (!renderList.isEmpty()) renderList = new ArrayList<>();
            return;
        }

        if (tickCounter % 2 == 0) simulateOne(world, player);
        if (tickCounter % 10 == 0) refresh(world, player);
    }

    private static void simulateOne(ClientWorld world, ClientPlayerEntity player) {
        if (!OreSim.ensureInit()) {
            if (!initErrorShown) {
                initErrorShown = true;
                player.sendMessage(Text.literal("§c[DeepOre] Lỗi khởi tạo sim: " + OreSim.getError()), false);
            }
            return;
        }
        Config cfg = Config.get();
        int r = Math.max(1, Math.min(16, cfg.radiusChunks));
        ChunkPos pc = player.getChunkPos();
        for (int d = 0; d <= r; d++) {
            for (int dx = -d; dx <= d; dx++) {
                for (int dz = -d; dz <= d; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != d) continue;
                    int cx = pc.x + dx;
                    int cz = pc.z + dz;
                    long key = ChunkPos.toLong(cx, cz);
                    if (CACHE.containsKey(key)) continue;
                    if (!OreSim.neighborsLoaded(world, cx, cz)) continue;
                    CACHE.put(key, OreSim.simulate(world, cx, cz, cfg.seed));
                    return;
                }
            }
        }
    }

    private static void refresh(ClientWorld world, ClientPlayerEntity player) {
        Config cfg = Config.get();
        int r = Math.max(1, Math.min(16, cfg.radiusChunks));
        ChunkPos pc = player.getChunkPos();
        Vec3d pp = player.getPos();
        double notifyRangeSq = (double) cfg.notifyRange * cfg.notifyRange;

        List<OreSim.OreBlock> out = new ArrayList<>();
        List<Text> messages = new ArrayList<>();

        Iterator<Map.Entry<Long, List<OreSim.Vein>>> it = CACHE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, List<OreSim.Vein>> e = it.next();
            long k = e.getKey();
            int cx = ChunkPos.getPackedX(k);
            int cz = ChunkPos.getPackedZ(k);
            if (Math.abs(cx - pc.x) > r + 2 || Math.abs(cz - pc.z) > r + 2) {
                it.remove();
                continue;
            }

            for (OreSim.Vein v : e.getValue()) {
                boolean show = v.type == OreSim.Type.COAL ? cfg.showCoal : cfg.showEmerald;
                int visibleCount = 0;
                double best = Double.MAX_VALUE;
                BlockPos bestPos = null;

                for (OreSim.OreBlock ob : v.blocks) {
                    boolean vis = world.getChunkManager().getWorldChunk(ob.pos.getX() >> 4, ob.pos.getZ() >> 4) != null
                            && OreSim.classify(world.getBlockState(ob.pos)) == 2;
                    ob.visible = vis;
                    if (!vis) continue;
                    visibleCount++;
                    if (show) out.add(ob);
                    double dx = ob.pos.getX() + 0.5 - pp.x;
                    double dy = ob.pos.getY() + 0.5 - pp.y;
                    double dz = ob.pos.getZ() + 0.5 - pp.z;
                    double dist = dx * dx + dy * dy + dz * dz;
                    if (dist < best) {
                        best = dist;
                        bestPos = ob.pos;
                    }
                }

                if (visibleCount > 0 && !v.notified && bestPos != null) {
                    boolean want = v.type == OreSim.Type.COAL ? cfg.notifyCoal : cfg.notifyEmerald;
                    if (want && best <= notifyRangeSq && messages.size() < 8) {
                        v.notified = true;
                        String name = v.type == OreSim.Type.COAL ? "Deepslate coal" : "Deepslate emerald";
                        messages.add(Text.literal("§a[DeepOre] §f" + name + ": §e" + visibleCount
                                + "§f quặng tại §e" + bestPos.getX() + " " + bestPos.getY() + " " + bestPos.getZ()
                                + " §7(cách " + (int) Math.sqrt(best) + " block)"));
                    }
                }
            }
        }

        renderList = out;

        if (!messages.isEmpty()) {
            for (Text t : messages) player.sendMessage(t, false);
            if (cfg.sound) {
                MinecraftClient.getInstance().getSoundManager().play(
                        PositionedSoundInstance.master(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.2f, 1.0f));
            }
        }
    }

    private static void onHud(DrawContext ctx, RenderTickCounter tickCounter) {
        Config cfg = Config.get();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!cfg.showMinedBar || mc.player == null || mc.options.hudHidden) return;
        Text t = Text.literal("Đã đào: than đá sâu " + cfg.minedCoal + " | emerald sâu " + cfg.minedEmerald);
        ctx.drawTextWithShadow(mc.textRenderer, t, 6, 6, 0xFFFFFF);
    }
}
