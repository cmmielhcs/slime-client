package net.slimeclient.mixin;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.slimeclient.platform.StateKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.IdentityHashMap;
import java.util.Map;

/** Gives every entity render state a small map for {@link StateKey} values (2.27, replaces Fabric's RenderStateDataKey). */
@Mixin(EntityRenderState.class)
public class RenderStateDataMixin implements StateKey.Holder {
    @Unique
    private final Map<StateKey<?>, Object> slime$data = new IdentityHashMap<>(4);

    @Override
    public Map<StateKey<?>, Object> slime$data() {
        return slime$data;
    }
}
