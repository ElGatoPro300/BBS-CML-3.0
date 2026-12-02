package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.pbr.PbrFormat;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.option.MergedStringOption;
import net.irisshaders.iris.shaderpack.option.values.OptionValues;

import java.util.Locale;
import java.util.Optional;

/**
 * The format of the specular textures (the {@code _s}) the active shader pack reads: LabPBR or SEUS. A pack does not declare it in a way every pack shares, so it is asked
 * from what the pack exposes: the option of resource pack support of the Complementary family ({@code RP_MODE}: 2 is seuspbr, 3 is labPBR), and the name of the packs that are
 * SEUS themselves. A pack that is not recognized takes the format of the setting {@code framebuffer_pbr_format_fallback} (LabPBR by default, which the textures of the mod have always been
 * read as); no pack at all gives LabPBR.
 */
public final class PackPbrFormat
{
    private static final String RP_MODE = "RP_MODE";
    private static final String RP_MODE_SEUS = "2";

    private PackPbrFormat()
    {}

    /** @return the format the pack in use reads its specular textures in, LabPBR when it is not known */
    public static PbrFormat current()
    {
        try
        {
            Optional<ShaderPack> pack = Iris.getCurrentPack();

            if (pack.isEmpty())
            {
                return PbrFormat.LAB_PBR;
            }

            String mode = stringOption(pack.get(), RP_MODE);

            if (mode != null)
            {
                return RP_MODE_SEUS.equals(mode) ? PbrFormat.SEUS_PBR : PbrFormat.LAB_PBR;
            }

            String name = Iris.getCurrentPackName();

            if (name != null && name.toLowerCase(Locale.ROOT).contains("seus"))
            {
                return PbrFormat.SEUS_PBR;
            }

            /* Not recognized: the format the user chose for the packs the mod cannot tell */
            return BBSSettings.framebufferPbrFormatFallback != null && BBSSettings.framebufferPbrFormatFallback.get() == 1 ? PbrFormat.SEUS_PBR : PbrFormat.LAB_PBR;
        }
        catch (RuntimeException | LinkageError e)
        {
            return PbrFormat.LAB_PBR;
        }
    }

    /** @return the value of an option of the pack with the choices of the user applied, or {@code null} when the pack has no such option */
    private static String stringOption(ShaderPack pack, String name)
    {
        OptionValues values = pack.getShaderPackOptions().getOptionValues();
        Optional<String> chosen = values.getStringValue(name);

        if (chosen.isPresent())
        {
            return chosen.get();
        }

        MergedStringOption option = values.getOptionSet().getStringOptions().get(name);

        return option == null ? null : option.getOption().getDefaultValue();
    }
}
