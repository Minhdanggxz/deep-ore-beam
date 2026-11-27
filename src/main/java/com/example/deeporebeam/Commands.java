package com.example.deeporebeam;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.text.Text;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

final class Commands {
    private Commands() {}

    private static int say(CommandContext<FabricClientCommandSource> c, String msg) {
        c.getSource().sendFeedback(Text.literal("§7[DeepOre] §f" + msg));
        return 1;
    }

    private static String onOff(boolean b) {
        return b ? "§aBẬT§f" : "§cTẮT§f";
    }

    private static int info(CommandContext<FabricClientCommandSource> c) {
        Config cfg = Config.get();
        say(c, "seed=" + cfg.seed + " | overlay " + onOff(cfg.enabled) + " | coal " + onOff(cfg.showCoal)
                + " | emerald " + onOff(cfg.showEmerald) + " | bán kính " + cfg.radiusChunks + " chunk");
        say(c, "Sim: " + OreSim.describe());
        say(c, "Đã đào: coal " + cfg.minedCoal + ", emerald " + cfg.minedEmerald);
        return 1;
    }

    static void register(CommandDispatcher<FabricClientCommandSource> dispatcher, CommandRegistryAccess access) {
        dispatcher.register(literal("deeporebeam")
                .executes(Commands::info)
                .then(literal("toggle").executes(c -> {
                    Config cfg = Config.get();
                    cfg.enabled = !cfg.enabled;
                    Config.save();
                    return say(c, "Overlay: " + onOff(cfg.enabled));
                }))
                .then(literal("coal").executes(c -> {
                    Config cfg = Config.get();
                    cfg.showCoal = !cfg.showCoal;
                    Config.save();
                    DeepOreBeamClient.clearSim();
                    return say(c, "Deepslate coal: " + onOff(cfg.showCoal));
                }))
                .then(literal("emerald").executes(c -> {
                    Config cfg = Config.get();
                    cfg.showEmerald = !cfg.showEmerald;
                    Config.save();
                    DeepOreBeamClient.clearSim();
                    return say(c, "Deepslate emerald: " + onOff(cfg.showEmerald));
                }))
                .then(literal("seed").then(argument("seed", LongArgumentType.longArg()).executes(c -> {
                    Config.get().seed = LongArgumentType.getLong(c, "seed");
                    Config.save();
                    DeepOreBeamClient.clearSim();
                    return say(c, "Đã đặt seed = " + Config.get().seed);
                })))
                .then(literal("radius").then(argument("chunks", IntegerArgumentType.integer(1, 16)).executes(c -> {
                    Config.get().radiusChunks = IntegerArgumentType.getInteger(c, "chunks");
                    Config.save();
                    return say(c, "Bán kính quét = " + Config.get().radiusChunks + " chunk");
                })))
                .then(literal("index")
                        .then(literal("coal").then(argument("n", IntegerArgumentType.integer(-1, 500)).executes(c -> {
                            Config.get().coalIndex = IntegerArgumentType.getInteger(c, "n");
                            Config.save();
                            DeepOreBeamClient.clearSim();
                            return say(c, "coal index = " + Config.get().coalIndex + " (-1 = tự tính)");
                        })))
                        .then(literal("emerald").then(argument("n", IntegerArgumentType.integer(-1, 500)).executes(c -> {
                            Config.get().emeraldIndex = IntegerArgumentType.getInteger(c, "n");
                            Config.save();
                            DeepOreBeamClient.clearSim();
                            return say(c, "emerald index = " + Config.get().emeraldIndex + " (-1 = tự tính)");
                        }))))
                .then(literal("debug").executes(c -> {
                    for (String line : DeepOreBeamClient.debugInfo()) say(c, line);
                    return 1;
                }))
                .then(literal("test").executes(c -> {
                    DeepOreBeamClient.startTest();
                    return say(c, "Đã đặt khối test (xanh dương) trước mặt 3 block, 15 giây.");
                }))
                .then(literal("reset").executes(c -> {
                    Config.get().minedCoal = 0;
                    Config.get().minedEmerald = 0;
                    Config.save();
                    return say(c, "Đã đặt lại bộ đếm quặng đã đào.");
                })));
    }
}
