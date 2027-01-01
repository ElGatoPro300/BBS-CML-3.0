package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.l10n.LanguageFallbacks;

import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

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
 * for BBS mod language resources when Minecraft constructs {@link ClientLanguage}.
 */
@Mixin(ClientLanguage.class)
public abstract class TranslationStorageMixin
{
    @Shadow
    private static void appendFrom(String langCode, List<Resource> resourceRefs, Map<String, String> translations)
    {}

    @Inject(method = "loadFrom(Lnet/minecraft/server/packs/resources/ResourceManager;Ljava/util/List;Z)Lnet/minecraft/client/resources/language/ClientLanguage;", at = @At("RETURN"))
    private static void onLoad(ResourceManager resourceManager, List<String> definitions, boolean rightToLeft, CallbackInfoReturnable<ClientLanguage> cir)
    {
        ClientLanguage storage = cir.getReturnValue();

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
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, String.format(Locale.ROOT, "lang/%s.json", lang));
                List<Resource> resources = resourceManager.getResourceStack(id);

                if (!resources.isEmpty())
                {
                    appendFrom(lang, resources, bbsResolved);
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
