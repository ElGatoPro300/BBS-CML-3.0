package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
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

    @Accessor("isSigning")
    boolean bbs$isPovSigning();

    @Accessor("isSigning")
    void bbs$setPovSigning(boolean signing);

    @Accessor("title")
    String bbs$getPovBookTitle();

    @Accessor("title")
    void bbs$setPovBookTitle(String title);

    @Accessor("frameTick")
    int bbs$getPovBookTicks();

    @Accessor("frameTick")
    void bbs$setPovBookTicks(int tick);

    @Accessor("ownerText")
    Component bbs$getPovSignedBy();

    @Mutable
    @Accessor("ownerText")
    void bbs$setPovSignedBy(Component text);

    @Accessor("pageEdit")
    TextFieldHelper bbs$getPovPageSelection();

    @Accessor("titleEdit")
    TextFieldHelper bbs$getPovTitleSelection();

    @Invoker("updateButtonVisibility")
    void bbs$updatePovBookButtons();

    @Invoker("clearDisplayCache")
    void bbs$invalidatePovBook();
}
