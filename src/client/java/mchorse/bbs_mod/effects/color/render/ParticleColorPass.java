package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorStepMath;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskComposer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskParticleMode;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskShape;
import mchorse.bbs_mod.particles.emitter.Particle;
import mchorse.bbs_mod.particles.emitter.ParticleColorAdjust;
import mchorse.bbs_mod.particles.emitter.ParticleEmitter;
import mchorse.bbs_mod.utils.interps.Lerps;

import org.joml.Matrix3f;
import org.joml.Vector3d;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The colour modifiers of a particle form, run on the CPU on the colour of every particle: the tints, paints and grades in the order
 * of the plan, then the alphas. It takes only what a whole particle can show: the effects of the whole form (no limbs). The glows and
 * the luminous paints are redraws of the same particles after the draw (a first attempt, with no halo): a glow adds the particles
 * again, tinted, on what is behind them (a negative one darkens); a luminous paint draws them again over it with the tint at the
 * opacity of its intensity. One instance per renderer, filled for each draw.
 *
 * <p>A mask is read once per particle, at its <b>centre</b>: the effect colours the whole particle by the weight the masks have there,
 * not a gradient inside the sprite. A mask in the Form or Model space reads the centre in the space of the form (blocks, the origin of
 * the form; the Form space is relative to the bounds given, the box of its hitbox), a mask in the World space the absolute position.
 * A Texture mask reads its image on the CPU ({@link ColorMaskImage}): the texel at the centre of the particle on the front face of the
 * box, the frame that an animated image shows now; one with no image weighs 0, as in the shader.</p>
 */
public final class ParticleColorPass implements ParticleColorAdjust
{
    private final List<ColorPassPlan.Step> steps = new ArrayList<>();
    private final List<ColorPassPlan.Step> redraws = new ArrayList<>();
    private final float[] rgb = new float[3];
    private final Matrix3f inverse = new Matrix3f();
    private final Vector3d local = new Vector3d();
    private final Vector3d world = new Vector3d();
    private final Map<ColorMaskLayer, ColorMaskImage> images = new IdentityHashMap<>();

    private ColorPassPlan plan = ColorPassPlan.EMPTY;
    private ColorBounds bounds = ColorBounds.UNIT;
    private ParticleEmitter emitter;
    private boolean alpha;
    private boolean masked;
    private boolean usable;
    private boolean shader;
    private int selected = -1;
    private RenderPassState.Depth depth;

    /**
     * @param bounds the box of the form that a mask in the Form space is relative to
     * @return whether the plan changes the colour of a particle (the emitter gets no adjust when it does not, so a form with no
     *         colour modifier pays nothing)
     */
    public boolean set(ColorPassPlan plan, ColorBounds bounds)
    {
        this.steps.clear();
        this.redraws.clear();
        this.masked = false;
        this.shader = false;
        this.selected = -1;

        ColorPassPlan whole = plan.forLimb(null);

        for (ColorPassPlan.Step step : whole.shaderSteps().steps())
        {
            this.steps.add(step);
            this.masked |= !step.masks().isEmpty();
        }

        this.redraws.addAll(whole.passes(ColorPassPlan.Kind.GLOW));
        this.redraws.addAll(whole.passes(ColorPassPlan.Kind.LUMINOUS));

        for (ColorPassPlan.Step step : this.redraws)
        {
            this.masked |= !step.masks().isEmpty();
        }

        this.readImages();

        this.plan = plan;
        this.bounds = bounds == null ? ColorBounds.UNIT : bounds;
        this.alpha = plan.alphaOfForm(1F) != 1F || plan.alphaOfForm(0.5F) != 0.5F;

        return !this.steps.isEmpty() || !this.redraws.isEmpty() || this.alpha;
    }

    /**
     * Reads the image of every Texture mask of the plan, now: it binds a texture the first time it reads it, which must not happen once
     * the emitter has bound its own. An animated image gives the frame of this moment.
     */
    private void readImages()
    {
        this.images.clear();

        for (List<ColorPassPlan.Step> group : List.of(this.steps, this.redraws))
        {
            for (ColorPassPlan.Step step : group)
            {
                for (ColorMaskLayer layer : step.masks())
                {
                    if (layer.volume().shape() == ColorMaskShape.TEXTURE && !this.images.containsKey(layer))
                    {
                        this.images.put(layer, ColorMaskImage.of(layer.texture()));
                    }
                }
            }
        }
    }

