package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.morphing.IMorphProvider;

import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The size of the players since 1.21.9, which they share with the mannequins. */
@Mixin(Avatar.class)
public class AvatarMixin
{
    @Inject(method = "getDefaultDimensions", at = @At("RETURN"), cancellable = true)
    public void onGetDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> info)
    {
        if (this instanceof IMorphProvider provider)
        {
            Form form = provider.getMorph().getForm();

            if (form != null && form.hitbox.get())
            {
                Avatar player = (Avatar) (Object) this;
                EntityDimensions dimensions = info.getReturnValue();
                float height = form.hitboxHeight.get() * (player.isShiftKeyDown() ? form.hitboxSneakMultiplier.get() : 1F);
                EntityDimensions shaped = dimensions.fixed()
                    ? EntityDimensions.fixed(form.hitboxWidth.get(), height)
                    : EntityDimensions.scalable(form.hitboxWidth.get(), height);

                /* The camera takes the height of the eyes from the dimensions */
                info.setReturnValue(shaped.withEyeHeight(form.hitboxEyeHeight.get() * height));
            }
        }
    }
}
