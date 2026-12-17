package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ProgramBindings;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskLayer;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskShape;
import mchorse.bbs_mod.modifiers.color.mask.ColorMaskVolume;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.renderer.texture.TextureHandle;

import org.joml.Matrix4d;
import org.joml.Matrix4f;

import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Uploads the plan of the colour modifiers of a form to the {@code BBSColorFx} uniform block
 * (and {@code bbsMaskTexture} when a Texture mask is present) for the length of one draw.
 * Restores the block snapshot and texture unit binding on close.
 */
public final class ColorLayerUniformScope implements AutoCloseable
{
    private final GlProgram program;
    private final UniformBlock block;
    private final byte[] previous;
    private final boolean sourceNames;

    private int texture;
    private int unit = -1;
    private int previousActive;
    private int previousBinding;
    private TextureHandle previousMaskTexture;
    private boolean maskTextureOverridden;

    public static boolean supports(GlProgram program)
    {
        if (!GlState.isOpenGl())
        {
            return true;
        }

        return program != null && program.getProgramId() > 0
            && ProgramBindings.get(program).block(BBSUniforms.colorFx().getName()) >= 0;
    }

    public ColorLayerUniformScope(GlProgram program, ColorPassPlan plan, ColorBounds bounds, Matrix4f rootView)
    {
        this(program, plan, bounds, rootView, null);
    }

    /** @param viewToWorld where the view stands in the world, for the masks in the WORLD space; read only when one is in the plan */
    public ColorLayerUniformScope(GlProgram program, ColorPassPlan plan, ColorBounds bounds, Matrix4f rootView, Supplier<Matrix4d> viewToWorld)
    {
        this(program, plan, bounds, rootView, viewToWorld, (link) -> ColorMaskImages.glTexture(link));
    }

    /** @param textures the GL texture of the image of a Texture mask, or 0 when there is none */
    public ColorLayerUniformScope(GlProgram program, ColorPassPlan plan, ColorBounds bounds, Matrix4f rootView, Supplier<Matrix4d> viewToWorld, ToIntFunction<Link> textures)
    {
        this(program, plan, bounds, rootView, viewToWorld, textures, ColorLimits.compiled());
    }

