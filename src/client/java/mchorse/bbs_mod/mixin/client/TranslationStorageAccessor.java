package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.resources.language.ClientLanguage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(ClientLanguage.class)
public interface TranslationStorageAccessor
{
    @Accessor("storage")
    Map<String, String> bbs$getTranslations();

    @Mutable
    @Accessor("storage")
    void bbs$setTranslations(Map<String, String> translations);
}
