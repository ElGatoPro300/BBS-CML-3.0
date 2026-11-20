package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.toasts.Toast;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.toast.ToastManager$Entry")
public interface PovToastEntryAccessor
{
    @Accessor("instance")
    Toast bbs$getPovToast();
}
