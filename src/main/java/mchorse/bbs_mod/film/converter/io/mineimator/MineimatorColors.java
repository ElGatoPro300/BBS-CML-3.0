package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorRecording;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorGlowModifier;
import mchorse.bbs_mod.modifiers.color.ColorGradeModifier;
import mchorse.bbs_mod.modifiers.color.ColorPaintModifier;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorTintModifier;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** What an object of a project does to its colors besides multiplying them, as modifiers of its form. */
final class MineimatorColors
{
    /** The radius, in pixels of a picture 1080 high, of a glow whose radius is 1 in the project. */
    private static final double GLOW = 17D;
    private static final double MAX_GLOW = 128D;
    private static final double COLOR = 0.006D;

    private final List<Effect> effects = new ArrayList<>();

    MineimatorColors(MineimatorNode node, MineimatorProject project)
    {
        /* In the order Mine-imator does them */
        ColorTintModifier added = new ColorTintModifier();

        added.mode.set(ColorPassPlan.TintMode.ADD.id);
        this.add(node, added, node::getAdded, new double[] {0D, 0D, 0D}, COLOR, "color_r", "color_g", "color_b");
        this.add(node, new ColorGradeModifier(), node::getShift, new double[] {0D, 1D, 0D, 1D}, COLOR, "brightness", "contrast", "hue", "saturation");
        this.add(node, new ColorPaintModifier(), node::getMix, new double[] {Double.NaN, Double.NaN, Double.NaN, 0D}, COLOR, "color_r", "color_g", "color_b", "intensity");
        this.add(node, new ColorGlowModifier(), () -> new double[] {node.getEmission()}, new double[] {0D}, COLOR, "intensity");

        boolean shines = MineimatorProjectReader.flag(project.render(), "render_glow", true);
        boolean haloOnly = MineimatorProjectReader.flag(node.timeline.data(), "only_render_glow", false);

        /* An object that is only its glow is not seen either when the project has none */
        if (MineimatorProjectReader.flag(node.timeline.data(), "glow", false) && (shines || haloOnly))
        {
            this.addGlow(node, project.render(), shines, haloOnly);
        }
    }

    private void addGlow(MineimatorNode node, JsonObject render, boolean shines, boolean haloOnly)
    {
        ColorGlowModifier glow = new ColorGlowModifier();
        double radius = MineimatorProjectReader.number(render, "render_glow_radius", 1D);
        double strength = shines ? MineimatorProjectReader.number(render, "render_glow_intensity", 1D) : 0D;

        if (MineimatorProjectReader.flag(render, "render_glow_falloff", false))
        {
            /* There it is a second glow, wider: one between the two */
            radius *= (1D + MineimatorProjectReader.number(render, "render_glow_falloff_radius", 2D)) / 2D;
        }

        glow.radius.set((float) Math.min(MAX_GLOW, radius * GLOW));
        glow.colorMix.set(MineimatorProjectReader.flag(node.timeline.data(), "glow_texture", true) ? 0F : 1F);
        glow.haloOnly.set(haloOnly);
        /* A black glow is none, but it still hides an object that is only its glow */
        this.add(node, glow, () -> node.getGlow(strength), new double[] {0D, 0D, 0D, Double.NaN}, COLOR, "color_r", "color_g", "color_b", "intensity");
        this.effects.get(this.effects.size() - 1).used = haloOnly;
    }

    /** @param neutral the numbers that do nothing, or {@code NaN} for the ones that do not matter */
    private void add(MineimatorNode node, Modifier modifier, Supplier<double[]> source, double[] neutral, double tolerance, String... params)
    {
        List<MineimatorRecording> recordings = new ArrayList<>();

        for (String param : params)
        {
            recordings.add(MineimatorRecording.ofNumber(node, param.equals("hue") ? 1D : tolerance));
        }

        this.effects.add(new Effect(modifier, source, neutral, params, recordings));
    }

    void record()
    {
        this.effects.forEach(Effect::record);
    }

    /** Gives the form the ones that do something at some frame. */
    void write(Replay replay, Form form, MineimatorProject project)
    {
        for (Effect effect : this.effects)
        {
            if (effect.used)
            {
                /* What hangs from it already takes its colors in the scene */
                effect.modifier.targetFilter.includeBodyParts.set(false);
                form.modifiers.addModifier(effect.modifier);
                effect.write(replay, project);
            }
        }
    }

    private static final class Effect
    {
        private final Modifier modifier;
        private final Supplier<double[]> source;
        private final double[] neutral;
        private final String[] params;
        private final List<MineimatorRecording> recordings;
        private boolean used;

        private Effect(Modifier modifier, Supplier<double[]> source, double[] neutral, String[] params, List<MineimatorRecording> recordings)
        {
            this.modifier = modifier;
            this.source = source;
            this.neutral = neutral;
            this.params = params;
            this.recordings = recordings;
        }

        private void record()
        {
            double[] values = this.source.get();

            for (int i = 0; i < values.length; i++)
            {
                /* Nothing is away from NaN */
                this.used |= Math.abs(values[i] - this.neutral[i]) > 0.0001D;
                this.recordings.get(i).add(values[i]);
            }
        }

        @SuppressWarnings("unchecked")
        private void write(Replay replay, MineimatorProject project)
        {
            for (int i = 0; i < this.params.length; i++)
            {
                List<MineimatorRecording.Key> keys = this.recordings.get(i).getKeys();

                ((ValueFloat) this.modifier.get(this.params[i])).set((float) keys.get(0).value()[0]);

                if (keys.size() > 1)
                {
                    String path = ModifierKeyframePaths.path(this.modifier.instanceId.get(), this.params[i]);
                    KeyframeChannel<Float> channel = (KeyframeChannel<Float>) replay.modifierKeyframes.getOrCreate(path, KeyframeFactories.FLOAT);

                    MineimatorTracks.write(channel, project, keys, (value) -> (float) value[0]);
                }
            }
        }
    }
}
