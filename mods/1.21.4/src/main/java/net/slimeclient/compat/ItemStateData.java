package net.slimeclient.compat;

/**
 * Extra data on an item entity's render state (added by ItemEntityRenderStateMixin): Fabric API's RenderStateDataKey
 * only exists from its 1.21.8 builds on, so 1.21.6 / 1.21.7 need their own fields.
 */
public interface ItemStateData {
    boolean slime$grounded();

    int slime$id();

    boolean slime$highlight();

    void slime$set(boolean grounded, int id, boolean highlight);
}
