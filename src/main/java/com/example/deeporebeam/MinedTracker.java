package com.example.deeporebeam;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Đếm số deepslate coal / deepslate emerald thật sự đã bị đào (ore thật -> biến mất gần người chơi). */
public final class MinedTracker {
    private static final Map<Long, Boolean> WATCHED = new HashMap<>(); // true = coal, false = emerald
    private static final int SCAN = 7;
    private static final int FORGET_SQ = 14 * 14;

    private MinedTracker() {}

    public static void clear() {
        WATCHED.clear();
    }

    public static void tick(ClientWorld world, ClientPlayerEntity player) {
        Config cfg = Config.get();
        BlockPos center = player.getBlockPos();
        BlockPos.Mutable m = new BlockPos.Mutable();
        boolean dirty = false;

        Iterator<Map.Entry<Long, Boolean>> it = WATCHED.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, Boolean> e = it.next();
            m.set(e.getKey().longValue());
            int dx = m.getX() - center.getX();
            int dy = m.getY() - center.getY();
            int dz = m.getZ() - center.getZ();
            if (dx * dx + dy * dy + dz * dz > FORGET_SQ) {
                it.remove();
                continue;
            }
            boolean coal = e.getValue();
            BlockState s = world.getBlockState(m);
            if (s.isOf(coal ? Blocks.DEEPSLATE_COAL_ORE : Blocks.DEEPSLATE_EMERALD_ORE)) continue;
            if (s.isAir() || !s.getFluidState().isEmpty()) {
                if (coal) cfg.minedCoal++;
                else cfg.minedEmerald++;
                dirty = true;
            }
            it.remove();
        }

        for (int dx = -SCAN; dx <= SCAN; dx++) {
            for (int dy = -SCAN; dy <= SCAN; dy++) {
                for (int dz = -SCAN; dz <= SCAN; dz++) {
                    m.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    Block b = world.getBlockState(m).getBlock();
                    if (b == Blocks.DEEPSLATE_COAL_ORE) WATCHED.putIfAbsent(m.asLong(), Boolean.TRUE);
                    else if (b == Blocks.DEEPSLATE_EMERALD_ORE) WATCHED.putIfAbsent(m.asLong(), Boolean.FALSE);
                }
            }
        }

        if (dirty) Config.save();
    }
}
