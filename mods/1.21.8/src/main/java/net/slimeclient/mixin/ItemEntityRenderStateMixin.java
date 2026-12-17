package net.slimeclient.mixin;

import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.slimeclient.compat.ItemStateData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Item Physics / Item Highlight: whether the item lies on the ground, its entity id, and whether it is highlighted. */
@Mixin(ItemEntityRenderState.class)
public class ItemEntityRenderStateMixin implements ItemStateData {
    @Unique
    private boolean slime$grounded = true, slime$highlight;
    @Unique
    private int slime$id;

    @Override
    public boolean slime$grounded() {
        return slime$grounded;
    }

    @Override
    public int slime$id() {
        return slime$id;
    }

    @Override
    public boolean slime$highlight() {
        return slime$highlight;
    }

    @Override
    public void slime$set(boolean grounded, int id, boolean highlight) {
        slime$grounded = grounded;
        slime$id = id;
        slime$highlight = highlight;
    }
}
