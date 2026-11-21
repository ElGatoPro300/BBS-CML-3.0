package mchorse.bbs_mod.graphics.uniform;

import mchorse.bbs_mod.graphics.ProgramBindings;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The uniform blocks BBS shaders declare, mirroring their {@code bbs:} GLSL includes.
 *
 * <p>Raw OpenGL draws bind them with {@link #bind(GlProgram)} right before drawing;
 * draws through an engine render pass receive them from {@code FrontendRenderPassMixin}.</p>
 */
public final class BBSUniforms
{
    /** bbs_model.glsl */
    public static final UniformBlock MODEL = UniformBlock.builder("BBSModel")
        .mat3("NormalMat")
        .mat3("ViewRotationMat")
        .build();

    /** bbs_color_mask.glsl */
    public static final UniformBlock COLOR_MASK = UniformBlock.builder("BBSColorMask")
        .mat4("bbsColorMaskFromView")
        .vec4("bbsColorAdjustments")
        .vec4("bbsSurfaceTint")
        .vec3("bbsColorMaskShape")
        .intField("bbsColorMaskEnabled")
        .intField("bbsSurfaceMode")
        .build();

    /** bbs_color_mask.glsl */
    public static final UniformBlock PAINT = UniformBlock.builder("BBSPaint")
        .mat4("bbsPaintFromView")
        .vec4("bbsPaintTint")
        .vec3("bbsPaintShape")
        .build();

    /** color_effects.fsh */
    public static final UniformBlock COLOR_EFFECTS = UniformBlock.builder("BBSColorEffects")
        .vec4("Adjustments")
        .vec4("SurfaceTint")
        .intField("SurfaceMode")
        .build();

    /** bbs_screen_pass.glsl: outline and glow screen passes. */
    public static final UniformBlock SCREEN_PASS = UniformBlock.builder("BBSScreenPass")
        .vec2("Direction")
        .intField("Radius")
        .intField("SceneSampleRadius")
        .floatField("Seconds")
        .build();

    /** outline_mask.fsh */
    public static final UniformBlock OUTLINE_MASK = UniformBlock.builder("BBSOutlineMask")
        .vec4("OutlineColor", 1F, 1F, 1F, 1F)
        .vec4("OutlineStyle", 1F, 2F, -1F, 1F)
        .floatField("DepthSampleRadius")
        .build();

    /** image_overlay.fsh */
    public static final UniformBlock IMAGE_OVERLAY = UniformBlock.builder("BBSImageOverlay")
        .intField("BlendMode")
        .intField("Premultiplied")
        .build();

    /** multilink.fsh */
    public static final UniformBlock MULTI_LINK = UniformBlock.builder("BBSMultiLink")
        .vec4("Filters")
        .vec2("Size")
        .build();

    /** picker_models.fsh and picker_particles.fsh */
    public static final UniformBlock PICKER = UniformBlock.builder("BBSPicker")
        .intField("Target")
        .build();

    /** subtitles.fsh */
    public static final UniformBlock SUBTITLE = UniformBlock.builder("BBSSubtitle")
        .vec2("Blur")
        .vec2("TextureSize")
        .build();

    private static final Map<String, UniformBlock> BLOCKS = new HashMap<>();

    static
    {
        for (UniformBlock block : List.of(MODEL, COLOR_MASK, PAINT, COLOR_EFFECTS, SCREEN_PASS, OUTLINE_MASK, IMAGE_OVERLAY, MULTI_LINK, PICKER, SUBTITLE))
        {
            BLOCKS.put(block.getName(), block);
        }
    }

    /** Binds every BBS block the program uses at its binding point, for a raw OpenGL draw. */
    public static void bind(GlProgram program)
    {
        if (program == null)
        {
            return;
        }

        ProgramBindings bindings = ProgramBindings.get(program);

        for (UniformBlock block : BLOCKS.values())
        {
            int binding = bindings.block(block.getName());

            if (binding >= 0)
            {
                GpuBufferSlice slice = block.getSlice();

                GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, binding, UniformRing.id(slice.buffer()), slice.offset(), slice.length());
            }
        }
    }

    /** Hands the pipeline's BBS blocks to an engine render pass before it validates a draw. */
    public static void apply(RenderPass pass, List<BindGroupLayout.UniformDescription> uniforms)
    {
        for (BindGroupLayout.UniformDescription uniform : uniforms)
        {
            UniformBlock block = BLOCKS.get(uniform.name());

            if (block != null)
            {
                pass.setUniform(block.getName(), block.getSlice());
            }
        }
    }

    private BBSUniforms()
    {}
}
