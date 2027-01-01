package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import net.minecraft.client.KeyMapping;

import com.mojang.blaze3d.platform.InputConstants;

/** The group the keys of the mod are shown in. */
public final class KeyCategories
{
    private static final KeyMapping.Category MAIN = KeyMapping.Category.register(Ids.of(BBSMod.MOD_ID, "main"));

    private KeyCategories()
    {}

    public static KeyMapping register(String id, InputConstants.Type type, int code)
    {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key." + BBSMod.MOD_ID + "." + id, type, code, MAIN));
    }
}
