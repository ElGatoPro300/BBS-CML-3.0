package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.TadpoleEntity;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

/** The frog that a tadpole becomes is not a birth for the capture: vanilla does not convert it with MobEntity#convertTo. */
@Mixin(TadpoleEntity.class)
public class TadpoleEntityMixin
{
    /** With its descriptor: in NeoForge (Sinytra Connector) another method of the tadpole, with an argument, has the same name. */
    @WrapMethod(method = "growUp()V")
    private void bbs$growUp(Operation<Void> original)
    {
        BBSMod.getActions().transformMob((Entity) (Object) this, () -> original.call());
    }
}
