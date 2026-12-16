package com.lastdurability.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public class ModConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("lastdurability.json");

    private static ModConfig instance = new ModConfig();

    public boolean enabled = true;
    public int toolThreshold = 5;
    public int elytraSwitchThreshold = 2;
    public int elytraWarningThreshold = 15;

    public static ModConfig get() {
        return instance;
    }

    public static void load() {
        if (!Files.exists(CONFIG_PATH)) {
            save();
            return;
        }
        try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
            ModConfig loaded = GSON.fromJson(reader, ModConfig.class);
            if (loaded != null) {
                loaded.sanitize();
                instance = loaded;
            }
        } catch (IOException e) {
            instance = new ModConfig();
        }
    }

    public static void save() {
        instance.sanitize();
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
                GSON.toJson(instance, writer);
            }
        } catch (IOException ignored) {
        }
    }

    public void sanitize() {
        toolThreshold = clamp(toolThreshold, 1, 100);
        elytraSwitchThreshold = clamp(elytraSwitchThreshold, 1, 50);
        elytraWarningThreshold = clamp(elytraWarningThreshold, elytraSwitchThreshold, 200);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
