package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.TextureTransform;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import java.util.Map;
import java.util.function.Function;

/** Exposes the per-layer transforms vanilla applies when a render type draws. */
@Mixin(RenderSetup.class)
public interface RenderSetupAccessor
{
    @Invoker("<init>")
    static RenderSetup bbs$create(
        Function<OitStage, RenderPipeline> pipelines, Map<String, ?> textures, boolean useLightmap, boolean useOverlay, LayeringTransform layering, TextureTransform textureTransform,
        RenderSetup.OutlineProperty outlineMode, String outlineTexture, boolean crumbling, boolean translucent, boolean solidPhase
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

    @Accessor("outlineTextureName")
    String bbs$getOutlineTexture();

    @Accessor("textureTransform")
    TextureTransform bbs$getTextureTransform();

    @Accessor("outlineProperty")
    RenderSetup.OutlineProperty bbs$getOutlineMode();
}
