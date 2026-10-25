package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.ui.dashboard.EditorSpectatorHelper;

import net.minecraft.client.network.AbstractClientPlayerEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

@Mixin(AbstractClientPlayerEntity.class)
public class AbstractClientPlayerEntityMixin
{
    /**
     * The field of view widens while flying. Spectator, which the editor uses, always flies, so
     * leaving it would change the view at once; the effect reads the flying state the player
     * will have when the editor is closed instead.
     */
    @ModifyExpressionValue(method = "getFovMultiplier", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/player/PlayerAbilities;flying:Z"))
    private boolean bbs$keepFovFlying(boolean flying)
    {
        return EditorSpectatorHelper.flyingForFov(flying);
    }
}
