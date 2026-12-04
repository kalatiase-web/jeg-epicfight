package com.chainbinder.client;

import com.chainbinder.net.Net;
import com.chainbinder.net.OpenTameScreenPacket;
import com.chainbinder.net.TameChoicePacket;
import com.chainbinder.tame.Taming;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.lwjgl.glfw.GLFW;

/**
 * Taming / mount UI. Shows the mob's actual model side on; click or drag anywhere on it to choose
 * the exact point the player will sit, with a ghost of the rider drawn where they would end up.
 */
public class TameScreen extends Screen {

    private static final int PANEL_W = 320;
    private static final int PANEL_H = 236;

    private static final int BG = 0xEE0D1115;
    private static final int VIEW_BG = 0xFF141A20;
    private static final int EDGE = 0xFF3FE8D0;
    private static final int EDGE_SOFT = 0x553FE8D0;
    private static final int MARKER = 0xFFFFD24A;
    private static final int GHOST = 0x883FE8D0;

    private final LivingEntity target;
    private final boolean settingsMode;
    private final double autoY;
    private final double autoZ;
    private final boolean autoFlies;

    private boolean mountable;
    private boolean follow;
    private boolean guard;
    private int flight;
    private double offY;
    private double offZ;
    private double offX;
    /** 90 is a side view, 180 is the front. Free-spin with a right-drag. */
    private float viewYaw = 90.0F;
    private float zoom = 1.0F;
    private float baseScale = 16.0F;

    private Button mountButton;
    private Button flightButton;
    private Button followButton;
    private Button guardButton;

    // viewport, recomputed in init()
    private int viewX0, viewY0, viewX1, viewY1;
    private float scale;
    private int originX, originY;

    public TameScreen(LivingEntity target, OpenTameScreenPacket packet) {
        super(Component.translatable(packet.settingsMode
                ? "chainbinder.screen.settings" : "chainbinder.screen.tame", target.getDisplayName()));
        this.target = target;
        this.settingsMode = packet.settingsMode;
        this.mountable = packet.mountable;
        this.follow = packet.follow;
        this.guard = packet.guard;
        this.flight = packet.flight;
        this.offY = packet.offY;
        this.offZ = packet.offZ;
        this.offX = packet.offX;
        this.autoY = packet.autoY;
        this.autoZ = packet.autoZ;
        this.autoFlies = packet.autoFlies;
    }

    private int left() { return (this.width - PANEL_W) / 2; }
    private int top() { return (this.height - PANEL_H) / 2; }

    @Override
    protected void init() {
        int x0 = left();
        int y0 = top();

        this.viewX0 = x0 + 12;
        this.viewY0 = y0 + 30;
        this.viewX1 = x0 + 156;
        this.viewY1 = y0 + 200;

        float h = Math.max(0.5F, this.target.getBbHeight());
        float w = Math.max(0.5F, this.target.getBbWidth());
        float byHeight = (this.viewY1 - this.viewY0 - 26) / h;
        float byWidth = (this.viewX1 - this.viewX0 - 24) / Math.max(w, h * 0.35F);
        this.baseScale = Math.max(4.0F, Math.min(byHeight, byWidth));
        this.scale = this.baseScale * this.zoom;
        this.originX = (this.viewX0 + this.viewX1) / 2;
        this.originY = this.viewY1 - 14;

        int bx = x0 + 164;
        int bw = 144;
        int by = y0 + 32;

        this.mountButton = this.addRenderableWidget(Button.builder(mountLabel(), b -> {
            this.mountable = !this.mountable;
            this.mountButton.setMessage(mountLabel());
        }).bounds(bx, by, bw, 20).build());

        this.flightButton = this.addRenderableWidget(Button.builder(flightLabel(), b -> {
            this.flight = (this.flight + 1) % 3;
            this.flightButton.setMessage(flightLabel());
        }).bounds(bx, by + 22, bw, 20).build());

        this.followButton = this.addRenderableWidget(Button.builder(followLabel(), b -> {
            this.follow = !this.follow;
            this.followButton.setMessage(followLabel());
        }).bounds(bx, by + 44, bw, 20).build());

        this.guardButton = this.addRenderableWidget(Button.builder(guardLabel(), b -> {
            this.guard = !this.guard;
            this.guardButton.setMessage(guardLabel());
        }).bounds(bx, by + 66, bw, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("chainbinder.screen.view"), b -> {
            this.viewYaw = 90.0F;
            this.zoom = 1.0F;
            this.scale = this.baseScale;
        }).bounds(bx, by + 88, bw, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable("chainbinder.screen.auto"), b -> {
            this.offY = this.autoY;
            this.offZ = this.autoZ;
            this.offX = 0.0D;
        }).bounds(bx, by + 110, bw, 20).build());

        this.addRenderableWidget(Button.builder(Component.translatable(this.settingsMode
                ? "chainbinder.screen.save" : "chainbinder.screen.confirm"), b -> {
            send(false);
            this.onClose();
        }).bounds(bx, by + 136, bw, 20).build());

        if (this.settingsMode) {
            this.addRenderableWidget(Button.builder(Component.translatable("chainbinder.screen.release")
                    .withStyle(ChatFormatting.RED), b -> {
                send(true);
                this.onClose();
            }).bounds(bx, by + 158, bw, 20).build());
        }

        this.addRenderableWidget(Button.builder(Component.translatable("chainbinder.screen.cancel"),
                b -> this.onClose()).bounds(bx, by + 180, bw, 20).build());
    }

