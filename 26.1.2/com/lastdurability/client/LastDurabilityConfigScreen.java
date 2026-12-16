package com.lastdurability.client;

import com.lastdurability.config.ModConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

public class LastDurabilityConfigScreen extends Screen {
    private final Screen parent;
    private final ModConfig config = ModConfig.get();

    public LastDurabilityConfigScreen(Screen parent) {
        super(Component.literal("LastDurability"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int y = this.height / 4;

        this.addRenderableWidget(Button.builder(
                getEnabledLabel(),
                btn -> {
                    config.enabled = !config.enabled;
                    btn.setMessage(getEnabledLabel());
                }
        ).bounds(centerX - 110, y, 220, 20).build());

        y += 28;
        addStepRow(centerX, y, "Tools: ", () -> config.toolThreshold, v -> config.toolThreshold = v, 1, 100);

        y += 28;
        addStepRow(centerX, y, "Replacing the elytra: ", () -> config.elytraSwitchThreshold, v -> {
            config.elytraSwitchThreshold = v;
            config.sanitize();
        }, 1, 50);

        y += 28;
        addStepRow(centerX, y, "Warning: ", () -> config.elytraWarningThreshold, v -> {
            config.elytraWarningThreshold = v;
            config.sanitize();
        }, 1, 200);

        y += 36;
        this.addRenderableWidget(Button.builder(
                CommonComponents.GUI_DONE,
                btn -> {
                    ModConfig.save();
                    this.onClose();
                }
        ).bounds(centerX - 110, y, 220, 20).build());
    }

    private void addStepRow(
            int centerX,
            int y,
            String prefix,
            IntSupplier getter,
            IntConsumer setter,
            int min,
            int max
    ) {
        Button valueBtn = Button.builder(
                Component.literal(prefix + getter.getAsInt()),
                b -> {
                }
        ).bounds(centerX - 80, y, 160, 20).build();
        valueBtn.active = false;
        this.addRenderableWidget(valueBtn);

        this.addRenderableWidget(Button.builder(
                Component.literal("-"),
                b -> {
                    setter.accept(Math.max(min, getter.getAsInt() - 1));
                    rebuildWidgets();
                }
        ).bounds(centerX - 110, y, 26, 20).build());

        this.addRenderableWidget(Button.builder(
                Component.literal("+"),
                b -> {
                    setter.accept(Math.min(max, getter.getAsInt() + 1));
                    rebuildWidgets();
                }
        ).bounds(centerX + 84, y, 26, 20).build());
    }

    private Component getEnabledLabel() {
        return Component.literal("Mod: " + (config.enabled ? "On" : "Off"));
    }

    @Override
    public void onClose() {
        ModConfig.save();
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        int titleX = (this.width - this.font.width(this.title)) / 2;
        graphics.text(this.font, this.title, titleX, 20, 0xFFFFFFFF, true);
    }
}
