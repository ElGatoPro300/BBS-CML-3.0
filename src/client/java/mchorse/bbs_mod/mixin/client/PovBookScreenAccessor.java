package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screens.inventory.BookViewScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BookViewScreen.class)
public interface PovBookScreenAccessor
{
    @Accessor("bookAccess")
    BookViewScreen.BookAccess bbs$getPovBookContents();

    @Accessor("currentPage")
    int bbs$getPovBookPage();
}
