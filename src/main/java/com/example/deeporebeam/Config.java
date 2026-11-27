package com.example.deeporebeam;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config instance = new Config();

    public long seed = 6608149111735331168L;
    public boolean enabled = true;
    public boolean showCoal = true;
    public boolean showEmerald = true;
    public int radiusChunks = 8;
    public int beamHeight = 40;
    public int beamRange = 128;
    public boolean notifyCoal = false;
    public boolean notifyEmerald = true;
    public int notifyRange = 160;
    public boolean sound = true;
    public boolean showMinedBar = true;
    /** -1 = tự tính bằng feature sorter; >=0 = ép index feature (step UNDERGROUND_ORES). */
    public int coalIndex = -1;
    public int emeraldIndex = -1;
    public int minedCoal = 0;
    public int minedEmerald = 0;

    public static Config get() {
        return instance;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("deeporebeam.json");
    }

    public static void load() {
        Path p = file();
        if (Files.exists(p)) {
            try (Reader r = Files.newBufferedReader(p)) {
                Config c = GSON.fromJson(r, Config.class);
                if (c != null) instance = c;
            } catch (Exception e) {
                System.err.println("[DeepOreBeam] Không đọc được config: " + e);
            }
        }
        save();
    }

    public static void save() {
        try (Writer w = Files.newBufferedWriter(file())) {
            GSON.toJson(instance, w);
        } catch (IOException e) {
            System.err.println("[DeepOreBeam] Không lưu được config: " + e);
        }
    }
}
