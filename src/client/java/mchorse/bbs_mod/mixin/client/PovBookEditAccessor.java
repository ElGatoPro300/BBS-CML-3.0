package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.BookEditScreen;
import net.minecraft.client.gui.screen.ingame.BookSigningScreen;
import net.minecraft.client.gui.widget.EditBoxWidget;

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

    @Accessor("signingScreen")
    BookSigningScreen bbs$getPovSigningScreen();

    @Accessor("editBox")
    EditBoxWidget bbs$getPovPageWidget();

    @Invoker("updatePage")
    void bbs$updatePovPage();
}
