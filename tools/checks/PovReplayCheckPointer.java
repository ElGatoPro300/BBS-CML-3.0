import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.pov.PovCursorMetrics;
import mchorse.bbs_mod.film.replays.pov.PovRecording;
import mchorse.bbs_mod.film.replays.pov.ReplayPov;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.joml.Vector4f;

/** Typed authored pointer state and pure crop/size invariants. */
public final class PovReplayCheckPointer
{
    public static void verify()
    {
        Vector4f crop = new Vector4f(2F, 3F, 4F, 1F);
        PovCursorMetrics size = PovCursorMetrics.sample(16, 16, crop, 2F);
        require(size.width() == 20F && size.height() == 24F && size.u() == 0.125F && size.v() == 0.1875F
            && size.uw() == 0.625F && size.vh() == 0.75F && crop.equals(new Vector4f(2F, 3F, 4F, 1F)),
            "Pointer crop did not preserve pixel margins, aspect or source values");
        PovCursorMetrics bounded = PovCursorMetrics.sample(8192, 4096, new Vector4f(0F), 10F);
        require(bounded.width() <= 1024F && bounded.width() == bounded.height() * 2F, "Pointer allocation bounds changed aspect");
        PovCursorMetrics invalid = PovCursorMetrics.sample(0, 0, new Vector4f(Float.NaN, 100F, -10F, Float.POSITIVE_INFINITY), Float.NaN);
        require(Float.isFinite(invalid.width()) && invalid.width() > 0F && invalid.height() > 0F, "Invalid pointer input produced an empty/non-finite target");
        Replay source = new Replay("pointer");
        require(KeyframeFactories.CURSOR_CROP.createEmpty().equals(new Vector4f(0F)), "Empty crop must preserve every edge");
        source.pov.hud.cursorTexture.insert(8F, Link.bbs("pointer_fixture"));
        source.pov.hud.cursorCrop.insert(8F, crop);
        source.pov.hud.cursorScale.insert(8F, 2F);
        source.pov.hud.cursorSurface.uniform.anchorY.set(0.7D);
        Replay copy = new Replay("copy");
        copy.fromData(source.toData());
        require(copy.pov.hud.cursorCrop.getFactory() == KeyframeFactories.CURSOR_CROP
            && copy.pov.hud.cursorTexture.interpolate(8F).equals(Link.bbs("pointer_fixture"))
            && copy.pov.hud.cursorSurface.uniform.anchorY.get() == 0.7D, "Typed pointer state or authored anchor did not survive save/load");
        copy.pov.hud.cursorCrop.get(0).getValue().x = 7F;
        require(source.pov.hud.cursorCrop.interpolate(8F).x == 2F, "Copied pointer crop aliases its source");
        PovRecording.merge(copy.pov, new ReplayPov("pov"), 0F, 20F);
        require(copy.pov.hud.cursorScale.interpolate(8F) == 2F && copy.pov.hud.cursorCrop.interpolate(8F).x == 7F,
            "An empty take replaced authored pointer presentation");
        copy.pov.shift(10F);
        require(copy.pov.hud.cursorTexture.get(0).getTick() == 18F && copy.pov.hud.cursorCrop.get(0).getTick() == 18F
            && copy.pov.hud.cursorScale.get(0).getTick() == 18F && source.pov.hud.cursorCrop.get(0).getTick() == 8F,
            "Pointer shift skipped or shifted a channel twice");
        require(new ReplayPov("defaults").hud.cursorSurface.uniform.anchorY.get() == 0D, "New cursor hotspot is not top-left anchored");
        System.out.println("PASS: native pointer crop bounds, typed save/load, independent copies, shifts and authored take preservation");
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
