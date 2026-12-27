package mchorse.bbs_mod.utils.iris;

import net.irisshaders.iris.pipeline.transform.PatchShaderType;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * One line in the log for every program of a shader pack that BBS patched, saying which patches landed in it (found by the uniforms they declare). It is how a pack is checked against the
 * patches of the mod: the same line, program by program, for two packs shows what one has that the other does not (see docs/architecture/shader-pack-patches.md). Programs that no patch
 * touched are not reported; a patch that did not land does not appear in its line.
 */
public final class PackPatchReport
{
    private static final Logger LOGGER = LoggerFactory.getLogger("BBS/PackPatch");

    /** The patch that declares each marker. */
    private static final String[][] MARKERS = {
        {"bbsEmission", "emission boost"},
        {"bbsSurfaceMode", "color effects (surfaces)"},
        {"bbsPaintTint", "color effects (paint)"},
        {"bbsFxLate", "color effects (late order)"},
        {"bbsUseMask", "body mask"},
        {"bbsMaterialActive", "material intensities"},
        {"bbsCelestialYaw", "celestial rotation"},
        {"bbsHoles", "holes of a structure"},
        {"bbsMaskOn", "glint mask"},
        {"bbsFormOn", "glint form mapping"}
    };

    private PackPatchReport()
    {}

    /**
     * @param before the sources as Iris handed them over
     * @param after  the sources after the patches of the mod
     */
    public static void report(String program, Map<PatchShaderType, String> before, Map<PatchShaderType, String> after)
    {
        if (program == null || after == null || after == before)
        {
            return;
        }

        List<String> landed = new ArrayList<>();

        for (String[] marker : MARKERS)
        {
            if (contains(after, marker[0]) && !contains(before, marker[0]))
            {
                landed.add(marker[1]);
            }
        }

        if (!landed.isEmpty())
        {
            LOGGER.info("{}: {}", program, String.join(", ", landed));
        }
    }

    private static boolean contains(Map<PatchShaderType, String> sources, String marker)
    {
        if (sources == null)
        {
            return false;
        }

        for (String source : sources.values())
        {
            if (source != null && source.contains(marker))
            {
                return true;
            }
        }

        return false;
    }
}