    /** Whether some effect has a mask that asks to be read inside each particle, which only a shader can do. */
    public boolean wantsShader()
    {
        for (ColorPassPlan.Step step : this.steps)
        {
            for (ColorMaskLayer layer : step.masks())
            {
                if (layer.particleMode() == ColorMaskParticleMode.VERTEX)
                {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Hands the tints, paints and grades of the plan to the shader of the draw: the colour is then not changed on the CPU for them (the
     * alphas and the redraws still are).
     */
    public void useShader(boolean shader)
    {
        this.shader = shader;
    }

    /** The effects a shader program runs, in their order, as a plan. */
    public ColorPassPlan shaderPlan()
    {
        return this.steps.isEmpty() ? ColorPassPlan.EMPTY : new ColorPassPlan(this.steps);
    }

    @Override
    public void begin(ParticleEmitter emitter)
    {
        this.emitter = emitter;
        this.inverse.set(emitter.rotation).invert();
        this.usable = Float.isFinite(this.inverse.m00()) && Float.isFinite(this.inverse.m11()) && Float.isFinite(this.inverse.m22());
    }

    @Override
    public void apply(Particle particle, float transition)
    {
        if (this.masked)
        {
            this.locate(particle, transition);
        }

        if (!this.steps.isEmpty() && !this.shader)
        {
            this.rgb[0] = particle.r;
            this.rgb[1] = particle.g;
            this.rgb[2] = particle.b;

            for (ColorPassPlan.Step step : this.steps)
            {
                float weight = this.weightOf(step);

                if (weight > 0F)
                {
                    ColorStepMath.apply(step, weight, this.rgb);
                }
            }

            particle.r = clamp(this.rgb[0]);
            particle.g = clamp(this.rgb[1]);
            particle.b = clamp(this.rgb[2]);
        }

        if (this.alpha)
        {
            particle.a = this.plan.alphaOfForm(particle.a);
        }

        if (this.selected >= 0)
        {
            this.redraw(this.redraws.get(this.selected), particle);
        }
    }

    /** The colours of a redraw: a glow multiplies the particle by its tint and strength, a luminous paint replaces the colour by its tint. */
    private void redraw(ColorPassPlan.Step step, Particle particle)
    {
        float weight = this.weightOf(step);

        if (step.kind() == ColorPassPlan.Kind.GLOW)
        {
            float magnitude = Math.max(1F, Math.abs(step.d()));

            particle.r = clamp(particle.r * step.a() * magnitude);
            particle.g = clamp(particle.g * step.b() * magnitude);
            particle.b = clamp(particle.b * step.c() * magnitude);
            particle.a = particle.a * clamp(Math.abs(step.d())) * weight;
        }
        else
        {
            particle.r = clamp(step.a());
            particle.g = clamp(step.b());
            particle.b = clamp(step.c());
            particle.a = particle.a * clamp(step.d()) * weight;
        }
    }

    @Override
    public int overlays()
    {
        return this.redraws.size();
    }

    @Override
    public void select(int overlay)
    {
        this.selected = overlay;
    }

    /** A redraw is drawn over the first one without writing depth: a glow adds (a negative one darkens), a luminous paint mixes. */
    @Override
    public void setState()
    {
        ColorPassPlan.Step step = this.redraws.get(this.selected);

        this.depth = new RenderPassState.Depth();

        RenderSystem.depthMask(false);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);

        if (step.kind() == ColorPassPlan.Kind.GLOW)
        {
            RenderSystem.blendFunc(step.d() > 0F ? GL11.GL_SRC_ALPHA : GL11.GL_ZERO, step.d() > 0F ? GL11.GL_ONE : GL11.GL_ONE_MINUS_SRC_ALPHA);
        }
        else
        {
            RenderSystem.defaultBlendFunc();
        }
    }

    @Override
    public void restoreState()
    {
        if (this.depth != null)
        {
            this.depth.close();
            this.depth = null;
        }

        RenderSystem.defaultBlendFunc();
    }

    private float weightOf(ColorPassPlan.Step step)
    {
        if (step.masks().isEmpty())
        {
            return 1F;
        }

        if (!this.usable)
        {
            return 0F;
        }

        return ColorMaskComposer.weight(step.masks(), this.local.x, this.local.y, this.local.z, this.world.x, this.world.y, this.world.z, this.bounds, this.images::get);
    }

    /**
     * The centre of the particle in the space of the form ({@link #local}) and in the world ({@link #world}), worked out as the billboard
     * places the quad: a particle in the static space is stored relative to the emitter, any other one in the world.
     */
    private void locate(Particle particle, float transition)
    {
        double x = Lerps.lerp(particle.prevPosition.x, particle.position.x, transition);
        double y = Lerps.lerp(particle.prevPosition.y, particle.position.y, transition);
        double z = Lerps.lerp(particle.prevPosition.z, particle.position.z, transition);

        if (particle.relativePosition && particle.relativeRotation)
        {
            this.local.set(x, y, z);
            this.world.set(x, y, z);
            transform(this.emitter.rotation, this.world);
            this.world.add(this.emitter.lastGlobal);
        }
        else
        {
            this.world.set(x, y, z);
            this.local.set(x, y, z).sub(this.emitter.lastGlobal);
            transform(this.inverse, this.local);
        }
    }

    /** The matrix times the vector, in double precision (the world positions are large; {@code Matrix3f#transform} takes a float vector). */
    private static void transform(Matrix3f matrix, Vector3d vector)
    {
        double x = vector.x;
        double y = vector.y;
        double z = vector.z;

        vector.x = matrix.m00() * x + matrix.m10() * y + matrix.m20() * z;
        vector.y = matrix.m01() * x + matrix.m11() * y + matrix.m21() * z;
        vector.z = matrix.m02() * x + matrix.m12() * y + matrix.m22() * z;
    }

    private static float clamp(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}
