package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.BookScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BookScreen.class)
public interface PovBookScreenAccessor
{
    @Accessor("contents")
    BookScreen.Contents bbs$getPovBookContents();

    @Accessor("pageIndex")
    int bbs$getPovBookPage();
}
