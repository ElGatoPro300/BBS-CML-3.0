import mchorse.bbs_mod.modifiers.rope.LeashModifier;
import mchorse.bbs_mod.modifiers.rope.RopeBlend;
import mchorse.bbs_mod.modifiers.rope.RopeCurve;
import mchorse.bbs_mod.modifiers.rope.RopeDestination;
import mchorse.bbs_mod.modifiers.rope.RopeGeometry;
import mchorse.bbs_mod.modifiers.rope.RopeModifier;
import mchorse.bbs_mod.modifiers.rope.RopeStyle;

import java.util.function.Function;

/** Checks the curves of the ropes against the formulas of the game, and the data of a new leash. */
public final class RopeCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        double[] up = RopeGeometry.points(RopeCurve.LEASH, 4D, 2D, 8D, 4, 0D);

        expect("a point per segment and one more", up.length == 15);
        expect("starts at the destination", up[0] == 0D && up[1] == 0D && up[2] == 0D);
        expect("ends at the holder", near(up[12], 4D) && near(up[13], 2D) && near(up[14], 8D));
        expect("the lead going up is f squared", near(up[7], 2D * 0.25D));

        double[] down = RopeGeometry.points(RopeCurve.LEASH, 4D, -2D, 0D, 4, 0D);

        expect("the lead going down mirrors the curve", near(down[7], -2D + 2D * 0.25D) && near(down[13], -2D));

        double[] level = RopeGeometry.points(RopeCurve.LEASH, 4D, 0D, 0D, 4, 0D);

        expect("a level lead is straight", near(level[4], 0D) && near(level[7], 0D) && near(level[10], 0D));

        double[] line = RopeGeometry.points(RopeCurve.FISHING, 0D, 2D, 0D, 4, 0D);

        expect("the fishing curve", near(line[7], 2D * (0.25D + 0.5D) * 0.5D) && near(line[13], 2D));

        double[] straight = RopeGeometry.points(RopeCurve.STRAIGHT, 0D, 2D, 0D, 4, 0D);

        expect("straight is linear", near(straight[7], 1D));

        double[] sag = RopeGeometry.points(RopeCurve.STRAIGHT, 4D, 0D, 0D, 4, 0.5D);

        expect("the extra sag hangs the middle by its amount", near(sag[7], -0.5D));
        expect("and not the ends", near(sag[1], 0D) && near(sag[13], 0D));

        expect("the lead has the segments of the game", RopeGeometry.segments(RopeCurve.LEASH, RopeStyle.RIBBON, 0, 0F) == 24);
        expect("so does the fishing line", RopeGeometry.segments(RopeCurve.FISHING, RopeStyle.THREAD, 0, 0F) == 16);
        expect("asked segments win", RopeGeometry.segments(RopeCurve.LEASH, RopeStyle.RIBBON, 40, 0F) == 40);
        expect("a straight thread is one piece", RopeGeometry.segments(RopeCurve.STRAIGHT, RopeStyle.THREAD, 40, 0F) == 1);
        expect("a straight ribbon keeps its stripes", RopeGeometry.segments(RopeCurve.STRAIGHT, RopeStyle.RIBBON, 0, 0F) == 24);
        expect("a sagging straight thread is curved", RopeGeometry.segments(RopeCurve.STRAIGHT, RopeStyle.THREAD, 0, 1F) == 24);

        LeashModifier leash = new LeashModifier();

        expect("a leash starts in layer 1", leash.renderLayers.included.get().equals(RopeModifier.DEFAULT_LAYERS));
        expect("the default layers are not stored", !leash.toData().asMap().has("render_layers"));

        LeashModifier copy = new LeashModifier();

        leash.destinationReplay.set("abc");
        copy.fromData(leash.toData());

        expect("the data comes back", copy.destinationReplay.get().equals("abc") && copy.renderLayers.included.get().equals(RopeModifier.DEFAULT_LAYERS));

        Function<Float, RopeDestination> mode = (tick) -> tick >= 10F ? RopeDestination.POINT : RopeDestination.ENTITY;

        expect("no blend without a change", RopeBlend.progress(mode, 8F, 4F) == 1F);
        expect("the blend starts at the change", RopeBlend.progress(mode, 10F, 4F) == 0F);
        expect("and goes with the ticks", near(RopeBlend.progress(mode, 12F, 4F), 0.5D));
        expect("until it is done", RopeBlend.progress(mode, 20F, 4F) == 1F);
        expect("no blend when it takes no time", RopeBlend.progress(mode, 10F, 0F) == 1F);

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("RopeCheck passed");
    }

    private static boolean near(double a, double b)
    {
        return Math.abs(a - b) < 1.0E-9D;
    }

    private static void expect(String name, boolean condition)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAILED: " + name);
        }
    }
}
