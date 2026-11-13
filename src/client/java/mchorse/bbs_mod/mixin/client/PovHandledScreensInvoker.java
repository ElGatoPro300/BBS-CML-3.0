package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ScreenHandlerType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(HandledScreens.class)
public interface PovHandledScreensInvoker
{
    @Invoker("getProvider")
    static <T extends ScreenHandler> HandledScreens.Provider<T, ?> bbs$getPovProvider(ScreenHandlerType<T> type)
    {
        throw new AssertionError();
    }
}