    private void send(boolean release) {
        Net.sendToServer(new TameChoicePacket(this.target.getId(), this.mountable,
                this.offY, this.offZ, this.follow, release, this.flight, this.guard, this.offX));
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

    private Component guardLabel() {
        return Component.translatable(this.guard
                        ? "chainbinder.screen.guard.on" : "chainbinder.screen.guard.off")
                .withStyle(this.guard ? ChatFormatting.AQUA : ChatFormatting.GRAY);
    }

    private Component flightLabel() {
        String key = switch (this.flight) {
            case Taming.FLIGHT_ALWAYS -> "chainbinder.screen.flight.always";
            case Taming.FLIGHT_NEVER -> "chainbinder.screen.flight.never";
            default -> this.autoFlies ? "chainbinder.screen.flight.auto_yes" : "chainbinder.screen.flight.auto_no";
        };
        return Component.translatable(key).withStyle(this.flight == Taming.FLIGHT_NEVER
                ? ChatFormatting.GRAY : ChatFormatting.AQUA);
    }

    /* ------------------------------------------------------------------ picking */

    private boolean inView(double mx, double my) {
        return mx >= this.viewX0 && mx <= this.viewX1 && my >= this.viewY0 && my <= this.viewY1;
    }

    private double phi() {
        return Math.toRadians(this.viewYaw - 90.0F);
    }

    /** Seat point to screen: how far across the viewport it sits at this rotation. */
    private double acrossScreen() {
        return this.offZ * Math.cos(phi()) - this.offX * Math.sin(phi());
    }

    /** Seat point into the screen: untouched when you click, so you can refine from any angle. */
    private double intoScreen() {
        return this.offZ * Math.sin(phi()) + this.offX * Math.cos(phi());
    }

    private void pick(double mx, double my) {
        double cos = Math.cos(phi());
        double sin = Math.sin(phi());
        double across = (mx - this.originX) / this.scale;
        double depth = intoScreen();

        double limit = Math.max(1.5D, this.target.getBbWidth() * 1.6D);
        double z = across * cos + depth * sin;
        double x = -across * sin + depth * cos;

        this.offZ = Math.max(-limit, Math.min(limit, z));
        this.offX = Math.max(-limit, Math.min(limit, x));
        this.offY = Math.max(0.0D, Math.min(this.target.getBbHeight() + 1.0D,
                (this.originY - my) / this.scale));
        this.mountable = true;
        this.mountButton.setMessage(mountLabel());
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (inView(mx, my)) {
            this.zoom = (float) Math.max(0.25D, Math.min(8.0D, this.zoom * Math.pow(1.15D, delta)));
            this.scale = this.baseScale * this.zoom;
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (inView(mx, my) && button == 0) {
            pick(mx, my);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button == 0 && inView(mx, my)) {
            pick(mx, my);
            return true;
        }
        if (button == 1) {
            // right-drag spins the model so you can reach any side of it
            this.viewYaw = (this.viewYaw + (float) dx * 1.6F) % 360.0F;
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        double step = (mods & GLFW.GLFW_MOD_SHIFT) != 0 ? 0.01D : 0.05D;
        switch (key) {
            case GLFW.GLFW_KEY_UP -> { this.offY = Math.min(this.target.getBbHeight() + 1.0D, this.offY + step); return true; }
            case GLFW.GLFW_KEY_DOWN -> { this.offY = Math.max(0.0D, this.offY - step); return true; }
            case GLFW.GLFW_KEY_RIGHT -> { nudgeAcross(step); return true; }
            case GLFW.GLFW_KEY_LEFT -> { nudgeAcross(-step); return true; }
            case GLFW.GLFW_KEY_Q -> { this.viewYaw = (this.viewYaw - 15.0F) % 360.0F; return true; }
            case GLFW.GLFW_KEY_E -> { this.viewYaw = (this.viewYaw + 15.0F) % 360.0F; return true; }
            default -> { }
        }
        return super.keyPressed(key, scan, mods);
    }

    /** Nudges the seat along whichever axis is currently left-to-right on screen. */
    private void nudgeAcross(double step) {
        double cos = Math.cos(phi());
        double sin = Math.sin(phi());
        double across = acrossScreen() + step;
        double depth = intoScreen();
        this.offZ = across * cos + depth * sin;
        this.offX = -across * sin + depth * cos;
    }

    /* ------------------------------------------------------------------ drawing */

    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        gui.fill(0, 0, this.width, this.height, 0x90000000);

        int x0 = left();
        int y0 = top();
        int x1 = x0 + PANEL_W;
        int y1 = y0 + PANEL_H;

        gui.fill(x0, y0, x1, y1, BG);
        gui.fill(x0, y0, x1, y0 + 1, EDGE);
        gui.fill(x0, y1 - 1, x1, y1, EDGE_SOFT);
        gui.fill(x0, y0, x0 + 1, y1, EDGE_SOFT);
        gui.fill(x1 - 1, y0, x1, y1, EDGE_SOFT);

        gui.drawCenteredString(this.font, this.title, this.width / 2, y0 + 10, 0xFF3FE8D0);

        // model viewport
        gui.fill(this.viewX0, this.viewY0, this.viewX1, this.viewY1, VIEW_BG);
        gui.fill(this.viewX0, this.viewY0, this.viewX1, this.viewY0 + 1, EDGE_SOFT);
        gui.fill(this.viewX0, this.viewY1 - 1, this.viewX1, this.viewY1, EDGE_SOFT);
        gui.fill(this.viewX0, this.viewY0, this.viewX0 + 1, this.viewY1, EDGE_SOFT);
        gui.fill(this.viewX1 - 1, this.viewY0, this.viewX1, this.viewY1, EDGE_SOFT);
        // ground line
        gui.fill(this.viewX0 + 6, this.originY, this.viewX1 - 6, this.originY + 1, 0x44FFFFFF);

        gui.enableScissor(this.viewX0 + 1, this.viewY0 + 1, this.viewX1 - 1, this.viewY1 - 1);
        drawModel(gui, partialTick);
        drawSeatMarker(gui);
        gui.disableScissor();

        super.render(gui, mouseX, mouseY, partialTick);

        String nums = String.format("height %.2f   forward %.2f   side %.2f   zoom %.1fx",
                this.offY, this.offZ, this.offX, this.zoom);
        gui.drawCenteredString(this.font, Component.literal(nums).withStyle(ChatFormatting.GRAY),
                (this.viewX0 + this.viewX1) / 2, this.viewY1 + 6, 0xFF8FA3AC);
        gui.drawCenteredString(this.font, Component.translatable("chainbinder.screen.pick_hint")
                .withStyle(ChatFormatting.DARK_GRAY), this.width / 2, y1 - 12, 0xFF66777E);
    }

    private void drawModel(GuiGraphics gui, float partialTick) {
        try {
            float bodyYaw = Mth.rotLerp(partialTick, this.target.yBodyRotO, this.target.yBodyRot);
            float side = this.viewYaw;

            PoseStack pose = gui.pose();
            pose.pushPose();
            pose.translate(this.originX, this.originY, 60.0F);
            pose.scale(this.scale, -this.scale, this.scale);
            pose.mulPose(Axis.YP.rotationDegrees(bodyYaw - 180.0F + side));

            Lighting.setupForEntityInInventory();
            EntityRenderDispatcher dispatcher = this.minecraft.getEntityRenderDispatcher();
            dispatcher.setRenderShadow(false);
            MultiBufferSource.BufferSource buffers = this.minecraft.renderBuffers().bufferSource();
            dispatcher.render(this.target, 0.0D, 0.0D, 0.0D, 0.0F, partialTick, pose, buffers, 15728880);
            buffers.endBatch();
            dispatcher.setRenderShadow(true);
            Lighting.setupFor3DItems();

            pose.popPose();
        } catch (Exception ignored) {
            // some modded renderers refuse to draw outside the world; fall back to an outline
            int w = (int) (this.target.getBbWidth() * this.scale);
            int h = (int) (this.target.getBbHeight() * this.scale);
            gui.fill(this.originX - w / 2, this.originY - h, this.originX + w / 2, this.originY, 0x33FFFFFF);
        }
    }

    private void drawSeatMarker(GuiGraphics gui) {
        int sx = (int) Math.round(this.originX + acrossScreen() * this.scale);
        int sy = (int) Math.round(this.originY - this.offY * this.scale);

        // ghost of the rider, so you can see what you are actually choosing
        int pw = Math.max(2, (int) (0.6F * this.scale));
        int ph = Math.max(4, (int) (1.5F * this.scale));
        gui.fill(sx - pw / 2, sy - ph, sx + pw / 2, sy, GHOST);

        gui.fill(sx - 6, sy, sx + 7, sy + 1, MARKER);
        gui.fill(sx, sy - 6, sx + 1, sy + 7, MARKER);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
