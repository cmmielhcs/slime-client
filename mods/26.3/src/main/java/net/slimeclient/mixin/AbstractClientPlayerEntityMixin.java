package net.slimeclient.mixin;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import net.slimeclient.cosmetic.Cosmetics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
public class AbstractClientPlayerEntityMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void slime$cape(CallbackInfoReturnable<PlayerSkin> cir) {
        AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
        // a skin changed in game: on you at once (servers hand it to the others when you rejoin)
        var me = net.minecraft.client.Minecraft.getInstance().player;
        if (net.slimeclient.cosmetic.SkinChanger.texture != null && me != null && self.getUUID().equals(me.getUUID())) {
            PlayerSkin s = cir.getReturnValue();
            cir.setReturnValue(new PlayerSkin(asset(net.slimeclient.cosmetic.SkinChanger.texture), s.cape(), s.elytra(),
                    net.slimeclient.cosmetic.SkinChanger.slim ? net.minecraft.world.entity.player.PlayerModelType.SLIM : net.minecraft.world.entity.player.PlayerModelType.WIDE, s.secure()));
        }
        Cosmetics.Look look = Cosmetics.lookFor(self.getUUID());
        if (look == null || look.cape() == null) return;
        PlayerSkin o = cir.getReturnValue();
        Identifier cape = look.cape().texture(); // current frame for mythic capes
        boolean coat = net.slimeclient.cosmetic.Anime2Fx.ownCoat(net.slimeclient.cosmetic.ApexFx.bundle(look.cape()));
        // With no elytra texture, vanilla falls back to the cape texture – so "off" must name the
        // plain elytra explicitly, or the toggle would do nothing.
        ClientAsset.Texture elytra = look.capeOnElytra() ? asset(cape) : o.elytra() != null ? o.elytra() : asset(VANILLA_ELYTRA);
        cir.setReturnValue(new PlayerSkin(o.body(), coat ? null : asset(cape), elytra, o.model(), o.secure()));
    }

    private static ClientAsset.Texture asset(Identifier texture) {
        return new ClientAsset.ResourceTexture(texture, texture);
    }

    private static final Identifier VANILLA_ELYTRA = Identifier.withDefaultNamespace("textures/entity/equipment/wings/elytra.png");
}
