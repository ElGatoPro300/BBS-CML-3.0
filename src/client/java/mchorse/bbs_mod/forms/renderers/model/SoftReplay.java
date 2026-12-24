package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.soft.SoftTextureState;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.rendering.soft.SoftFaceMode;
import mchorse.bbs_mod.rendering.soft.SoftFacePolicy;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.VertexSorter;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.util.function.UnaryOperator;

/**
 * What the live path had set when it would have drawn a model: textures, faces, lightmap and overlay. A deferred
 * mesh draw replays it, so the cubic and the BOBJ soft draws share one way of putting the state back.
 */
record SoftReplay(SoftTextureState textures, SoftFaceMode faces, boolean flipWinding, boolean modelCulling, boolean writesDepth, boolean postComposite, boolean whole)
{
    /** The replay that is running, or {@code null} while a mesh is drawn live. */
    private static SoftReplay current;

    /** Whether the pass that is running is the second one of a form replayed once per pass (see {@link #replay}): it draws the surfaces and their glint only. */
    private static boolean surfacesOnly;

    /** Whether a mesh draw is being replayed from a queue (later than the draw of the form, in the order of the queue). */
    static boolean isSurfacesOnly()
    {
        return surfacesOnly;
    }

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

    /**
     * Whether the draw that is running does what the live path does: the whole form in one draw whose body writes depth (a BOBJ model, which is one skinned mesh and one entry). The glow of the
     * outline before the body, its depth after the body and the redraws that cover it then go inside the draw, as they do live; the pieces of a cubic form are sorted one by one and leave them
     * to the queue.
     */
    static boolean drawsLive()
    {
        return current == null || current.whole && current.writesDepth;
    }

    /**
     * Whether the outlines that show over the body are drawn after the body of this mesh draw (see {@link ModelFormCubeShells}): it has written its depth and nothing of the form is drawn over them
     * later. A form replayed once per pass has them in the last one, and the pieces that leave depth alone after the depth stamp.
     */
    static boolean drawsOverBody()
    {
        return current == null || current.writesDepth && (surfacesOnly || !(current.whole && current.faces == SoftFaceMode.TWO_SIDED));
    }

    /** Whether the replay that is running is of the queue that is drawn after the shader pack composed the frame (No shading). */
    static boolean isPostComposite()
    {
        return current != null && current.postComposite;
    }

    /** The same replay, for a body that writes depth or leaves it alone. */
    SoftReplay depth(boolean writes)
    {
        return new SoftReplay(this.textures, this.faces, this.flipWinding, this.modelCulling, writes, this.postComposite, this.whole);
    }

    /** The same replay, for a form that is one entry and writes depth with its body (see {@link #drawsLive}). */
    SoftReplay asWhole()
    {
        return new SoftReplay(this.textures, this.faces, this.flipWinding, this.modelCulling, this.writesDepth, this.postComposite, true);
    }

    /** The same replay, for the queue drawn after the shader pack composed the frame. */
    SoftReplay post(boolean post)
    {
        return new SoftReplay(this.textures, this.faces, this.flipWinding, this.modelCulling, this.writesDepth, post, this.whole);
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

        return new SoftReplay(SoftTextureState.capture(), faces, flip, model.culling, true, false, false);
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
        else if (this.faces == SoftFaceMode.TWO_SIDED && this.whole && this.writesDepth)
        {
            /* A soft form in one entry that writes depth (a BOBJ model), two-sided: the far faces with everything the draw does (the outline, its depth and glow, the body and its glint), then the
             * near faces with the surfaces and their glint only. The glint of the far faces is drawn before the near faces of the body, which let through what their opacity says (see below); the depth
             * the far faces left does not hide it, it is behind the near faces that are drawn after */
            PassState state = PassState.capture();

            mesh.wrap((geometry) -> () -> SoftFaceReplay.single(true, this.flipWinding, geometry)).run();
            /* What the far pass left set (the matrices a pass of the glint or of the outline changed, the depth and the blend) is put back: the second pass is the entry again, as the queue made it */
            state.restore();
            /* The textures the far pass left bound (the glint, the silhouette) are not the ones of the form: the second pass reads the texture of the form from the slot 0 (the mask by alpha of its
             * glint, in the own program) when it starts, so it gets the state of the replay again, as the first pass had it */
            this.prepare();
            surfacesOnly = true;

            try
            {
                mesh.wrap((geometry) -> () -> SoftFaceReplay.single(false, this.flipWinding, geometry)).run();
            }
            finally
            {
                surfacesOnly = false;
            }
        }
        else if (this.faces == SoftFaceMode.TWO_SIDED && !this.writesDepth)
        {
            /* A piece of a soft form (it leaves depth alone): each pass is the whole draw of the piece, the body and then the glint of those faces. The far faces first, so the glint of the far
             * faces is under the near faces of the body, which let through what their opacity says; drawn after both passes of the body it came over the near faces, as bright as theirs */
            mesh.wrap((geometry) -> () -> SoftFaceReplay.single(true, this.flipWinding, geometry)).run();
            mesh.wrap((geometry) -> () -> SoftFaceReplay.single(false, this.flipWinding, geometry)).run();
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

    /** The matrices and the state of depth and blend that the queue gave the entry: put back before the second pass of a form drawn once per pass. */
    private record PassState(Matrix4f modelView, Matrix4f projection, boolean depthMask, int depthFunc, boolean blend, int[] blendFunc)
    {
        static PassState capture()
        {
            return new PassState(new Matrix4f(RenderSystem.getModelViewMatrix()), new Matrix4f(RenderSystem.getProjectionMatrix()), GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK), GL11.glGetInteger(GL11.GL_DEPTH_FUNC),
                GL11.glIsEnabled(GL11.GL_BLEND), new int[] {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)});
        }

        void restore()
        {
            RenderSystem.getModelViewStack().peek().getPositionMatrix().set(this.modelView);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(this.projection, VertexSorter.BY_Z);
            RenderSystem.depthMask(this.depthMask);
            RenderSystem.depthFunc(this.depthFunc);

            if (this.blend)
            {
                RenderSystem.enableBlend();
            }
            else
            {
                RenderSystem.disableBlend();
            }

            RenderSystem.blendFuncSeparate(this.blendFunc[0], this.blendFunc[1], this.blendFunc[2], this.blendFunc[3]);
        }
    }

    private void prepare()
    {
        this.textures.apply();

        MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager().enable();
        MinecraftClient.getInstance().gameRenderer.getOverlayTexture().setupOverlayColor();
    }
}
