package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChatScreen.class)
public interface PovChatInputAccessor
{
    @Accessor("input")
    EditBox bbs$getPovChatInput();

    @Accessor("commandSuggestions")
    CommandSuggestions bbs$getPovChatSuggestor();
}
