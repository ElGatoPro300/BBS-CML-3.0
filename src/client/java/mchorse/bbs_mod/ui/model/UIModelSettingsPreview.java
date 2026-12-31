package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.soft.SoftTransparency;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.animation.Animator;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.models.editor.ModelSettings;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.forms.editors.utils.UIFormRenderer;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.UIModelRenderer;
import mchorse.bbs_mod.ui.utils.UIGizmoToolbar;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.LinkedHashMap;
import java.util.Map;

/** Reuses the form draw pipeline with private config state and shared, borrowed geometry. */
public final class UIModelSettingsPreview extends UIFormRenderer
{
    private final UIGizmoToolbar geometryToolbar = new UIGizmoToolbar();
    private ModelSettings settings;
    private UIModelGeometryEditor geometry;
    private ModelInstance source;
    private ModelInstance preview;
    private boolean dirty;
    private boolean firstPerson;
    private boolean offHand;
    private boolean walking;
    private String animationRole;
    private final Camera orbitCamera = new Camera();
    /** How the scene is placed around what is not in a space of its own, see {@link #placeScene}. */
    private Matrix4f orbitTransform = new Matrix4f();
    private final Vector3f testAngle = new Vector3f();
    private String testBone = "";

    UIModelSettingsPreview()
    {
        this.geometryToolbar.relative(this).x(8).y(8);
        this.geometryToolbar.setVisible(false);
        this.add(this.geometryToolbar);
    }

    void setGeometry(UIModelGeometryEditor geometry)
    {
        this.geometry = geometry;
        this.geometryToolbar.setVisible(geometry != null);
        this.placeScene();
        this.dirty();
    }

    Link texture()
    {
        if (this.settings != null && this.settings.texture.get() != null) return this.settings.texture.get();
        return this.source == null ? null : this.source.texture;
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.geometry != null && this.geometry.viewport.clicked(context)) return true;
        return super.subMouseClicked(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        if (this.geometry != null) this.geometry.viewport.released(context);
        return super.subMouseReleased(context);
    }

    void previewAction(String role)
    {
        this.animationRole = role;
        this.applyPreviewAction();
    }

    private void applyPreviewAction()
    {
        if (this.form == null) return;
        ModelFormRenderer renderer = (ModelFormRenderer) FormUtilsClient.getRenderer(this.form);
        boolean procedural = this.settings != null && this.settings.procedural.get() && this.animationRole == null;
        if (this.preview != null && this.preview.procedural != procedural)
        {
            this.preview.procedural = procedural;
            renderer.resetAnimator();
        }
        renderer.ensureAnimator(0F);
        if (renderer.getAnimator() instanceof Animator animator)
        {
            animator.preview(this.animationRole);
        }
    }

    void setWalking(boolean walking)
    {
        this.walking = walking;
    }

    boolean isWalking()
    {
        return this.walking;
    }

    /** Not for the first person, which has a view of its own. */
    @Override
    public void copyView(UIModelRenderer view)
    {
        super.copyView(view);

        this.orbitTransform = this.getTransform();
        this.placeScene();
    }

    /** The hands and the geometry are in a space of their own: what is clicked and dragged there is measured in it. */
    private void placeScene()
    {
        this.setTransform(this.firstPerson || this.geometry != null ? new Matrix4f() : this.orbitTransform);
    }

    void setFirstPerson(boolean enabled, boolean offHand)
    {
        if (enabled != this.firstPerson)
        {
            if (enabled)
            {
                this.orbitCamera.copy(this.camera);
                this.camera.setFov(70F);
                this.camera.near = 0.05F;
            }
            else
            {
                this.camera.copy(this.orbitCamera);
            }
        }
        this.firstPerson = enabled;
        this.placeScene();
        this.offHand = offHand;
        this.grid = !enabled;
    }

    @Override
    public void setupPosition()
    {
        if (this.firstPerson)
        {
            this.camera.position.set(0D, 0D, 0D);
            this.camera.rotation.set(0F, 0F, 0F);
        }
        else
        {
            super.setupPosition();
        }
    }

    @Override
    protected void update()
    {
        this.entity.setPosition(this.entity.getX() + (this.walking ? 0.08D : 0D), this.entity.getY(), this.entity.getZ());
        super.update();
        if (this.form != null) ((ModelFormRenderer) FormUtilsClient.getRenderer(this.form)).tick(this.entity);
    }

    @Override
    protected int getPreviewLight()
    {
        /* This studio needs a world for animation, but its lighting must stay independent of that world. */
        return LightmapTextureManager.pack(15, 15);
    }

    @Override
    protected void renderUserModel(UIContext context)
    {
        float[] color = RenderSystem.getShaderColor().clone();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        /* Translucent parts are drawn back to front over the rest, as in the world (the first person arm included) */
        try (SoftTransparency.PreviewScope scope = BBSModClient.getSoftTransparency().openPreview())
        {
            this.renderPreviewModel(context);
        }
        finally
        {
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
        }
    }

