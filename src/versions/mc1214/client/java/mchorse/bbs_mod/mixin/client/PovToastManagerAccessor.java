package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Deque;
import java.util.List;

@Mixin(ToastManager.class)
public interface PovToastManagerAccessor
{
    @Accessor("visibleToasts")
    List<?> bbs$getPovToastEntries();

    @Accessor("queued")
    Deque<Toast> bbs$getPovToastQueue();
}
