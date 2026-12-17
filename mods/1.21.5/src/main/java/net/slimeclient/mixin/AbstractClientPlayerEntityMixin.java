package net.slimeclient.mixin;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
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
            cir.setReturnValue(new PlayerSkin(net.slimeclient.cosmetic.SkinChanger.texture, s.textureUrl(), s.capeTexture(), s.elytraTexture(),
                    net.slimeclient.cosmetic.SkinChanger.slim ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE, s.secure()));
        }
        Cosmetics.Look look = Cosmetics.lookFor(self.getUUID());
        if (look == null || look.cape() == null) return;
        PlayerSkin o = cir.getReturnValue();
        ResourceLocation cape = look.cape().texture(); // current frame for mythic capes
        boolean coat = net.slimeclient.cosmetic.Anime2Fx.ownCoat(net.slimeclient.cosmetic.ApexFx.bundle(look.cape()));
        // With no elytra texture, vanilla falls back to the cape texture – so "off" must name the
        // plain elytra explicitly, or the toggle would do nothing.
        ResourceLocation elytra = look.capeOnElytra() ? cape : o.elytraTexture() != null ? o.elytraTexture() : VANILLA_ELYTRA;
        cir.setReturnValue(new PlayerSkin(o.texture(), o.textureUrl(), coat ? null : cape, elytra, o.model(), o.secure()));
    }

    private static final ResourceLocation VANILLA_ELYTRA = ResourceLocation.withDefaultNamespace("textures/entity/equipment/wings/elytra.png");
}