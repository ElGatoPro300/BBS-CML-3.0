package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.actions.EntityInteractionCapture;

import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(ArmorStandEntity.class)
public class ArmorStandEntityMixin
{
    @WrapMethod(method = "interactAt")
    private ActionResult bbs$recordPreciseInteraction(PlayerEntity player, Vec3d hit, Hand hand, Operation<ActionResult> original)
    {
        return EntityInteractionCapture.record(player, (Entity) (Object) this, hand, hit, () -> original.call(player, hit, hand));
    }
}
