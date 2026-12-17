package mchorse.bbs_mod.graphics.uniform;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ProgramBindings;
import mchorse.bbs_mod.modifiers.color.ColorLimits;

import org.joml.Matrix3fc;
import org.joml.Matrix4fc;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;

import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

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
        .floatField("Unlit")
        .floatField("NoDiffuse")
        .floatField("EmissionStrength")
        .floatField("OutlineEmission")
        .intField("HasNormal")
        .vec2("NormalFlip")
        .intField("bbsMaterialActive")
        .vec2("bbsMaterialIntensity")
        .intField("SpecularSeus")
        .build();

    /** bbs_color_mask.glsl */
    public static final UniformBlock COLOR_MASK = UniformBlock.builder("BBSColorMask")
        .mat4("bbsColorMaskFromView")
        .vec4("bbsColorAdjustments")
        .vec4("bbsSurfaceTint")
        .vec3("bbsColorMaskShape")
        .intField("bbsColorMaskEnabled")
        .intField("bbsSurfaceMode")
        .floatField("bbsSurfaceFlat")
        .intField("UseMask")
        .intField("UseBodyMask")
        .build();

    /** bbs_color_mask.glsl */
    public static final UniformBlock PAINT = UniformBlock.builder("BBSPaint")
        .mat4("bbsPaintFromView")
        .vec4("bbsPaintTint")
        .vec3("bbsPaintShape")
        .build();

    /** Shared BindGroupLayout for the dynamic multi-effect BBSColorFx UBO. */
    public static final BindGroupLayout COLOR_FX_LAYOUT = BindGroupLayout.builder()
        .withUniform("BBSColorFx", UniformType.UNIFORM_BUFFER)
        .build();

    /** bbs_color_mask.glsl: multi-effect color modifiers sized by ColorLimits. */
    private static UniformBlock colorFx = buildColorFx(ColorLimits.MINIMUM, ColorLimits.MINIMUM);

    /** bbs_enchant_glint.glsl: enchant_glint.vsh and enchant_glint.fsh. */
    public static final UniformBlock ENCHANT_GLINT = UniformBlock.builder("BBSEnchantGlint")
        .mat4("ViewToForm")
        .mat3("RootNormalInv")
        .floatField("Darkness")
        .intField("UseBodyMask")
        .intField("Mapping")
        .intField("ExplicitUv")
        .intField("DerivedNormal")
        .intField("VertexAlpha")
        .build();

    /** bbs_outline_geometry.glsl: outline_geometry.vsh and outline_geometry.fsh. */
    public static final UniformBlock OUTLINE_GEOMETRY = UniformBlock.builder("BBSOutlineGeometry")
        .mat4("GroupToModel")
        .vec4("GradientRow")
        .vec4("Rainbow")
        .vec4("FaceColor0")
        .vec4("FaceColor1")
        .vec4("FaceColor2")
        .vec4("FaceColor3")
        .vec4("FaceColor4")
        .vec4("FaceColor5")
        .vec4("GradientColor0")
        .vec4("GradientColor1")
        .vec4("GradientColor2")
        .vec4("GradientColor3")
        .vec4("GradientColor4")
        .vec4("GradientColor5")
        .vec4("GradientColor6")
        .vec4("GradientColor7")
        .vec4("GradientPos0")
        .vec4("GradientPos1")
        .floatField("Seconds")
        .floatField("TextureMix")
        .intField("Mode")
        .intField("GradientCount")
        .intField("Capture")
        .intField("TextureMode")
        .intField("TextureAlpha")
        .intField("Lit")
        .floatField("EmissionOut")
        .build();

    /** bbs_outline_flat_pass.glsl: outline_tiles, outline_seed, outline_flood, outline_range. */
    public static final UniformBlock OUTLINE_FLAT_PASS = UniformBlock.builder("BBSOutlineFlatPass")
        .vec4("Crop")
        .vec3("Grid")
        .vec2("Scale")
        .vec2("Offset")
        .floatField("Radius")
        .intField("Jump")
        .intField("Colored")
        .intField("Hollow")
        .intField("Pass")
        .ivec2("TileReach")
        .build();

    /** particle_mask.fsh */
    public static final UniformBlock PARTICLE_MASK = UniformBlock.builder("BBSParticleMask")
        .intField("bbsParticleRedraw")
        .intField("bbsParticlePost")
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
        .floatField("Fade")
        .vec2("Stretch")
        .build();

    /** outline_mask.fsh */
    public static final UniformBlock OUTLINE_MASK = UniformBlock.builder("BBSOutlineMask")
        .vec4("OutlineColor", 1F, 1F, 1F, 1F)
        .vec4("OutlineStyle", 1F, 2F, -1F, 1F)
        .floatField("DepthSampleRadius")
        .floatField("SolidAlpha")
        .intField("UseMask")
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

    /** pov_hand_depth.fsh */
    public static final UniformBlock POV_HAND_DEPTH = UniformBlock.builder("BBSPovHandDepth")
        .intField("Stage")
        .intField("Mode")
        .floatField("ClipScale")
        .intField("PriorHands")
        .build();

    /** Per-draw uniforms injected into Iris shader pack programs (Vulkan & OpenGL). */
    public static final UniformBlock PACK_EFFECTS = UniformBlock.builder("BBSPackEffects")
        .mat4("bbsToForm")
        .vec2("bbsMaterialIntensity")
        .floatField("bbsEmission")
        .floatField("bbs_is_shadow_form")
        .intField("bbsMaterialActive")
        .intField("bbsUseMask")
        .intField("bbsFxLate")
        .intField("bbsMaskOn")
        .intField("bbsFormOn")
        .build();

    /** Canonical GLSL std140 declaration matching {@link #PACK_EFFECTS}. */
    public static final String PACK_EFFECTS_GLSL = """
        layout(std140) uniform BBSPackEffects {
            mat4 bbsToForm;
            vec2 bbsMaterialIntensity;
            float bbsEmission;
            float bbs_is_shadow_form;
            int bbsMaterialActive;
            int bbsUseMask;
            int bbsFxLate;
            int bbsMaskOn;
            int bbsFormOn;
        };
        """;

    private static final Map<String, UniformBlock> BLOCKS = new HashMap<>();

    static
    {
        for (UniformBlock block : List.of(
            MODEL, COLOR_MASK, PAINT, colorFx, ENCHANT_GLINT, OUTLINE_GEOMETRY, OUTLINE_FLAT_PASS, PARTICLE_MASK,
            COLOR_EFFECTS, SCREEN_PASS, OUTLINE_MASK, IMAGE_OVERLAY, MULTI_LINK, PICKER, SUBTITLE, POV_HAND_DEPTH,
            PACK_EFFECTS))
        {
            BLOCKS.put(block.getName(), block);
        }
    }

    public static UniformBlock colorFx()
    {
        return colorFx;
    }

    /** Registers a subsystem-owned uniform block so RenderPass and raw GL draws bind it automatically. */
    public static void register(UniformBlock block)
    {
        if (block != null)
        {
            BLOCKS.put(block.getName(), block);
        }
    }

    /** Rebuilds the multi-effect color UBO to match the compiled BBS_FX_DEF / BBS_FX_MASKS_DEF shader defines. */
    public static void rebuildColorFx(int fx, int masks)
    {
        UniformBlock previous = colorFx;

        colorFx = buildColorFx(Math.max(1, fx), Math.max(1, masks));
        BLOCKS.put(colorFx.getName(), colorFx);

        if (previous != null)
        {
            previous.free();
        }
    }

    private static UniformBlock buildColorFx(int fx, int masks)
    {
        int totalMasks = fx * masks;

        return UniformBlock.builder("BBSColorFx")
            .intField("bbsFxCount")
            .intArray("bbsFxKind", fx)
            .vec4Array("bbsFxValue", fx)
            .intArray("bbsFxMode", fx)
            .intArray("bbsFxMasks", fx)
            .mat4Array("bbsFxFromView", totalMasks)
            .vec3Array("bbsFxShape", totalMasks)
            .vec3Array("bbsFxHalf", totalMasks)
            .vec3Array("bbsFxOp", totalMasks)
            .build();
    }

    /** Binds every BBS block the program uses at its binding point, for a raw OpenGL draw. */
    public static void bind(GlProgram program)
    {
        if (program == null || !GlState.isOpenGl())
        {
            return;
        }

        ProgramBindings bindings = ProgramBindings.get(program);

        for (int attempt = 0; attempt < 2; attempt++)
        {
            int generation = UniformRing.generation();

            for (UniformBlock block : BLOCKS.values())
            {
                int binding = bindings.block(block.getName());

                if (binding >= 0)
                {
                    GpuBufferSlice slice = block.getSlice();

                    GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, binding, UniformRing.id(slice.buffer()), slice.offset(), slice.length());
                }
            }

            if (UniformRing.generation() == generation)
            {
                return;
            }
        }
    }

    public static boolean hasField(GlProgram program, String field)
    {
        if (program == null)
        {
            if (GlState.isOpenGl())
            {
                return false;
            }

            for (UniformBlock block : BLOCKS.values())
            {
                if (block.hasField(field))
                {
                    return true;
                }
            }

            return false;
        }

        ProgramBindings bindings = ProgramBindings.get(program);

        for (UniformBlock block : BLOCKS.values())
        {
            if (bindings.block(block.getName()) >= 0 && block.hasField(field))
            {
                return true;
            }
        }

        return false;
    }

    public static boolean setFloat(GlProgram program, String field, float... values)
    {
        return updateBoundBlock(program, field, (block) -> block.set(field, values));
    }

    public static boolean setInt(GlProgram program, String field, int... values)
    {
        return updateBoundBlock(program, field, (block) -> block.setInts(field, values));
    }

    public static boolean setMatrix3(GlProgram program, String field, Matrix3fc matrix)
    {
        return updateBoundBlock(program, field, (block) -> block.set(field, matrix));
    }

    public static boolean setMatrix4(GlProgram program, String field, Matrix4fc matrix)
    {
        return updateBoundBlock(program, field, (block) -> block.set(field, matrix));
    }

    private static boolean updateBoundBlock(GlProgram program, String field, Consumer<UniformBlock> writer)
    {
        if (program == null)
        {
            if (GlState.isOpenGl())
            {
                return false;
            }

            boolean updated = false;

            for (UniformBlock block : BLOCKS.values())
            {
                if (block.hasField(field))
                {
                    writer.accept(block);
                    updated = true;
                }
            }

            return updated;
        }

        ProgramBindings bindings = ProgramBindings.get(program);
        boolean updated = false;

        for (UniformBlock block : BLOCKS.values())
        {
            int binding = bindings.block(block.getName());

            if (binding >= 0 && block.hasField(field))
            {
                writer.accept(block);
                updated = true;
            }
        }

        return updated;
    }

    /** Hands the pipeline's BBS blocks to an engine render pass before it validates a draw. */
    public static void apply(RenderPass pass, FrontendRenderPipeline pipeline)
    {
        if (pipeline == null)
        {
            return;
        }

        for (int attempt = 0; attempt < 2; attempt++)
        {
            int generation = UniformRing.generation();

            for (String name : pipeline.uniformIndices().keySet())
            {
                UniformBlock block = BLOCKS.get(name);

                if (block != null)
                {
                    pass.setUniform(block.getName(), block.getSlice());
                }
            }

            if (UniformRing.generation() == generation)
            {
                return;
            }
        }
    }

    /** Returns the BBS uniform block registered under {@code name}, or {@code null}. */
    public static UniformBlock getBlock(String name)
    {
        return BLOCKS.get(name);
    }

    /** Supplies slices for any requested BBS uniform block names into {@code target}, retrying if the uniform ring grows. */
    public static void collectSlices(List<String> names, Map<String, Object> target)
    {
        if (names.isEmpty())
        {
            return;
        }

        for (int attempt = 0; attempt < 2; attempt++)
        {
            int generation = UniformRing.generation();

            for (String name : names)
            {
                UniformBlock block = BLOCKS.get(name);

                if (block != null)
                {
                    target.put(name, block.getSlice());
                }
            }

            if (UniformRing.generation() == generation)
            {
                return;
            }
        }
    }

    private BBSUniforms()
    {}
}
