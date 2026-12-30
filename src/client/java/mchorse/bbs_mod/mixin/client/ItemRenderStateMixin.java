package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.renderers.mob.MobBevel;
import mchorse.bbs_mod.forms.renderers.mob.MobMeasure;
import mchorse.bbs_mod.forms.renderers.mob.MobShape;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

/** The renderers of the mobs draw what they hold and wear from here, with no item stack nor holder at hand. */
@Mixin(ItemRenderState.class)
public class ItemRenderStateMixin
{
    /** An item held by a mob form goes with the bone that holds it, also when a geometry modifier changes its shape (see MobShape). */
    @WrapMethod(method = "render")
    private void bbs$renderMobItem(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, int overlay, int outline, Operation<Void> original)
    {
        ItemRenderState item = (ItemRenderState) (Object) this;

        if (MobMeasure.isActive())
        {
            MobMeasure.item(item, matrices);

            return;
        }

        MobBevel.item(queue, (sharp) -> MobShape.item(matrices, (parts) -> MobMeasure.item(item, matrices, parts), sharp, (commands) -> original.call(matrices, commands, light, overlay, outline)));
    }
}
