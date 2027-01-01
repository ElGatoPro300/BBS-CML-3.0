package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Deque;
import java.util.List;

@Mixin(ToastComponent.class)
public interface PovToastManagerAccessor
{
    @Accessor("visible")
    List<?> bbs$getPovToastEntries();

    @Accessor("queued")
    Deque<Toast> bbs$getPovToastQueue();
}
