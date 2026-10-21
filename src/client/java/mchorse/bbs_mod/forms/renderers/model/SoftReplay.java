package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftTextureState;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.rendering.soft.SoftFaceMode;
import mchorse.bbs_mod.rendering.soft.SoftFacePolicy;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * What the live path had set when it would have drawn a model: textures, faces, lightmap and overlay. A deferred
 * mesh draw replays it, so the cubic and the BOBJ soft draws share one way of putting the state back.
 */
record SoftReplay(SoftTextureState textures, SoftFaceMode faces, boolean flipWinding, boolean modelCulling)
{
    /**
     * @param soft whether the faces follow the soft policy (back faces first when the setting asks for it);
     *             otherwise the draw keeps the culling of the model, as the live path does
     */
    static SoftReplay of(ModelInstance model, MatrixStack stack, boolean soft)
    {
        boolean backfaces = BBSSettings.softTransparencyBackfaces == null || BBSSettings.softTransparencyBackfaces.get();
        SoftFaceMode faces = soft ? SoftFacePolicy.decide(BBSRendering.isIrisShadersEnabled(), backfaces, model.culling) : null;
        boolean flip = SoftFaceReplay.flipsWinding(RenderSystem.getModelViewMatrix(), stack.peek().getPositionMatrix());

        return new SoftReplay(SoftTextureState.capture(), faces, flip, model.culling);
    }

    void run(ModelFormSoftDraw.MeshDraw mesh)
    {
        this.prepare();

        /* Only the geometry is drawn once per face pass; the colour effects around it run once. */
        if (this.faces == null)
        {
            mesh.wrap((geometry) -> () -> SoftFaceReplay.runPlain(this.modelCulling, geometry)).run();
        }
        else
        {
            mesh.wrap((geometry) -> () -> SoftFaceReplay.run(this.faces, this.flipWinding, geometry)).run();
        }
    }

    /** The depth-only stamp: no colour, one-sided. */
    void runStamp(Runnable mesh)
    {
        this.prepare();

        RenderSystem.colorMask(false, false, false, false);

        try
        {
            SoftFaceReplay.run(SoftFaceMode.ONE_SIDED, this.flipWinding, mesh);
        }
        finally
        {
            RenderSystem.colorMask(true, true, true, true);
        }
    }

    private void prepare()
    {
        this.textures.apply();

        MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager().enable();
        MinecraftClient.getInstance().gameRenderer.getOverlayTexture().setupOverlayColor();
    }
}
