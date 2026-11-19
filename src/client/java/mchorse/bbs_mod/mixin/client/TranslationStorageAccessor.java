package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.resource.language.TranslationStorage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(TranslationStorage.class)
public interface TranslationStorageAccessor
{
    @Accessor("translations")
    Map<String, String> bbs$getTranslations();

    @Mutable
    @Accessor("translations")
    void bbs$setTranslations(Map<String, String> translations);
}
