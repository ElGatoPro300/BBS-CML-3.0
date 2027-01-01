package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.renderers.item.ItemLayers;
import mchorse.bbs_mod.forms.renderers.mob.MobBevel;
import mchorse.bbs_mod.forms.renderers.mob.MobMeasure;
import mchorse.bbs_mod.forms.renderers.mob.MobShape;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.item.ItemStackRenderState;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import com.mojang.blaze3d.vertex.PoseStack;

/** The renderers of the mobs draw what they hold and wear from here, with no item stack nor holder at hand. */
@Mixin(ItemStackRenderState.class)
public class ItemRenderStateMixin
{
    /** An item held by a mob form goes with the bone that holds it, also when a geometry modifier changes its shape (see MobShape). */
    @WrapMethod(method = "render")
    private void bbs$renderMobItem(PoseStack matrices, MultiBufferSource consumers, int light, int overlay, Operation<Void> original)
    {
        ItemStackRenderState item = (ItemStackRenderState) (Object) this;
        ItemRenderStateAccessor state = (ItemRenderStateAccessor) this;

        if (MobMeasure.isActive())
        {
            MobMeasure.item(ItemLayers.of(item), state.bbs$mode(), state.bbs$leftHand(), matrices);

            return;
        }

        MobShape.item(matrices, (parts) -> MobMeasure.item(ItemLayers.of(item), state.bbs$mode(), state.bbs$leftHand(), matrices, parts), () -> MobBevel.without(() -> original.call(matrices, consumers, light, overlay)));
    }
}
