package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.render.LayeringTransform;
import net.minecraft.client.render.OutputTarget;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.TextureTransform;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import java.util.Map;

@Mixin(RenderSetup.class)
public interface RenderSetupAccessor
{
    @Invoker("<init>")
    static RenderSetup bbs$create(
        RenderPipeline pipeline, Map<String, ?> textures, boolean useLightmap, boolean useOverlay, LayeringTransform layering, OutputTarget target, TextureTransform textureTransform,
        RenderSetup.OutlineMode outlineMode, boolean crumbling, boolean translucent, int expectedBufferSize
    )
    {
        throw new AssertionError();
    }

    @Accessor("textures")
    Map<String, ?> bbs$getTextures();

    @Accessor("useLightmap")
    boolean bbs$usesLightmap();

    @Accessor("useOverlay")
    boolean bbs$usesOverlay();

    @Accessor("layeringTransform")
    LayeringTransform bbs$getLayering();

    @Accessor("outputTarget")
    OutputTarget bbs$getTarget();

    @Accessor("textureTransform")
    TextureTransform bbs$getTextureTransform();

    @Accessor("outlineMode")
    RenderSetup.OutlineMode bbs$getOutlineMode();
}
