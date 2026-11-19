package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.l10n.LanguageFallbacks;

import net.minecraft.client.resource.language.TranslationStorage;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.google.common.collect.ImmutableMap;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Applies regional language fallbacks (such as {@code es_mx -> es_es}) exclusively
 * for BBS mod language resources when Minecraft constructs {@link TranslationStorage}.
 */
@Mixin(TranslationStorage.class)
public abstract class TranslationStorageMixin
{
    @Shadow
    private static void load(String langCode, List<Resource> resourceRefs, Map<String, String> translations)
    {}

    @Inject(method = "load(Lnet/minecraft/resource/ResourceManager;Ljava/util/List;Z)Lnet/minecraft/client/resource/language/TranslationStorage;", at = @At("RETURN"))
    private static void onLoad(ResourceManager resourceManager, List<String> definitions, boolean rightToLeft, CallbackInfoReturnable<TranslationStorage> cir)
    {
        TranslationStorage storage = cir.getReturnValue();

        if (storage == null || definitions == null || definitions.isEmpty())
        {
            return;
        }

        Map<String, String> bbsResolved = new HashMap<>();

        for (String code : definitions)
        {
            List<String> chain = LanguageFallbacks.resolveChain(code);

            if (chain.size() <= 1)
            {
                continue;
            }

            for (String lang : chain)
            {
                Identifier id = new Identifier(BBSMod.MOD_ID, String.format(Locale.ROOT, "lang/%s.json", lang));
                List<Resource> resources = resourceManager.getAllResources(id);

                if (!resources.isEmpty())
                {
                    load(lang, resources, bbsResolved);
                }
            }
        }

        if (bbsResolved.isEmpty())
        {
            return;
        }

        TranslationStorageAccessor accessor = (TranslationStorageAccessor) (Object) storage;
        Map<String, String> updated = new HashMap<>(accessor.bbs$getTranslations());

        updated.putAll(bbsResolved);
        accessor.bbs$setTranslations(ImmutableMap.copyOf(updated));
    }
}
