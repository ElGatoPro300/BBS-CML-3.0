import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.capture.RopeCaptureWriter;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.modifiers.glint.GlintBlend;
import mchorse.bbs_mod.modifiers.glint.GlintStyle;
import mchorse.bbs_mod.modifiers.glint.GlintTable;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.rope.FishPhase;
import mchorse.bbs_mod.modifiers.rope.FishState;
import mchorse.bbs_mod.modifiers.rope.FishingHabitat;
import mchorse.bbs_mod.modifiers.rope.FishingLineModifier;
import mchorse.bbs_mod.modifiers.rope.FishingMotion;
import mchorse.bbs_mod.modifiers.rope.LeashModifier;
import mchorse.bbs_mod.modifiers.rope.RopeAnchor;
import mchorse.bbs_mod.modifiers.rope.RopeBlend;
import mchorse.bbs_mod.modifiers.rope.RopeCurve;
import mchorse.bbs_mod.modifiers.rope.RopeDestination;
import mchorse.bbs_mod.modifiers.rope.RopeGeometry;
import mchorse.bbs_mod.modifiers.rope.RopeModifier;
import mchorse.bbs_mod.modifiers.rope.RopeStyle;
import mchorse.bbs_mod.particles.emission.ParticleSeeds;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;
import java.util.Random;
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

        KeyframeChannel<Float> fish = new KeyframeChannel<>("particle_state", KeyframeFactories.FLOAT);

        fish.insert(0F, 1F);
        fish.insert(10F, 2F);
        fish.insert(30F, 3F);

        FishPhase approach = FishingMotion.phase(fish, FishState.APPROACHING, 15.5F);

        expect("a phase starts at its key and ends at the next state",
            approach.start() == 10F && near(approach.elapsed(), 5.5D) && near(approach.left(), 14.5D));
        expect("no end when no key follows", FishingMotion.phase(fish, FishState.BITE, 40F).left() == -1F);
        expect("the wake is as far as the ticks it has left", near(FishingMotion.distance(0F, approach), 14.5F * 0.1F));
        expect("unless a distance is asked for", FishingMotion.distance(3F, approach) == 3F);
        expect("the same approach comes the same way",
            FishingMotion.angle(7L, true, 0F, 9F, 12F) == FishingMotion.angle(7L, true, 0F, 9F, 12F));
        expect("a fixed direction without wiggle stays", FishingMotion.angle(7L, false, 90F, 0F, 12F) == 90F);
        expect("splashes grow as the wait ends",
            FishingMotion.splashChance(0.15F, new FishPhase(FishState.WAITING, 0F, 0F, 10F)) > FishingMotion.splashChance(0.15F, new FishPhase(FishState.WAITING, 0F, 0F, 100F)));
        expect("only a bite dips the bobber", FishingMotion.dip(1F, approach) == 0F);
        expect("which goes under at once",
            near(FishingMotion.dip(1F, new FishPhase(FishState.BITE, 0F, 1F, -1F)), 0.5D) && near(FishingMotion.dip(1F, new FishPhase(FishState.BITE, 0F, 2F, -1F)), 1D));
        FishingHabitat water = FishingHabitat.of(0F, "water");

        expect("only in the water", water.lets("minecraft:water", "minecraft:water") && !water.lets("minecraft:air", ""));
        expect("a waterlogged block is water", water.lets("minecraft:oak_slab", "minecraft:water"));
        expect("or dying in the listed ones",
            !FishingHabitat.of(1F, "minecraft:lava, air").lets("minecraft:air", "") && FishingHabitat.of(1F, "lava").lets("minecraft:air", ""));
        expect("an empty list is anywhere", FishingHabitat.of(0F, "").lets("minecraft:air", ""));

        expect("the state is a choice that holds from key to key", ModifierKeyframePaths.isHeldChoicePath("instances/a/expanded/particle_state"));

        capture();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("RopeCheck passed");
    }

    /** What a take writes for a lead: the modifier, found again, and the track that switches it. */
    private static void capture()
    {
        /* A form reads this setting, which no game has registered here */
        BBSSettings.recordingTransformOverlays = new ValueInt("recording_transform_overlays", 0);

        AnchorForm form = new AnchorForm();
        LeashModifier made = RopeCaptureWriter.addToReplay(form, "mob");
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");

        expect("a captured leash is found again", RopeCaptureWriter.findToReplay(form, "mob") == made);
        expect("and not for another replay", RopeCaptureWriter.findToReplay(form, "other") == null);
        expect("it uses the points of the game",
            RopeAnchor.at(made.originAnchor.get()) == RopeAnchor.VANILLA && RopeAnchor.at(made.destinationAnchor.get()) == RopeAnchor.VANILLA);

        LeashModifier knot = RopeCaptureWriter.addToPoint(form, 10.5D, 64D, -3.5D, 0F, 0.25F, 0.5F);

        expect("a knot is found by its point", RopeCaptureWriter.findToPoint(form, 10.5D, 64D, -3.5D) == knot);
        expect("another knot is another leash", RopeCaptureWriter.findToPoint(form, 12.5D, 64D, -3.5D) == null);
        expect("both leashes are on the form", form.modifiers.size() == 2);

        RopeCaptureWriter.turn(maps, made, 0F, false);
        RopeCaptureWriter.turn(maps, made, 20F, true);
        RopeCaptureWriter.turn(maps, made, 40F, false);

        FishingLineModifier line = RopeCaptureWriter.addLine(form);

        expect("the line of a take is found again", RopeCaptureWriter.findLine(form) == line);

        AnchorForm other = new AnchorForm();

        other.modifiers.addModifier(new FishingLineModifier());
        expect("one made by hand is not taken for it", RopeCaptureWriter.findLine(other) == null);

        for (int tick = 0; tick <= 4; tick++)
        {
            RopeCaptureWriter.key(maps, line, "particle_state", tick, tick < 3 ? 1F : 3F);
        }

        RopeCaptureWriter.thin(maps, line);

        KeyframeChannel<?> states = maps.get(ModifierKeyframePaths.path(line.instanceId.get(), "particle_state"));

        expect("thinned to the keys that tell something", states.getKeyframes().size() < 5);

        int splashes = 0;

        for (int tick = 0; tick < 400; tick++)
        {
            if (new Random(ParticleSeeds.scramble(123456789L ^ tick)).nextFloat() < 0.15F)
            {
                splashes += 1;
            }
        }

        expect("the splashes of a wait are spread over its ticks", splashes > 35 && splashes < 90);

        GlintTable glints = new GlintTable();

        glints.contribute(GlintStyle.DEFAULT, List.of(), true, false);
        glints.contribute(GlintStyle.DEFAULT, List.of("limb/head"), false, false);
        expect("a rope takes the glints of the whole form", glints.onRope(false).size() == 1);
        expect("a thread takes a default glint as light added", glints.onRope(true).layers().get(0).style().blend() == GlintBlend.SCREEN);

        expect("off before the lead", !on(maps, made, 10F));
        expect("on while it holds", on(maps, made, 20F) && on(maps, made, 39F));
        expect("off once it lets go", !on(maps, made, 41F));
    }

    private static boolean on(ModifierKeyframeMaps maps, LeashModifier leash, float tick)
    {
        return ModifierParamResolver.resolveBooleanHost(ModifierKeyframeContext.FILM_REPLAY, maps, leash.instanceId.get(), "enabled", tick, true);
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
