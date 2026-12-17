package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.ColorStepMath;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskComposer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskParticleMode;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskShape;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskVolume;
import mchorse.bbs_mod.particles.emitter.Particle;
import mchorse.bbs_mod.particles.emitter.ParticleColorAdjust;
import mchorse.bbs_mod.particles.emitter.ParticleEmitter;
import mchorse.bbs_mod.utils.interps.Lerps;

import org.joml.Matrix3f;
import org.joml.Matrix4d;
import org.joml.Vector3d;

import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The colour modifiers of a particle form, run on the CPU on the colour of every particle: the tints, paints and grades in the order
 * of the plan, then the alphas. It takes only what a whole particle can show: the effects of the whole form (no limbs). The glows and
 * the luminous paints are redraws of the same particles after the draw (a first attempt, with no halo): a glow adds the particles
 * again, tinted, on what is behind them (a negative one darkens); a luminous paint draws them again over it with the tint at the
 * opacity of its intensity. One instance per renderer, filled for each draw.
 *
 * <p>A mask is read once per particle, at its <b>centre</b>: the effect colours the whole particle by the weight the masks have there,
 * not a gradient inside the sprite. A mask in the Form or Model space reads the centre in the space of the form (blocks, the origin of
 * the form; the Form space is relative to the bounds given, the box of its hitbox), a mask in the Level space the absolute position.
 * A Texture mask reads its image on the CPU ({@link ColorMaskImage}): the texel at the centre of the particle on the front face of the
 * box, the frame that an animated image shows now; one with no image weighs 0, as in the shader.</p>
 */
public final class ParticleColorPass implements ParticleColorAdjust
{
    /** The least light (0 to 1) an effect must put on a dark texel for an additive pass to be worth drawing. */
    private static final float ADDITIVE_MIN = 0.02F;

    private static final Matrix4d NO_REPLAY = new Matrix4d();

    private final List<ColorPassPlan.Step> steps = new ArrayList<>();
    private final List<ColorPassPlan.Step> redraws = new ArrayList<>();
    private final float[] rgb = new float[3];
    private final Matrix3f inverse = new Matrix3f();
    private final Vector3d local = new Vector3d();
    private final Vector3d world = new Vector3d();
    private final Map<ColorMaskLayer, ColorMaskImage> images = new IdentityHashMap<>();
    /** The world-to-replay transform of each volume that follows a replay, for the draw that is running; {@link #NO_REPLAY} when it has none. */
    private final Map<ColorMaskVolume, Matrix4d> replays = new HashMap<>();
    private final Vector3d replayPoint = new Vector3d();

    private ColorPassPlan plan = ColorPassPlan.EMPTY;
    private ColorBounds bounds = ColorBounds.UNIT;
    private ParticleEmitter emitter;
    private boolean alpha;
    private boolean masked;
    private boolean usable;
    private boolean shader;
    private boolean noRedraws;
    private boolean skipVertex;
    private boolean post;
    private int selected = -1;
    private RenderPassState.Depth depth;
    private GlProgram maskedProgram;
    private Supplier<GlProgram> plainProgram;
    private Function<ColorPassPlan, ColorLayerUniformScope> scopes;
    private ColorLayerUniformScope redrawScope;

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
        this.noRedraws = false;
        this.skipVertex = false;
        this.post = false;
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

