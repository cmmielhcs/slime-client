package net.slimeclient.platform;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

import java.util.Map;

/**
 * Extra values on an entity's render state (2.27) – what Fabric API's RenderStateDataKey did, without Fabric API, so it
 * works on Forge and NeoForge too. The map lives on the state through RenderStateDataMixin.
 */
public final class StateKey<T> {
    private final String name;

    private StateKey(String name) {
        this.name = name;
    }

    public static <T> StateKey<T> create(String name) {
        return new StateKey<>(name);
    }

    public interface Holder {
        Map<StateKey<?>, Object> slime$data();
    }

    public static <T> void set(EntityRenderState state, StateKey<T> key, T value) {
        ((Holder) state).slime$data().put(key, value);
    }

    @SuppressWarnings("unchecked")
    public static <T> T get(EntityRenderState state, StateKey<T> key) {
        return (T) ((Holder) state).slime$data().get(key);
    }

    public static <T> T getOr(EntityRenderState state, StateKey<T> key, T fallback) {
        T v = get(state, key);
        return v != null ? v : fallback;
    }

    @Override
    public String toString() {
        return name;
    }
}
