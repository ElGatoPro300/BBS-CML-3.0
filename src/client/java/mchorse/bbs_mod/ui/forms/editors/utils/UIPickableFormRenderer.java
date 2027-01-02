package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.client.events.EditorViewportEvents;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.FramebufferLookAtState;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.modifiers.motion.LiveMotion;
import mchorse.bbs_mod.modifiers.motion.MotionBakes;
import mchorse.bbs_mod.modifiers.trail.CopyPreviewRenderer;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.film.path.PathDrawTool;
import mchorse.bbs_mod.ui.forms.editors.UIFormEditor;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoInteraction;
import mchorse.bbs_mod.ui.utils.GizmoViewport;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.Pair;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.function.IntSupplier;
import java.util.function.Supplier;

public class UIPickableFormRenderer extends UIFormRenderer implements GizmoViewport
{
    public UIFormEditor formEditor;

    private boolean update;

    private StencilFormFramebuffer stencil = new StencilFormFramebuffer();
    private StencilMap stencilMap = new StencilMap();

    private final GizmoInteraction gizmo = new GizmoInteraction(this);
    private final PathDrawTool pathTool;
    private boolean measuringPose;

    private IEntity target;
    private IntSupplier previewLight;
    private Supplier<Boolean> renderForm;
    /** When set, controls mesh/grid draw separately from gizmos (model-block F7). */
    private Supplier<Boolean> renderFormMesh;
    private IFormPreviewScene previewScene;
    private boolean previousGrid;

    public UIPickableFormRenderer(UIFormEditor formEditor)
    {
        this.formEditor = formEditor;
        this.pathTool = new PathDrawTool(new FormPathDrawHost(formEditor));
    }

    public void updatable()
    {
        this.update = true;
    }

    public void setPreviewScene(IFormPreviewScene scene)
    {
        if (this.previewScene == null) this.previousGrid = this.grid;
        this.previewScene = scene;
        this.grid = scene == null ? this.previousGrid : false;
        this.stencil.clearPicking();
        if (this.hasParent()) this.resize();
    }

    public boolean hasPreviewScene()
    {
        return this.previewScene != null;
    }

    private IFormPreviewScene activeScene()
    {
        return this.previewScene != null && this.previewScene.supports(this.form) ? this.previewScene : null;
    }

    @Override
    public void setupPosition()
    {
        IFormPreviewScene scene = this.activeScene();
        if (scene == null) super.setupPosition();
        else scene.setupCamera(this);
    }

    @Override
    protected void processInputs(UIContext context)
    {
        if (this.activeScene() == null) super.processInputs(context);
        else this.dragging = 0;
    }

    /** Runs something with the matrices of the pose alone, see {@link MatrixCache#unsolved}. */
    public void measurePose(Runnable measure)
    {
        this.measuringPose = true;

        try
        {
            measure.run();
        }
        finally
        {
            this.measuringPose = false;
        }
    }

    public MatrixCache collectMatrices(Form root, float transition)
    {
        IFormPreviewScene scene = this.activeScene();

        if (scene == null && this.measuringPose)
        {
            return FormUtilsClient.collectPosedMatrices(root, this.getTargetEntity(), transition);
        }

        return scene == null ? FormUtilsClient.collectMatrices(root, this.getTargetEntity(), transition)
            : scene.collectMatrices(root, this.getTargetEntity(), transition);
    }

    private void drawPreview(FormRenderingContext context)
    {
        IFormPreviewScene scene = this.activeScene();
        if (scene == null) FormUtilsClient.render(this.form, context);
        else scene.render(this.form, context);
    }

    public StencilFormFramebuffer getStencil()
    {
        return this.stencil;
    }

    public void setRenderForm(Supplier<Boolean> renderForm)
    {
        this.renderForm = renderForm;
    }

    /**
     * Optional override for whether the form mesh itself is drawn in the UI preview.
     * When null, follows {@link #isPreviewVisible()}. Model-block F7 uses this so gizmos
     * and bone picking can stay active without double-drawing the model over the world.
     */
    public void setRenderFormMesh(Supplier<Boolean> renderFormMesh)
    {
        this.renderFormMesh = renderFormMesh;
    }

    private boolean isPreviewVisible()
    {
        return this.renderForm == null || this.renderForm.get();
    }

    private boolean shouldRenderFormMesh()
    {
        if (this.renderFormMesh != null)
        {
            return this.renderFormMesh.get();
        }

        return this.isPreviewVisible();
    }

    public IEntity getTargetEntity()
    {
        return this.target == null ? this.entity : this.target;
    }

    public void setTarget(IEntity target)
    {
        this.target = target;
    }

    @Override
    public float getPreviewTransition(UIContext context)
    {
        return this.target == null ? super.getPreviewTransition(context) : context.getTransition();
    }

    @Override
    public float getPreviewTick(UIContext context)
    {
        return this.target == null ? super.getPreviewTick(context) : this.target.getAge() + this.getPreviewTransition(context);
    }

