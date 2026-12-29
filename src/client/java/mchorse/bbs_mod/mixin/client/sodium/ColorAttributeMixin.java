package mchorse.bbs_mod.mixin.client.sodium;

import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import net.caffeinemc.mods.sodium.api.vertex.attributes.common.ColorAttribute;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ColorAttribute.class)
public class ColorAttributeMixin
{
    @ModifyVariable(method = "set", at = @At("HEAD"), ordinal = 0, remap = false)
    private static int onSet(int color)
    {
        if (RecolorVertexConsumer.getActiveColor() != null)
        {
            Colors.COLOR.set(color);
            Color tint = RecolorVertexConsumer.getActiveColor();

            /* Sodium packs its colors as ABGR: what was read as red is the blue, and the other way around */
            Colors.COLOR.r *= tint.b;
            Colors.COLOR.g *= tint.g;
            Colors.COLOR.b *= tint.r;
            Colors.COLOR.a *= tint.a;

            return Colors.COLOR.getARGBColor();
        }

        return color;
    }
}
