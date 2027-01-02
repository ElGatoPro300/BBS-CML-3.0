package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.ui.utils.keys.SdlInput;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import net.minecraft.client.KeyMapping;

import com.mojang.blaze3d.platform.InputConstants;

/** The group the keys of the mod are shown in. */
public final class KeyCategories
{
    private static final KeyMapping.Category MAIN = KeyMapping.Category.register(Ids.of(BBSMod.MOD_ID, "main"));

    private KeyCategories()
    {}

    /** @param code one of {@link mchorse.bbs_mod.ui.utils.keys.InputCodes} */
    public static KeyMapping register(String id, InputConstants.Type type, int code)
    {
        int sdl = type == InputConstants.Type.MOUSE ? SdlInput.toSdlButton(code) : SdlInput.toScancode(code);

        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key." + BBSMod.MOD_ID + "." + id, type, sdl, MAIN));
    }
}
