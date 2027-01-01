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
    @WrapMethod(method = "interact(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/InteractionResult;")
    private InteractionResult bbs$recordPreciseInteraction(Player player, InteractionHand hand, Vec3 hit, Operation<InteractionResult> original)
    {
        return EntityInteractionCapture.record(player, (Entity) (Object) this, hand, hit, () -> original.call(player, hand, hit));
    }
}
