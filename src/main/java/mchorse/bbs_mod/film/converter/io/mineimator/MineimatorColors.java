package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorNode;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProjectReader;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorSkeleton;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorGlowModifier;
import mchorse.bbs_mod.modifiers.color.ColorGradeModifier;
import mchorse.bbs_mod.modifiers.color.ColorPaintModifier;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorTintModifier;
import mchorse.bbs_mod.modifiers.material.MaterialModifier;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierScope;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** What an object of a project does to its colors besides multiplying them, and its surface, as modifiers of its form. */
final class MineimatorColors
{
    /** The radius, in pixels of a picture 1080 high, of a glow whose radius is 1 in the project. */
    private static final double GLOW = 17D;
    private static final double MAX_GLOW = 128D;

    /** Where the color of the object is among its effects. The ones up to where it shines change it. */
    private static final int TINT = 0;
    private static final int SHINE = 4;

    private final MineimatorProject project;
    private final MineimatorAssets assets;
    /** The material of the template, for when no keyframe says one. */
    private final String material;
    /** The object, or each part of it: the parts of a model take from it, but they can have more. */
    private final List<Subject> subjects = new ArrayList<>();

    /** @param skeleton the bones of a model, or {@code null} */
    MineimatorColors(MineimatorNode node, MineimatorProject project, MineimatorAssets assets, MineimatorSkeleton skeleton, String material)
    {
        this.project = project;
        this.assets = assets;
        this.material = material;

        if (skeleton != null)
        {
            for (MineimatorSkeleton.Bone bone : skeleton.getBones())
            {
                if (bone.node != null)
                {
                    this.subjects.add(this.createSubject(bone.node, skeleton.getStand() == null ? bone.name : skeleton.getStand().drawn().getOrDefault(bone.name, bone.name)));
                }
            }
        }

        if (this.subjects.isEmpty())
        {
            this.subjects.add(this.createSubject(node, null));
        }
    }

    private Subject createSubject(MineimatorNode node, String bone)
    {
        List<MineimatorEffect> effects = new ArrayList<>();
        ColorTintModifier added = new ColorTintModifier();

        /* In the order Mine-imator does them. The colors of a form come after its modifiers, so what they multiply is one more of them */
        effects.add(new MineimatorEffect(node, new ColorTintModifier(), () -> Arrays.copyOf(node.getTint(), 3), new double[] {1D, 1D, 1D}, "color_r", "color_g", "color_b"));
        added.mode.set(ColorPassPlan.TintMode.ADD.id);
        effects.add(new MineimatorEffect(node, added, node::getAdded, new double[] {0D, 0D, 0D}, "color_r", "color_g", "color_b"));
        effects.add(new MineimatorEffect(node, new ColorGradeModifier(), node::getShift, new double[] {0D, 1D, 0D, 1D}, "brightness", "contrast", "hue", "saturation"));
        effects.add(new MineimatorEffect(node, new ColorPaintModifier(), node::getMix, new double[] {Double.NaN, Double.NaN, Double.NaN, 0D}, "color_r", "color_g", "color_b", "intensity"));
        /* Drawn over all the others, so it is only for what has none of them */
        effects.add(new MineimatorEffect(node, new ColorGlowModifier(), () -> new double[] {this.hasMaterial(node) ? 0D : node.getEmission()}, new double[] {0D}, "intensity"));
        effects.add(new MineimatorEffect(node, new MaterialModifier(), () -> this.getSurface(node), new double[] {0D, 0D, 0D, 0D}, "smoothness", "metallic", "sss", "emission"));
        effects.add(MineimatorGlints.create(node, this.project, this.assets));
        effects.add(this.createGlow(node));

        return new Subject(node, bone, effects);
    }

    private double[] getSurface(MineimatorNode node)
    {
        double[] surface = node.getSurface();

        /* A picture says all of it but how much light goes through */
        return this.hasMaterial(node) ? new double[] {0D, 0D, surface[2], 0D} : surface;
    }

