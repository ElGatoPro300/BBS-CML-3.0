package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.toasts.Toast;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.client.gui.components.toasts.ToastComponent$ToastInstance")
public interface PovToastEntryAccessor
{
    @Accessor("toast")
    Toast bbs$getPovToast();
}
