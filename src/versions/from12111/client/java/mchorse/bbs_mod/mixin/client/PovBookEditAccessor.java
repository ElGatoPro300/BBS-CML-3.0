package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookSignScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

@Mixin(BookEditScreen.class)
public interface PovBookEditAccessor
{
    @Accessor("pages")
    List<String> bbs$getPovBookPages();

    @Accessor("currentPage")
    int bbs$getPovBookPage();

    @Accessor("currentPage")
    void bbs$setPovBookPage(int index);

    @Accessor("signScreen")
    BookSignScreen bbs$getPovSigningScreen();

    @Accessor("page")
    MultiLineEditBox bbs$getPovPageWidget();

    @Invoker("updatePageContent")
    void bbs$updatePovPage();
}
