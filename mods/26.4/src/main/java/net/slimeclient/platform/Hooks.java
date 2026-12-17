package net.slimeclient.platform;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Loader-neutral events (2.27). The mod registers here; the Fabric entry forwards Fabric API events, the Forge /
 * NeoForge jar fires them from its own mixins (net.slimeclient.fml.mixin).
 */
public final class Hooks {
    private Hooks() {}

    public interface Hud { void render(GuiGraphicsExtractor ctx, DeltaTracker tick); }
    public interface Attack { void attack(Player player, Entity target); }
    public interface World { void render(PoseStack matrices, SubmitNodeCollector queue); }

    public static final List<Consumer<Minecraft>> END_TICK = new CopyOnWriteArrayList<>();
    public static final List<Consumer<Minecraft>> STOPPING = new CopyOnWriteArrayList<>();
    public static final List<Runnable> DISCONNECT = new CopyOnWriteArrayList<>();
    public static final List<Hud> HUD = new CopyOnWriteArrayList<>();
    public static final List<Attack> ATTACK = new CopyOnWriteArrayList<>();
    /** in the world, right before entities are drawn */
    public static final List<World> BEFORE_ENTITIES = new CopyOnWriteArrayList<>();
    /** own tooltip parts (the shulker preview): null when not ours */
    public static final List<Function<TooltipComponent, ClientTooltipComponent>> TOOLTIP = new CopyOnWriteArrayList<>();

    /** a game (system) message from the server; overlay = the action bar */
    public static final List<java.util.function.BiConsumer<net.minecraft.network.chat.Component, Boolean>> GAME_MESSAGE = new CopyOnWriteArrayList<>();

    public static void gameMessage(net.minecraft.network.chat.Component message, boolean overlay) {
        for (var c : GAME_MESSAGE) c.accept(message, overlay);
    }

    public static void endTick(Minecraft mc) {
        net.slimeclient.util.TextInput.tick(mc);
        for (Consumer<Minecraft> c : END_TICK) c.accept(mc);
    }

    public static void stopping(Minecraft mc) {
        for (Consumer<Minecraft> c : STOPPING) c.accept(mc);
    }

    public static void disconnect() {
        for (Runnable r : DISCONNECT) r.run();
    }

    public static void hud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        for (Hud h : HUD) h.render(ctx, tick);
    }

    public static void attack(Player player, Entity target) {
        for (Attack a : ATTACK) a.attack(player, target);
    }

    public static void beforeEntities(PoseStack matrices, SubmitNodeCollector queue) {
        for (World w : BEFORE_ENTITIES) w.render(matrices, queue);
    }

    public static ClientTooltipComponent tooltip(TooltipComponent data) {
        for (Function<TooltipComponent, ClientTooltipComponent> f : TOOLTIP) {
            ClientTooltipComponent c = f.apply(data);
            if (c != null) return c;
        }
        return null;
    }
}