    private boolean hasMaterial(MineimatorNode node)
    {
        return !node.getPictures().complete(this.material, "").material().isEmpty();
    }

    private MineimatorEffect createGlow(MineimatorNode node)
    {
        JsonObject render = this.project.render();
        ColorGlowModifier glow = new ColorGlowModifier();
        boolean shines = MineimatorProjectReader.flag(render, "render_glow", true);
        boolean haloOnly = MineimatorProjectReader.flag(node.timeline.data(), "only_render_glow", false);
        /* An object that is only its glow is not seen either when the project has none */
        boolean glows = MineimatorProjectReader.flag(node.timeline.data(), "glow", false) && (shines || haloOnly);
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
        return new MineimatorEffect(node, glow, () -> glows ? node.getGlow(strength) : new double[4], new double[] {0D, 0D, 0D, Double.NaN}, "color_r", "color_g", "color_b", "intensity").use(glows && haloOnly);
    }

    void record()
    {
        this.subjects.forEach(Subject::record);
    }

    /** Whether the modifiers have the color of the object too, for what they do to come after it. */
    boolean isPainted()
    {
        return this.subjects.stream().anyMatch((subject) -> subject.shown && subject.effects.stream().limit(SHINE).skip(TINT + 1).anyMatch(MineimatorEffect::isUsed));
    }

    /** Whether the object is smooth, a metal or lets light through at some frame. */
    boolean hasSurface()
    {
        return this.subjects.stream().anyMatch((subject) -> subject.surface);
    }

    /** Gives the form the ones that do something at some frame. */
    void write(Replay replay, Form form)
    {
        List<Subject> shown = this.subjects.stream().filter((subject) -> subject.shown).toList();

        boolean painted = this.isPainted();

        for (int i = 0; !shown.isEmpty() && i < shown.get(0).effects.size(); i++)
        {
            if (i == (painted ? SHINE : TINT))
            {
                continue;
            }

            List<Subject> left = new ArrayList<>(shown);

            while (!left.isEmpty())
            {
                MineimatorEffect effect = left.get(0).effects.get(i);
                Set<String> limbs = new LinkedHashSet<>();
                int place = i;

                /* The parts that look the same share one */
                left.removeIf((subject) -> effect.isLike(subject.effects.get(place)) && limbs.add(subject.getLimb()));

                if (effect.isUsed())
                {
                    this.write(replay, form, effect, limbs.size() == shown.size() ? Set.of() : limbs);
                }
            }
        }
    }

    /** @param limbs the parts it is for, or none when it is for the whole form */
    private void write(Replay replay, Form form, MineimatorEffect effect, Set<String> limbs)
    {
        /* What hangs from it already takes its colors in the scene */
        effect.modifier.targetFilter.includeBodyParts.set(false);

        if (!limbs.isEmpty())
        {
            effect.modifier.targetFilter.scope.set(ModifierScope.LIMB.id);
            effect.modifier.targetFilter.targets.set(limbs);
        }

        form.modifiers.addModifier(effect.modifier);
        effect.write(replay, this.project);
    }

    private static final class Subject
    {
        private final MineimatorNode node;
        private final String bone;
        private final List<MineimatorEffect> effects;
        /** Whether it is seen at some frame. */
        private boolean shown;
        private boolean surface;

        private Subject(MineimatorNode node, String bone, List<MineimatorEffect> effects)
        {
            this.node = node;
            this.bone = bone;
            this.effects = effects;
        }

        private void record()
        {
            double[] surface = this.node.getSurface();

            this.shown |= this.node.isShown();
            this.surface |= surface[0] > 0D || surface[1] > 0D || surface[2] > 0D;
            this.effects.forEach(MineimatorEffect::record);
        }

        /** Two parts can be drawn by the same bone only when they are the same one. */
        private String getLimb()
        {
            LimbTarget target = this.bone == null ? null : LimbTarget.ofBone(List.of(), this.bone);

            return target == null ? "" : target.toString();
        }
    }
}
