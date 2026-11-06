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

import java.util.function.UnaryOperator;

/**
 * What the live path had set when it would have drawn a model: textures, faces, lightmap and overlay. A deferred
 * mesh draw replays it, so the cubic and the BOBJ soft draws share one way of putting the state back.
 */
record SoftReplay(SoftTextureState textures, SoftFaceMode faces, boolean flipWinding, boolean modelCulling, boolean writesDepth, boolean postComposite)
{
    /** The replay that is running, or {@code null} while a mesh is drawn live. */
    private static SoftReplay current;

    /** Whether a mesh draw is being replayed from a queue (later than the draw of the form, in the order of the queue). */
    static boolean isReplaying()
    {
        return current != null;
    }

    /**
     * Whether the outline (Geometry) is drawn inside this mesh draw, before its body: always live, and in a replay whose body writes
     * depth, which hides the inside of the shell. A replay that leaves depth alone has the shell drawn once after the depth stamp.
     */
    static boolean drawsShell()
    {
        return current == null || current.writesDepth;
    }

    /** Whether the replay that is running is of the queue that is drawn after the shader pack composed the frame (No shading). */
    static boolean isPostComposite()
    {
        return current != null && current.postComposite;
    }

    /** The same replay, for a body that writes depth or leaves it alone. */
    SoftReplay depth(boolean writes)
    {
        return new SoftReplay(this.textures, this.faces, this.flipWinding, this.modelCulling, writes, this.postComposite);
    }

    /** The same replay, for the queue drawn after the shader pack composed the frame. */
    SoftReplay post(boolean post)
    {
        return new SoftReplay(this.textures, this.faces, this.flipWinding, this.modelCulling, this.writesDepth, post);
    }

    /**
     * @param soft whether the faces follow the soft policy (back faces first when the setting asks for it);
     *             otherwise the draw keeps the culling of the model, as the live path does
     */
    static SoftReplay of(ModelInstance model, MatrixStack stack, boolean soft)
    {
        return of(model, stack, soft, false);
    }

    /** @param cameraInside whether the camera is inside the piece drawn: a one-sided draw then shows its faces from within */
    static SoftReplay of(ModelInstance model, MatrixStack stack, boolean soft, boolean cameraInside)
    {
        boolean backfaces = BBSSettings.softTransparencyBackfaces == null || BBSSettings.softTransparencyBackfaces.get();
        SoftFaceMode faces = soft ? SoftFacePolicy.decide(BBSRendering.isIrisShadersEnabled(), backfaces, model.culling, cameraInside) : null;
        boolean flip = SoftFaceReplay.flipsWinding(RenderSystem.getModelViewMatrix(), stack.peek().getPositionMatrix());

        return new SoftReplay(SoftTextureState.capture(), faces, flip, model.culling, true, false);
    }

    void run(ModelFormSoftDraw.MeshDraw mesh)
    {
        this.run(mesh, null);
    }

    /**
     * @param insidePass restricts the geometry to the parts the camera is inside of, which are drawn first with their
     *                   back faces only when the draw is one-sided; {@code null} for none
     */
    void run(ModelFormSoftDraw.MeshDraw mesh, UnaryOperator<Runnable> insidePass)
    {
        SoftReplay previous = current;

        current = this;

        try
        {
            this.replay(mesh, insidePass);
        }
        finally
        {
            current = previous;
        }
    }

    private void replay(ModelFormSoftDraw.MeshDraw mesh, UnaryOperator<Runnable> insidePass)
    {
        this.prepare();

        /* Only the geometry is drawn once per face pass; the colour effects around it run once. */
        if (this.faces == null)
        {
            mesh.wrap((geometry) -> () -> SoftFaceReplay.runPlain(this.modelCulling, geometry)).run();
        }
        else if (insidePass != null && this.faces == SoftFaceMode.ONE_SIDED)
        {
            mesh.wrap((geometry) -> () ->
            {
                SoftFaceReplay.runBack(this.flipWinding, insidePass.apply(geometry));
                SoftFaceReplay.run(this.faces, this.flipWinding, geometry);
            }).run();
        }
        else
        {
            mesh.wrap((geometry) -> () -> SoftFaceReplay.run(this.faces, this.flipWinding, geometry)).run();
        }
    }

    /** A draw that is not a mesh of the form (the outline of a form sorted in pieces), with the state of the queue put as for a mesh. */
    void runPlain(Runnable draw)
    {
        this.prepare();
        draw.run();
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