    /** @param limits the sizes of the arrays of the program (the ones it was compiled with) */
    public ColorLayerUniformScope(GlProgram program, ColorPassPlan plan, ColorBounds bounds, Matrix4f rootView, Supplier<Matrix4d> viewToWorld, ToIntFunction<Link> textures, ColorLimits limits)
    {
        final int STEPS = limits.shaderEffects();
        final int MASKS = limits.masksPerEffect();

        this.program = program;
        this.block = BBSUniforms.colorFx();
        this.previous = this.block.snapshot();

        ProgramBindings bindings = program == null ? null : ProgramBindings.get(program);

        this.sourceNames = bindings == null || bindings.hasSourceNames();

        boolean hasMaskSampler = !GlState.isOpenGl() || (program != null && program.getProgramId() > 0 && (this.sourceNames
            ? GL20.glGetUniformLocation(program.getProgramId(), "bbsMaskTexture") >= 0
            : bindings.sampler("bbsMaskTexture") >= 0));

        int steps = Math.min(plan.steps().size(), STEPS);
        Matrix4f identity = new Matrix4f();

        for (int i = 0; i < steps; i++)
        {
            ColorPassPlan.Step step = plan.steps().get(i);
            boolean grade = step.kind() == ColorPassPlan.Kind.GRADE;

            /* The shader knows tint 0, grade 1 and paint 2; a glow or a luminous paint is drawn alone and only reads its masks */
            this.block.setIntAt("bbsFxKind", i, grade ? 1 : step.kind() == ColorPassPlan.Kind.PAINT ? 2 : 0);
            this.block.setIntAt("bbsFxMode", i, step.mode().ordinal());
            this.block.setVecAt("bbsFxValue", i, step.a(), step.b(), grade ? step.c() / 360F : step.c(), step.d());

            int maskCount = Math.min(step.masks().size(), MASKS);

            this.block.setIntAt("bbsFxMasks", i, maskCount);

            for (int j = 0; j < maskCount; j++)
            {
                int index = i * MASKS + j;
                ColorMaskLayer layer = step.masks().get(j);
                ColorMaskVolume volume = layer.volume();
                Matrix4f fromView = ColorMaskMatrices.fromView(volume, bounds, rootView, viewToWorld);

                this.block.setMat4At("bbsFxFromView", index, fromView == null ? identity : fromView);

                boolean usable = fromView != null;

                /* The shader has one image sampler: the first image the plan names is the one every Texture mask reads */
                if (volume.shape() == ColorMaskShape.TEXTURE)
                {
                    int glTexture = layer.texture() == null ? 0 : textures.applyAsInt(layer.texture());

                    if (glTexture == 0 || (this.texture != 0 && this.texture != glTexture) || !hasMaskSampler)
                    {
                        usable = false;
                    }
                    else
                    {
                        this.texture = glTexture;
                    }
                }

                this.block.setVecAt("bbsFxShape", index, volume.shape().ordinal(), volume.softness(), usable ? 1F : 0F);

                ColorMaskVolume.Frame frame = volume.frame(bounds);

                if (frame != null)
                {
                    this.block.setVecAt("bbsFxHalf", index, (float) frame.halfX(), (float) frame.halfY(), (float) frame.softHalfZ());
                }
                else
                {
                    this.block.setVecAt("bbsFxHalf", index, 0F, 0F, 0F);
                }

                this.block.setVecAt("bbsFxOp", index, layer.op().ordinal(), layer.invert() ? 1F : 0F, layer.strength());
            }
        }

        this.block.set("bbsFxCount", steps);

        if (this.texture != 0)
        {
            if (GlState.isOpenGl() && program != null)
            {
                this.bindTexture(bindings);
            }
            else if (!GlState.isOpenGl())
            {
                this.previousMaskTexture = ShaderDrawScope.getMaskTexture();
                this.maskTextureOverridden = true;
                ShaderDrawScope.setMaskTexture(GpuTextureRegistry.getHandle(this.texture));
            }
        }

        if (program != null)
        {
            BBSUniforms.bind(program);
        }
    }

    /** Puts the image of the Texture masks on the program's sampler unit. */
    private void bindTexture(ProgramBindings bindings)
    {
        if (this.sourceNames)
        {
            int programId = this.program.getProgramId();

            this.unit = ColorMaskTextures.freeUnit(programId);
            this.previousActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + this.unit);
            this.previousBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.texture);

            int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

            try
            {
                GL20.glUseProgram(programId);
                GL20.glUniform1i(GL20.glGetUniformLocation(programId, "bbsMaskTexture"), this.unit);
            }
            finally
            {
                GL20.glUseProgram(previousProgram);
            }

            GL13.glActiveTexture(this.previousActive);
        }
        else
        {
            this.unit = bindings.sampler("bbsMaskTexture");

            if (this.unit >= 0)
            {
                this.previousActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
                GL13.glActiveTexture(GL13.GL_TEXTURE0 + this.unit);
                this.previousBinding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.texture);
                GL13.glActiveTexture(this.previousActive);
            }
        }
    }

    @Override
    public void close()
    {
        this.block.restore(this.previous);

        if (this.maskTextureOverridden)
        {
            ShaderDrawScope.setMaskTexture(this.previousMaskTexture);
        }

        if (this.texture != 0 && this.unit >= 0 && GlState.isOpenGl())
        {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + this.unit);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.previousBinding);
            GL13.glActiveTexture(this.previousActive);
        }

        if (this.program != null)
        {
            BBSUniforms.bind(this.program);
        }
    }
}
