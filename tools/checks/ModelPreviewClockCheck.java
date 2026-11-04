import mchorse.bbs_mod.cubic.MolangHelper;
import mchorse.bbs_mod.cubic.animation.ActionConfig;
import mchorse.bbs_mod.cubic.animation.ActionPlayback;
import mchorse.bbs_mod.cubic.data.animation.Animation;
import mchorse.bbs_mod.cubic.data.animation.AnimationPart;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.math.Constant;
import mchorse.bbs_mod.math.molang.MolangParser;
import mchorse.bbs_mod.math.molang.expressions.MolangValue;
import mchorse.bbs_mod.utils.PreviewTickClock;

/** Samples actual bone poses at render frequency without a world, window or OpenGL context. */
public class ModelPreviewClockCheck
{
    public static void main(String[] args)
    {
        for (int fps : new int[] {30, 60, 144, 240})
        {
            for (float speed : new float[] {0.5F, 1F, 2F})
            {
                checkRate(fps, speed);
            }
        }
        checkResume();
        System.out.println("PASS: continuous bone poses at 30/60/144/240 FPS; unchanged duration at speeds 0.5/1/2; hidden-preview resume");
    }

    private static void checkRate(int fps, float speed)
    {
        MolangParser parser = new MolangParser();
        MolangHelper.registerVars(parser);
        Model model = new Model(parser);
        ModelGroup bone = new ModelGroup("bone");
        model.topGroups.add(bone);
        model.initialize();
        Animation animation = new Animation("linear", parser);
        animation.setLength(10D);
        AnimationPart part = new AnimationPart(parser);
        part.x.insert(0F, new MolangValue(parser, new Constant(0D)));
        part.x.insert(200F, new MolangValue(parser, new Constant(200D)));
        animation.parts.put("bone", part);
        ActionConfig config = new ActionConfig("linear");
        config.speed = speed;
        ActionPlayback playback = new ActionPlayback(animation, config, true);
        PreviewTickClock clock = new PreviewTickClock();
        long start = 1_000_000_000L;
        clock.advance(start);
        float previous = 0F;
        int updates = 0;
        for (int frame = 1; frame <= fps * 2; frame++)
        {
            long elapsed = Math.round(frame * 1_000_000_000D / fps);
            int ticks = clock.advance(start + elapsed);
            for (int tick = 0; tick < ticks; tick++)
            {
                playback.update();
                updates++;
            }
            float transition = clock.getTransition();
            require(transition >= 0F && transition < 1F, "Partial tick escaped its range");
            model.resetPose();
            playback.apply(null, model, transition, 1F, false);
            float expected = (float) (elapsed / 50_000_000D) * speed;
            float actual = bone.current.translate.x;
            require(Math.abs(actual - expected) < 0.0001F, "Playback duration drifted at " + fps + " FPS");
            require(actual > previous, "The pose froze between render frames at " + fps + " FPS");
            require(actual - previous <= 20F * speed / fps + 0.0001F, "Pose jumped by a whole tick");
            previous = actual;
        }
        require(updates == 40, "Changing FPS changed the simulation rate");
    }

    private static void checkResume()
    {
        PreviewTickClock clock = new PreviewTickClock();
        clock.advance(0L);
        require(clock.advance(25_000_000L) == 0, "Sub-tick frame advanced the simulation");
        require(clock.getTransition() == 0.5F, "Sub-tick frame was quantized");
        require(clock.advance(3_000_000_000L) == 0, "Returning to a hidden tab fast-forwarded playback");
        require(clock.getTransition() == 0F, "Hidden tab retained an unrelated interpolation phase");
        require(clock.advance(3_025_000_000L) == 0 && clock.getTransition() == 0.5F,
            "Playback did not resume smoothly");
        clock.reset();
        require(clock.advance(10_000_000_000L) == 0 && clock.getTransition() == 0F,
            "Switching models retained the previous clock");
    }

    private static void require(boolean condition, String message)
    {
        if (!condition)
        {
            throw new AssertionError(message);
        }
    }
}
