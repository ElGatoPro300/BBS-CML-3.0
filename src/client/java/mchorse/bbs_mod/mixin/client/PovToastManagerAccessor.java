package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.toast.Toast;
import net.minecraft.client.toast.ToastManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Deque;
import java.util.List;

@Mixin(ToastManager.class)
public interface PovToastManagerAccessor
{
    @Accessor("visibleEntries")
    List<?> bbs$getPovToastEntries();

    @Accessor("toastQueue")
    Deque<Toast> bbs$getPovToastQueue();
}