    private void renderPreviewModel(UIContext context)
    {
        if (this.geometry != null)
        {
            this.geometry.viewport.render(context, context.batcher.getContext().getMatrices());
            return;
        }
        if (this.preview == null || this.form == null)
        {
            return;
        }
        if (!this.preview.isVAORendered() && BBSShaders.getModel().getUniform("NormalMat") != null)
        {
            /* CPU vertices already carry normals transformed into the preview's view space. */
            BBSShaders.getModel().getUniform("NormalMat").set(new Matrix3f());
        }
        if (!this.firstPerson)
        {
            super.renderUserModel(context);
            return;
        }
        ModelFormRenderer renderer = (ModelFormRenderer) FormUtilsClient.getRenderer(this.form);
        renderer.ensureAnimator(this.getPreviewTransition(context));
        MatrixStack stack = context.batcher.getContext().getMatrices();
        Map<ModelGroup, Boolean> visibility = new LinkedHashMap<>();
        for (ModelGroup group : this.preview.model.getAllGroups())
        {
            visibility.put(group, group.visible);
        }
        stack.push();
        try
        {
            float side = this.offHand ? -1F : 1F;
            /* Vanilla's resting arm frame, independent of the orbit camera. */
            stack.translate(side * 0.64F, -0.6F, -0.72F);
            stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 45F));
            stack.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 120F));
            stack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(200F));
            stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -135F));
            stack.translate(side * 0.32F, 0.0F, 0.0F);
            renderer.renderArm(stack, LightmapTextureManager.pack(15, 15), MinecraftClient.getInstance().player,
                this.offHand ? Hand.OFF_HAND : Hand.MAIN_HAND);
        }
        finally
        {
            stack.pop();
            visibility.forEach((group, visible) -> group.visible = visible);
        }
    }

    /** Adds an angle to the bend of a bone in this preview only. */
    void testBend(String bone, Vector3f angle)
    {
        this.testBone = bone;
        this.testAngle.set(angle);
    }

    private void applyTestBend()
    {
        ModelGroup group = this.preview.model instanceof Model cubic ? cubic.getGroup(this.testBone) : null;

        if (group != null && group.joint != null && this.testAngle.lengthSquared() > 0F)
        {
            group.joint = group.joint.copy();
            group.joint.rest.add(this.testAngle);
        }
    }

    void setSettings(ModelSettings settings)
    {
        this.clock.reset();
        this.settings = settings;
        this.source = null;
        this.preview = null;
        this.form = null;
        this.dirty = true;
    }

    void dirty()
    {
        this.dirty = true;
    }

    ModelInstance model()
    {
        return this.source;
    }

    @Override
    public void render(UIContext context)
    {
        /* Vanilla's procedural animator requires a client world, including in UI previews. */
        this.entity.setWorld(MinecraftClient.getInstance().world);
        ModelInstance current = this.settings == null ? null : BBSModClient.getModels().getModel(this.settings.getId());
        if (current != this.source || this.dirty)
        {
            if (current != this.source)
            {
                this.clock.reset();
            }
            this.source = current;
            this.dirty = false;
            this.preview = null;
            this.form = null;
            if (current != null)
            {
                this.preview = new ModelInstance(current.id, current.model, current.animations, current.texture);
                this.preview.animationController = current.animationController;
                this.preview.materialTextures = current.materialTextures;
                this.preview.materialDefaults = current.materialDefaults;
                this.preview.materialNames = current.materialNames;
                this.preview.materialOwners = current.materialOwners;
                this.preview.applyConfig(this.settings.toData().asMap());
                this.preview.borrowLimbMeshes(current);
                /* Borrow the loaded buffers without taking ownership or forcing a different draw path. */
                if (!this.preview.onCpu)
                {
                    this.preview.getVaos().putAll(current.getVaos());
                }
                ModelForm form = new ModelForm();
                form.model.set(current.id);
                form.setRenderer(new ModelFormRenderer(form)
                {
                    @Override
                    public ModelInstance getModel()
                    {
                        return UIModelSettingsPreview.this.preview;
                    }
                });
                this.form = form;
                this.applyPreviewAction();
            }
        }
        /* Model setup can finish on the render thread after the instance was first published. */
        if (current != null && this.preview != null && !this.preview.onCpu && this.preview.getVaos().size() != current.getVaos().size())
        {
            this.preview.getVaos().clear();
            this.preview.getVaos().putAll(current.getVaos());
        }
        /* The bones are shared with the world: the bends of the edited settings are on them only during the preview */
        if (this.preview != null)
        {
            this.preview.applyBends();
            this.applyTestBend();
        }
        try
        {
            super.render(context);
        }
        finally
        {
            if (current != null)
            {
                current.applyBends();
            }
        }
    }
}
