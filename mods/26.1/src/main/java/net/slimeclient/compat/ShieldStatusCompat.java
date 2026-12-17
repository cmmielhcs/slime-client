package net.slimeclient.compat;

/**
 * Shield Status (Walksy, MIT) colours shields by their state: green when ready, red while an axe has disabled it.
 * Cosmetic shields ask it for the same colour here (by reflection, so the mod is optional) and are tinted with it.
 */
public final class ShieldStatusCompat {
    /** The ShieldSpecialRenderer (it implements ShieldDrawer through BuiltinModelItemRendererMixin). */
    public static Object drawer;
    private static boolean looked;
    private static java.lang.reflect.Method getColor, getRGB;
    private static java.lang.reflect.Field enabled;

    private ShieldStatusCompat() {}

    private static void look() {
        if (looked) return;
        looked = true;
        // 4.2.x: ShieldStatusConfig, 4.1.x: Config
        for (String n : new String[] {"walksy.shieldstatus.config.ShieldStatusConfig", "walksy.shieldstatus.config.Config"}) {
            try {
                Class<?> c = Class.forName(n, false, ShieldStatusCompat.class.getClassLoader());
                getColor = c.getMethod("getColor", net.minecraft.world.entity.player.Player.class);
                try { enabled = c.getField("modEnabled"); } catch (Throwable ignored) {}
                return;
            } catch (Throwable ignored) {}
        }
    }

    /** The ARGB colour Shield Status gives the shield being drawn now, or -1 when it isn't installed or is off. */
    public static int tint() {
        look();
        if (getColor == null) return -1;
        try {
            if (enabled != null && !enabled.getBoolean(null)) return -1;
            Object h = net.slimeclient.cosmetic.Cosmetics.renderingHolder;
            // the holder's state; a shield on an armor stand or mob has none (never the local player's)
            if (h != null && !(h instanceof net.minecraft.world.entity.player.Player)) return -1;
            net.minecraft.world.entity.player.Player p = h instanceof net.minecraft.world.entity.player.Player pl ? pl
                    : net.minecraft.client.Minecraft.getInstance().player;
            if (p == null) return -1;
            Object col = getColor.invoke(null, p);
            if (col == null) return -1;
            if (getRGB == null) getRGB = col.getClass().getMethod("getRGB");
            int rgb = (Integer) getRGB.invoke(col);
            if ((rgb >>> 24) == 0) rgb |= 0xFF000000;
            return rgb;
        } catch (Throwable t) {
            getColor = null; // an unknown Shield Status version: leave cosmetic shields as they are
            return -1;
        }
    }

    /** colour × tint per channel (how Shield Status tints the vanilla shield). */
    public static int mul(int c, int t) {
        if (t == -1) return c;
        int a = ((c >>> 24) * (t >>> 24)) / 255;
        int r = (((c >> 16) & 255) * ((t >> 16) & 255)) / 255;
        int g = (((c >> 8) & 255) * ((t >> 8) & 255)) / 255;
        int b = ((c & 255) * (t & 255)) / 255;
        return a << 24 | r << 16 | g << 8 | b;
    }
}
