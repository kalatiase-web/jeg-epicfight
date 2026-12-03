package com.chainbinder.client;

import com.chainbinder.net.Net;
import com.chainbinder.net.OpenTameScreenPacket;
import com.chainbinder.net.TameChoicePacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

import java.util.function.DoubleConsumer;

/**
 * The UI that opens when you touch a chained mob: mountable or not, where its back is,
 * and whether it should trail after you.
 */
public class TameScreen extends Screen {

    private static final int PANEL_W = 236;
    private static final int PANEL_H = 182;

    private static final int BG = 0xE8101418;
    private static final int EDGE = 0xFF3FE8D0;
    private static final int EDGE_SOFT = 0x553FE8D0;

    private final LivingEntity target;
    private final boolean settingsMode;
    private final double autoY;
    private final double autoZ;

    private boolean mountable;
    private boolean follow;
    private double offY;
    private double offZ;

    private Button mountButton;
    private Button followButton;
    private Slider heightSlider;
    private Slider forwardSlider;

    public TameScreen(LivingEntity target, OpenTameScreenPacket packet) {
        super(Component.translatable(packet.settingsMode
                ? "chainbinder.screen.settings" : "chainbinder.screen.tame", target.getDisplayName()));
        this.target = target;
        this.settingsMode = packet.settingsMode;
        this.mountable = packet.mountable;
        this.follow = packet.follow;
        this.offY = packet.offY;
        this.offZ = packet.offZ;
        this.autoY = packet.autoY;
        this.autoZ = packet.autoZ;
    }

    private int left() { return (this.width - PANEL_W) / 2; }
    private int top() { return (this.height - PANEL_H) / 2; }

    @Override
    protected void init() {
        int x = left() + 14;
        int y = top() + 40;
        int w = PANEL_W - 28;

        this.mountButton = this.addRenderableWidget(Button.builder(mountLabel(), b -> {
            this.mountable = !this.mountable;
            this.mountButton.setMessage(mountLabel());
            updateSliderVisibility();
        }).bounds(x, y, w, 20).build());

        this.followButton = this.addRenderableWidget(Button.builder(followLabel(), b -> {
            this.follow = !this.follow;
            this.followButton.setMessage(followLabel());
        }).bounds(x, y + 24, w, 20).build());

        this.heightSlider = this.addRenderableWidget(new Slider(x, y + 52, w, 20,
                "chainbinder.screen.height", 0.0D, Math.max(1.0D, this.target.getBbHeight() + 1.0D),
                this.offY, v -> this.offY = v));

        this.forwardSlider = this.addRenderableWidget(new Slider(x, y + 76, w, 20,
                "chainbinder.screen.forward", -2.0D, 2.0D, this.offZ, v -> this.offZ = v));

        this.addRenderableWidget(Button.builder(Component.literal("Auto"), b -> {
            this.offY = this.autoY;
            this.offZ = this.autoZ;
            this.heightSlider.setFromValue(this.autoY);
            this.forwardSlider.setFromValue(this.autoZ);
        }).bounds(x, y + 100, 56, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable(this.settingsMode
                ? "chainbinder.screen.save" : "chainbinder.screen.confirm"), b -> {
            Net.sendToServer(new TameChoicePacket(this.target.getId(), this.mountable,
                    this.offY, this.offZ, this.follow, false));
            this.onClose();
        }).bounds(x + 60, y + 100, w - 60, 20).build());

        int bottom = top() + PANEL_H - 28;
        if (this.settingsMode) {
            this.addRenderableWidget(Button.builder(Component.translatable("chainbinder.screen.release")
                    .withStyle(ChatFormatting.RED), b -> {
                Net.sendToServer(new TameChoicePacket(this.target.getId(), this.mountable,
                        this.offY, this.offZ, this.follow, true));
                this.onClose();
            }).bounds(x, bottom, (w / 2) - 2, 20).build());
            this.addRenderableWidget(Button.builder(Component.translatable("chainbinder.screen.cancel"),
                    b -> this.onClose()).bounds(x + (w / 2) + 2, bottom, (w / 2) - 2, 20).build());
        } else {
            this.addRenderableWidget(Button.builder(Component.translatable("chainbinder.screen.cancel"),
                    b -> this.onClose()).bounds(x, bottom, w, 20).build());
        }

        updateSliderVisibility();
    }

    private void updateSliderVisibility() {
        this.heightSlider.active = this.mountable;
        this.forwardSlider.active = this.mountable;
    }

    private Component mountLabel() {
        return Component.translatable(this.mountable
                ? "chainbinder.screen.mountable.on" : "chainbinder.screen.mountable.off")
                .withStyle(this.mountable ? ChatFormatting.AQUA : ChatFormatting.GRAY);
    }

    private Component followLabel() {
        return Component.translatable(this.follow
                ? "chainbinder.screen.follow.on" : "chainbinder.screen.follow.off")
                .withStyle(this.follow ? ChatFormatting.AQUA : ChatFormatting.GRAY);
    }

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        gui.fill(0, 0, this.width, this.height, 0x80000000);

        int x0 = left();
        int y0 = top();
        int x1 = x0 + PANEL_W;
        int y1 = y0 + PANEL_H;

        gui.fill(x0, y0, x1, y1, BG);
        gui.fill(x0, y0, x1, y0 + 1, EDGE);
        gui.fill(x0, y1 - 1, x1, y1, EDGE_SOFT);
        gui.fill(x0, y0, x0 + 1, y1, EDGE_SOFT);
        gui.fill(x1 - 1, y0, x1, y1, EDGE_SOFT);
        gui.fill(x0 + 8, y0 + 30, x1 - 8, y0 + 31, EDGE_SOFT);

        gui.drawCenteredString(this.font, this.title, this.width / 2, y0 + 11, 0xFF3FE8D0);

        String info = String.format("%.1f blocks tall  -  %.0f hp", this.target.getBbHeight(),
                this.target.getMaxHealth());
        gui.drawCenteredString(this.font, Component.literal(info).withStyle(ChatFormatting.DARK_GRAY),
                this.width / 2, y0 + 21, 0xFF8899A0);

        super.render(gui, mouseX, mouseY, partialTick);

        gui.drawCenteredString(this.font, Component.translatable("chainbinder.screen.hint")
                        .withStyle(ChatFormatting.DARK_GRAY), this.width / 2, y1 - 40, 0xFF66777E);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Simple labelled slider. */
    private static class Slider extends AbstractSliderButton {
        private final String key;
        private final double min;
        private final double max;
        private final DoubleConsumer setter;

        Slider(int x, int y, int w, int h, String key, double min, double max, double current, DoubleConsumer setter) {
            super(x, y, w, h, Component.empty(), (current - min) / (max - min));
            this.key = key;
            this.min = min;
            this.max = max;
            this.setter = setter;
            this.updateMessage();
        }

        void setFromValue(double v) {
            this.value = Math.max(0.0D, Math.min(1.0D, (v - this.min) / (this.max - this.min)));
            this.updateMessage();
        }

        private double scaled() {
            return this.min + (this.max - this.min) * this.value;
        }

        @Override
        protected void updateMessage() {
            this.setMessage(Component.translatable(this.key, String.format("%.2f", scaled())));
        }

        @Override
        protected void applyValue() {
            this.setter.accept(scaled());
        }
    }
}