    /** Optional live lighting source for previews whose target has no world position. */
    public void setPreviewLight(IntSupplier previewLight)
    {
        this.previewLight = previewLight;
    }

    private void ensureFramebuffer()
    {
        try (RenderPassState state = new RenderPassState())
        {
            this.stencil.setup(Link.bbs("stencil_form"));
            this.stencil.resizeGUI(this.area.w, this.area.h);
        }
    }

    @Override
    public void resize()
    {
        super.resize();

        this.ensureFramebuffer();
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (EditorViewportEvents.FORM_MOUSE_CLICKED.invoker().onMouse(this, context))
        {
            return true;
        }

        if (this.pathTool.isActive())
        {
            return this.area.isInside(context) && this.pathTool.mouseClicked(context) || super.subMouseClicked(context);
        }

        if (this.formEditor.clickViewport(context, this.stencil))
        {
            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        if (EditorViewportEvents.FORM_MOUSE_RELEASED.invoker().onMouse(this, context))
        {
            return true;
        }

        if (this.pathTool.isActive())
        {
            this.pathTool.mouseReleased(context);
        }
        else if (this.gizmo.mouseReleased(context))
        {
            return true;
        }

        return super.subMouseReleased(context);
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (context.isPressed(InputCodes.KEY_ESCAPE) && this.pathTool.isActive())
        {
            this.pathTool.stop();

            return true;
        }

        return super.subKeyPressed(context);
    }

    /** Draws the path that is edited. While it is on, the clicks are its own and there is no gizmo. */
    public PathDrawTool getPathTool()
    {
        return this.pathTool;
    }

    public GizmoInteraction getGizmoInteraction()
    {
        return this.gizmo;
    }

    @Override
    public StencilFormFramebuffer getGizmoStencil()
    {
        return this.stencil;
    }

    @Override
    public Matrix4f getGizmoProjection()
    {
        return DepthConvention.fromClassic(this.camera.projection);
    }

    @Override
    public Area getGizmoArea()
    {
        return this.area;
    }

    @Override
    public Area getFreeArea()
    {
        return this.formEditor.sidebars.getPreviewArea();
    }

    @Override
    public boolean startGizmo(UIContext context, int stencilIndex)
    {
        return this.formEditor.startGizmo(context, stencilIndex);
    }

    @Override
    public Grip getGrip(Form form, String bone)
    {
        return this.formEditor.gizmo.getGrip(form, bone);
    }

    @Override
    public void pickGizmoForm(UIContext context, Form form, String bone)
    {
        this.formEditor.pickFormFromRenderer(new Pair<>(form, bone));
    }

    @Override
    protected void renderUserModel(UIContext context)
    {
        if (this.form == null)
        {
            return;
        }

        if (!this.isPreviewVisible())
        {
            this.stencil.clearPicking();

            return;
        }

        this.formEditor.preFormRender(context, this.form);

        IEntity previewEntity = this.target == null ? this.entity : this.target;
        int previewLight = this.previewLight == null
            ? BBSRendering.resolveEntityBlockLight(previewEntity, LightTexture.pack(15, 15))
            : this.previewLight.getAsInt();
        /* F7 / world mesh on: seed world stack like ENTITY (player/block pose) and match
         * Framebuffer look-at to the live world draw. Orbit mesh-only keeps PREVIEW. */
        boolean worldAlignedGizmos = !this.shouldRenderFormMesh();
        FormRenderType previewType = worldAlignedGizmos ? FormRenderType.ENTITY : FormRenderType.PREVIEW;

        FormRenderingContext formContext = new FormRenderingContext()
            .set(previewType, previewEntity, GuiMatrices.space(context.batcher.getContext()), previewLight, OverlayTexture.NO_OVERLAY, this.getPreviewTransition(context))
            .camera(this.camera)
            .previewTick(this.formEditor.getPreviewTick(context))
            .modelRenderer()
            .equipment(BBSSettings.previewEquipment.get());

        if (worldAlignedGizmos)
        {
            formContext.matchWorldLookAt();
        }
        else
        {
            /* The gizmos resolve the look-at of a framebuffer form with the camera of the editor before a world draw has sampled it */
            FramebufferLookAtState.bindPreviewCamera(this.camera);
        }

        try
        {
            this.renderPickablePreview(context, formContext);
        }
        finally
        {
            FramebufferLookAtState.unbindPreviewCamera();
        }

        EditorViewportEvents.FORM_FRAME.invoker().onFrame(this, context);
    }

    private void renderPickablePreview(UIContext context, FormRenderingContext formContext)
    {
        if (this.shouldRenderFormMesh())
        {
            /* Translucent parts are drawn back to front over the rest, as in the world; the picking pass below stays live */
            try (SoftTransparency.PreviewScope scope = BBSModClient.getSoftTransparency().openPreview())
            {
                CopyPreviewRenderer.renderCopies(this.form, formContext);
                LiveMotion.beginPreview(this.form);
                this.drawPreview(formContext);
            }
            finally
            {
                MotionBakes.end(this.form);
            }

            if (this.form.hitbox.get())
            {
                this.renderFormHitbox(context);
            }
        }

        Gizmo.INSTANCE.setViewportHeight(this.area.h);

        /* Hover from last frame's sphere + stencil so the frosted ball lights this frame. */
        this.gizmo.updateSphereHover(context);

        boolean drawing = this.pathTool.isActive();

        if (!drawing)
        {
            this.renderAxes(context);
        }

        if (this.area.isInside(context) && !drawing)
        {
            try (RenderPassState state = new RenderPassState())
            {
                GlState.disableScissor();
                this.stencilMap.setup();
                this.stencil.apply();
                this.drawPreview(formContext.stencilMap(this.stencilMap));
                StencilFormFramebuffer.rebindActive();
                Matrix4f matrix = this.formEditor.getOrigin(context.getTransition());
                PoseStack stack = GuiMatrices.space(context.render.batcher.getContext());
                stack.pushPose();
                try
                {
                    if (matrix != null) MatrixStackUtils.multiply(stack, MatrixStackUtils.stripScale(matrix));
                    Gizmo.INSTANCE.reorientForSpace(stack, this.formEditor.getGizmoSpace(), this.camera.view, this.getSceneAxes());
                    if (!UIBaseMenu.isHideGizmoHeld()) Gizmo.INSTANCE.renderStencil(stack);
                }
                finally
                {
                    stack.popPose();
                }
                this.stencil.pickGUI(context, this.area, BBSSettings.gizmoHoverTolerance.get(), Gizmo.STENCIL_MAX);
                this.stencil.unbind(this.stencilMap);
            }
        }
        else
        {
            this.stencil.clearPicking();
        }

        this.gizmo.update(context);
    }

    private void renderAxes(UIContext context)
    {
        Matrix4f matrix = this.formEditor.getOrigin(context.getTransition());
        PoseStack stack = GuiMatrices.space(context.render.batcher.getContext());

        stack.pushPose();

        if (matrix != null)
        {
            MatrixStackUtils.multiply(stack, MatrixStackUtils.stripScale(matrix));
        }

        Gizmo.INSTANCE.reorientForSpace(stack, this.formEditor.getGizmoSpace(), this.camera.view, this.getSceneAxes());

        if (UIBaseMenu.shouldRenderAxes())
        {
            GlState.disableDepthTest();
            Gizmo.INSTANCE.render(stack);
            GlState.enableDepthTest();
        }

        stack.popPose();
    }

    private void renderFormHitbox(UIContext context)
    {
        float hitboxW = this.form.hitboxWidth.get();
        float hitboxH = this.form.hitboxHeight.get();
        float eyeHeight = hitboxH * this.form.hitboxEyeHeight.get();

        /* Draw look vector */
        final float thickness = 0.01F;
        Draw.renderBox(GuiMatrices.space(context.batcher.getContext()), -thickness, -thickness + eyeHeight, -thickness, thickness, thickness, 2F, 1F, 0F, 0F);

        /* Draw hitbox */
        Draw.renderBox(GuiMatrices.space(context.batcher.getContext()), -hitboxW / 2, 0, -hitboxW / 2, hitboxW, hitboxH, hitboxW);
    }

    @Override
    protected void update()
    {
        super.update();

        /* Live model blocks already update this same form through ModelProperties. */
        if (this.target == null && this.update && this.form != null && !Gizmo.INSTANCE.isMoving())
        {
            this.form.update(this.entity);
        }
    }

    @Override
    public void render(UIContext context)
    {
        if (this.activeScene() != null)
        {
            Area preview = this.formEditor.sidebars.getPreviewArea();
            if (this.area.w != preview.w || this.area.h != preview.h)
            {
                try (RenderPassState state = new RenderPassState())
                {
                    this.stencil.resizeGUI(preview.w, preview.h);
                }
            }
            this.area.set(preview.x, preview.y, preview.w, preview.h);
        }
        super.render(context);

        if (this.pathTool.isActive())
        {
            context.batcher.clip(this.area, context);
            this.pathTool.render(context, this.getFreeArea());
            context.batcher.unclip(context);

            return;
        }

        this.gizmo.renderSphereHighlight(context);
        this.gizmo.renderReadout(context);

        if (!this.stencil.hasPicked())
        {
            return;
        }

        Pair<Form, String> pair = this.stencil.getPicked();

        this.stencil.renderPreview(context, this.area);

        /* The values of what is being moved are there then */
        if (pair != null && pair.a != null && !Gizmo.INSTANCE.isMoving())
        {
            String label = pair.a.getFormIdOrName();

            if (!pair.b.isEmpty())
            {
                label += " - " + pair.b;
            }

            context.batcher.textCard(label, context.mouseX + 12, context.mouseY + 8);
        }
    }

    @Override
    protected void renderGrid(UIContext context)
    {
        if (this.shouldRenderFormMesh())
        {
            super.renderGrid(context);
        }
    }
}
