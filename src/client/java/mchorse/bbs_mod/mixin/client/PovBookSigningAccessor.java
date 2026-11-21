package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookSignScreen;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(BookSignScreen.class)
public interface PovBookSigningAccessor
{
    @Accessor("bookEditScreen")
    BookEditScreen bbs$getPovEditor();

    @Accessor("titleBox")
    EditBox bbs$getPovTitleWidget();

    @Accessor("ownerText")
    Component bbs$getPovSignedBy();

    @Mutable
    @Accessor("ownerText")
    void bbs$setPovSignedBy(Component text);
}
