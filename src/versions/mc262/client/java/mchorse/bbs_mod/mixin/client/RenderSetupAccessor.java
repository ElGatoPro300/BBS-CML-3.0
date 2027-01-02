package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.TextureTransform;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import java.util.Map;

/** Exposes the per-layer transforms vanilla applies when a render type draws. */
@Mixin(RenderSetup.class)
public interface RenderSetupAccessor
{
    @Invoker("<init>")
    static RenderSetup bbs$create(
        RenderPipeline pipeline, Map<String, ?> textures, boolean useLightmap, boolean useOverlay, LayeringTransform layering, OutputTarget target, TextureTransform textureTransform,
        RenderSetup.OutlineProperty outlineMode, boolean crumbling, boolean translucent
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
    LayeringTransform bbs$getLayeringTransform();

    @Accessor("outputTarget")
    OutputTarget bbs$getTarget();

    @Accessor("textureTransform")
    TextureTransform bbs$getTextureTransform();

    @Accessor("outlineProperty")
    RenderSetup.OutlineProperty bbs$getOutlineMode();
}
