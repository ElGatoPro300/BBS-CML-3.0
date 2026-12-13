package mchorse.bbs_mod.mixin.client.lambdynlights;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import dev.lambdaurora.spruceui.background.Background;
import dev.lambdaurora.spruceui.background.SimpleColorBackground;

/**
 * The settings screen of LambDynLights picks a random pride flag as its background, and that needs PrideLib,
 * which the dev client does not have: opening the screen crashed it. Without PrideLib a plain color is used.
 */
@Pseudo
@Mixin(targets = "dev.lambdaurora.lambdynlights.gui.SettingsScreen")
public class LambDynLightsSettingsScreenMixin
{
    @Redirect(
        method = "init",
        at = @At(
            value = "INVOKE",
            target = "Ldev/lambdaurora/lambdynlights/gui/RandomPrideFlagBackground;random()Ldev/lambdaurora/spruceui/background/Background;",
            remap = false
        ),
        require = 0
    )
    private Background bbs$overridePrideFlagBackground()
    {
        try
        {
            Class.forName("io.github.queerbric.pride.PrideFlagShapes");

            return (Background) Class.forName("dev.lambdaurora.lambdynlights.gui.RandomPrideFlagBackground")
                .getMethod("random")
                .invoke(null);
        }
        catch (Throwable ignored)
        {
            /* PrideLib is missing: fall back to a plain background */
        }

        return new SimpleColorBackground(0x40000000);
    }
}
