package mchorse.bbs_mod.mixin.client.iris;

import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ExtendedShader;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.shaderpack.properties.ProgramDirectives;
import net.irisshaders.iris.targets.WorldRenderTargets;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.vertex.VertexFormat;

import java.util.List;
import java.util.Map;

@Mixin(ExtendedShader.class)
public interface ExtendedShaderAccessor
{
    @Accessor(value = "parent", remap = false)
    IrisRenderingPipeline bbs$parent();

    @Accessor(value = "directives", remap = false)
    ProgramDirectives bbs$directives();

    @Accessor(value = "alpha", remap = false)
    AlphaTest bbs$alpha();

    @Accessor(value = "blendOverride", remap = false)
    BlendModeOverride bbs$blendOverride();

    @Accessor(value = "vertexFormat", remap = false)
    VertexFormat bbs$vertexFormat();

    @Accessor(value = "variants", remap = false)
    Map<WorldRenderTargets.Phase, ExtendedShader.Variant> bbs$variants();

    @Accessor(value = "drawResources", remap = false)
    void bbs$setDrawResources(Map<String, Object> drawResources);

    @Accessor(value = "uniformBuffers", remap = false)
    void bbs$setUniformBuffers(Map<String, List<GpuBufferSlice>> uniformBuffers);

    @Invoker(value = "inputSources", remap = false)
    Map<PatchShaderType, String> bbs$inputSources(List<VertexFormat> formats);

    @Invoker(value = "prepareShader", remap = false)
    ExtendedShader.PreparedShader bbs$prepareShader(ExtendedShader.Variant variant, WorldRenderTargets.Phase phase, Map<PatchShaderType, String> sources);
}