    /** Whether some effect, a redraw included, has a mask that asks to be read inside each particle, which only a shader can do. */
    public boolean wantsShader()
    {
        for (ColorPassPlan.Step step : this.steps)
        {
            if (hasVertexMask(step))
            {
                return true;
            }
        }

        for (ColorPassPlan.Step step : this.redraws)
        {
            if (hasVertexMask(step))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * A grade needs the additive pass when it can do what a multiplication of the pixel of the pack cannot: light up (brightness), push
     * past white (contrast over 1), lift the blacks (contrast under 1), or bring a colour out of a channel that is zero (a hue turned or a
     * saturation changed on a coloured sprite: red to green needs the green that the red texel does not have).
     */
    private static boolean gradeNeedsAdditive(ColorPassPlan.Step step)
    {
        float turned = ((step.c() % 360F) + 360F) % 360F;

        return step.a() > ADDITIVE_MIN
            || Math.abs(step.b() - 1F) > ADDITIVE_MIN
            || Math.abs(step.d() - 1F) > ADDITIVE_MIN
            || Math.min(turned, 360F - turned) > 1F;
    }

    private static boolean hasVertexMask(ColorPassPlan.Step step)
    {
        for (ColorMaskLayer layer : step.masks())
        {
            if (layer.particleMode() == ColorMaskParticleMode.VERTEX)
            {
                return true;
            }
        }

        return false;
    }

    /**
     * Hands the tints, paints and grades of the plan to the shader of the draw: the colour is then not changed on the CPU for them (the
     * alphas still are). A glow or a luminous paint whose mask is read inside each particle is redrawn with the same program, whose
     * masks are then those of that effect alone.
     *
     * @param masked the program with the masks built in
     * @param plain  the program of the redraws that need no mask inside the particle
     * @param scopes opens the uniforms of a plan on {@code masked}
     */
    public void useShader(GlProgram masked, Supplier<GlProgram> plain, Function<ColorPassPlan, ColorLayerUniformScope> scopes)
    {
        this.shader = true;
        this.maskedProgram = masked;
        this.plainProgram = plain;
        this.scopes = scopes;
    }

    /** Takes the draw back to the CPU. */
    public void clearShader()
    {
        this.shader = false;
        this.maskedProgram = null;
        this.plainProgram = null;
        this.scopes = null;
    }

    /**
     * The effects a shader program runs, in their order, as a plan. In the draw over a shader pack it is only the ones with a mask read
     * inside each particle: the others are already in what the pack drew (the CPU path).
     */
    public ColorPassPlan shaderPlan()
    {
        if (!this.post)
        {
            return this.steps.isEmpty() ? ColorPassPlan.EMPTY : new ColorPassPlan(this.steps);
        }

        List<ColorPassPlan.Step> vertex = new ArrayList<>();

        for (ColorPassPlan.Step step : this.steps)
        {
            if (hasVertexMask(step))
            {
                vertex.add(step);
            }
        }

        return vertex.isEmpty() ? ColorPassPlan.EMPTY : new ColorPassPlan(vertex);
    }

    /**
     * Leaves the effects whose mask is read inside each particle out of the CPU colour: the draw of the shader pack is followed by one that
     * applies them per fragment, so they would be applied twice.
     */
    public void skipVertexSteps(boolean skip)
    {
        this.skipVertex = skip;
    }

    @Override
    public void begin(ParticleEmitter emitter)
    {
        this.emitter = emitter;
        this.replays.clear();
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
                float weight = this.skipVertex && hasVertexMask(step) ? 0F : this.weightOf(step);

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
        /* Read inside each particle, the weight is the one of the fragment: the shader multiplies the alpha by it */
        float weight = this.shader && hasVertexMask(step) ? 1F : this.weightOf(step);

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

    /** Leaves the redraws out of this draw (a draw that a later pass of ours repeats, with them). */
    public void suppressRedraws(boolean suppress)
    {
        this.noRedraws = suppress;
    }

    @Override
    public int overlays()
    {
        return this.noRedraws ? 0 : this.redraws.size();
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

        GlState._depthMask(false);
        GlState._depthFunc(DepthConvention.CLOSER_OR_EQUAL);

        if (step.kind() == ColorPassPlan.Kind.GLOW)
        {
            GlState._blendFuncSeparate(step.d() > 0F ? GL11.GL_SRC_ALPHA : GL11.GL_ZERO, step.d() > 0F ? GL11.GL_ONE : GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        }
        else
        {
            GlState._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        }

        if (this.shader && hasVertexMask(step))
        {
            this.redrawScope = this.scopes.apply(ColorPassPlan.of(step));
            this.setRedrawUniform(1);
        }
    }

    @Override
    public Supplier<GlProgram> redrawProgram(Supplier<GlProgram> program)
    {
        if (this.shader && this.selected >= 0 && hasVertexMask(this.redraws.get(this.selected)))
        {
            GlProgram masked = this.maskedProgram;

            return () -> masked;
        }

        return this.shader && this.plainProgram != null ? this.plainProgram : program;
    }

    private void setRedrawUniform(int value)
    {
        this.setUniform("bbsParticleRedraw", value);
    }

    /**
     * Tells the program of the mask that its draw goes over what a shader pack drew: it then draws only where a mask reaches, so the rest
     * of the particle keeps the light of the pack.
     */
    public void setPost(int mode)
    {
        this.post = mode != 0;
        this.setUniform("bbsParticlePost", mode);
    }

    /**
     * Whether some effect of the draw over a shader pack can make a colour brighter than a multiplication reaches, so that an additive
     * pass is worth its cost. A multiplication fails on a dark texel (its factor is cut, and a texel below the threshold keeps none), so
     * what counts is how much light the effect puts there: the brightness of a grade; what an additive tint adds; and what a replacing
     * tint or a paint toward a colour reaches on a black texel, which is the strength times the brightest channel of the colour. Anything
     * under {@link #ADDITIVE_MIN} is too faint to see, so a tint that replaces toward black, or toward a dark colour, costs no pass.
     */
    public boolean needsAdditive()
    {
        for (ColorPassPlan.Step step : this.steps)
        {
            if (!hasVertexMask(step))
            {
                continue;
            }

            float light = Math.max(step.a(), Math.max(step.b(), step.c())) * step.d();
            boolean brightens = switch (step.kind())
            {
                case GRADE -> gradeNeedsAdditive(step);
                case TINT -> step.mode() != ColorPassPlan.TintMode.MULTIPLY && light > ADDITIVE_MIN;
                case PAINT -> light > ADDITIVE_MIN;
                default -> false;
            };

            if (brightens)
            {
                return true;
            }
        }

        return false;
    }

    private void setUniform(String name, int value)
    {
        BBSUniforms.PARTICLE_MASK.set(name, value);

        if (!GlState.isOpenGl() || this.maskedProgram == null)
        {
            return;
        }

        int program = this.maskedProgram.getProgramId();
        int location = GL20.glGetUniformLocation(program, name);

        if (location < 0)
        {
            return;
        }

        int previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(program);
            GL20.glUniform1i(location, value);
        }
        finally
        {
            GL20.glUseProgram(previous);
        }
    }

    @Override
    public void restoreState()
    {
        if (this.redrawScope != null)
        {
            this.setRedrawUniform(0);
            this.redrawScope.close();
            this.redrawScope = null;
        }

        if (this.depth != null)
        {
            this.depth.close();
            this.depth = null;
        }

        GlState._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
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

        return ColorMaskComposer.weight(step.masks(), this.local.x, this.local.y, this.local.z, this.world.x, this.world.y, this.world.z, this.bounds, this.images::get, this::toReplay);
    }

    /** The point of the world in the space of the replay the volume follows; the transform is worked out once per volume for each draw. */
    private boolean toReplay(ColorMaskVolume volume, double x, double y, double z, double[] out)
    {
        Matrix4d toWorld = this.replays.get(volume);

        if (toWorld == null)
        {
            Matrix4d origin = ColorReplayView.replayToWorld(volume.replayFrom(), volume.replay(), volume.replayMix(), volume.replayRotation());

            toWorld = origin == null || Math.abs(origin.determinant()) <= 1E-12D ? NO_REPLAY : origin.invert();
            this.replays.put(volume, toWorld);
        }

        if (toWorld == NO_REPLAY)
        {
            return false;
        }

        toWorld.transformPosition(x, y, z, this.replayPoint);
        out[0] = this.replayPoint.x;
        out[1] = this.replayPoint.y;
        out[2] = this.replayPoint.z;

        return true;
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
