package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.actions.EntityInteractionCapture;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(ArmorStand.class)
public class ArmorStandEntityMixin
{
    @WrapMethod(method = "interactAt")
    private InteractionResult bbs$recordPreciseInteraction(Player player, Vec3 hit, InteractionHand hand, Operation<InteractionResult> original)
    {
        return EntityInteractionCapture.record(player, (Entity) (Object) this, hand, hit, () -> original.call(player, hit, hand));
    }
}
