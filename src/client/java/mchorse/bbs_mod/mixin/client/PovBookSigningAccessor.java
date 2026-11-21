package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screen.ingame.BookEditScreen;
import net.minecraft.client.gui.screen.ingame.BookSigningScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BookSigningScreen.class)
public interface PovBookSigningAccessor
{
    @Accessor("editScreen")
    BookEditScreen bbs$getPovEditor();

    @Accessor("bookTitleTextField")
    TextFieldWidget bbs$getPovTitleWidget();

    @Accessor("bylineText")
    Text bbs$getPovSignedBy();

    @Mutable
    @Accessor("bylineText")
    void bbs$setPovSignedBy(Text text);
}
