package mchorse.bbs_mod.ui.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.animation.Animations;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicMatrixRenderer;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.drag.TransformSpace;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.GizmoDrag;
import mchorse.bbs_mod.ui.utils.GizmoInteraction;
import mchorse.bbs_mod.ui.utils.GizmoViewport;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.context.ContextMenuManager;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MatrixStackUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Intersectionf;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

/** Private CPU preview, cube ray picking, selection outlines and shared gizmo integration. */
final class UIModelGeometryViewport implements GizmoViewport
{
    private static final float XRAY_ALPHA = 0.35F;

    private final UIModelGeometryEditor editor;
    private final StencilFormFramebuffer stencil = new StencilFormFramebuffer();
    private final GizmoInteraction interaction = new GizmoInteraction(this);
    private final UIPropTransform controls = new UIPropTransform();
    private final Transform transform = new Transform();
    private final Matrix4f parent = new Matrix4f();
    private Model model;
    private ModelInstance instance;
    private CubicMatrixRenderer frames;
    private long revision = -1L;
    private Object document;
    private boolean gesture;
    private final Vector3f originalSize = new Vector3f();
    private final Vector3f originalPosition = new Vector3f();
    private final Vector3f originalPivot = new Vector3f();
    private Mode mode = Mode.TEXTURED;
    private boolean snap;
    /** The grid of the movement and of the size, in pixels, and the step of the turn, in degrees. */
    private float positionSnap = 1F;
    private float rotationSnap = 15F;

    /** How the model is drawn: as the game would, as the box of every cube, or both with the model see through. */
    enum Mode
    {
        TEXTURED(UIKeys.MODELS_GEOMETRY_VIEWPORT_TEXTURED),
        WIREFRAME(UIKeys.MODELS_GEOMETRY_VIEWPORT_WIREFRAME),
        XRAY(UIKeys.MODELS_GEOMETRY_VIEWPORT_XRAY);

        final IKey label;

        Mode(IKey label)
        {
            this.label = label;
        }
    }

    UIModelGeometryViewport(UIModelGeometryEditor editor)
    {
        this.editor = editor;
        this.controls.noUniformScale();
        this.controls.callbacks(() ->
        {
            if (!this.gesture)
            {
                this.editor.session.commands.begin();
                this.gesture = true;
            }
        }, this::applyTransform, () ->
        {
            if (this.gesture)
            {
                this.editor.session.commands.end();
                this.gesture = false;
                this.editor.panel.getContext().defer(this.editor::refill);
            }
        });
    }

    void attach()
    {
        this.controls.setVisible(false);
        this.editor.panel.container().add(this.controls);
    }

    void stop()
    {
        this.interaction.stop();
        this.stencil.clearPicking();
    }

    void selectionChanged()
    {
        this.stop();
        if (!this.editor.editable())
        {
            return;
        }
        MapType element = this.editor.element();
        String position = this.editor.session.cube < 0 ? "origin" : "from";
        this.transform.identity();
        this.transform.translate.set(DataStorageUtils.vector3fFromData(element.getList(position))).div(16F);
        this.transform.rotate.set(DataStorageUtils.vector3fFromData(element.getList("rotate"))).mul((float) (Math.PI / 180D));
        this.originalSize.set(DataStorageUtils.vector3fFromData(element.getList("size")));
        this.originalPosition.set(this.transform.translate).mul(16F);
        String pivot = this.editor.session.cube < 0 ? "pivot" : "origin";
        this.originalPivot.set(DataStorageUtils.vector3fFromData(element.getList(pivot)));
        if (this.editor.session.cube < 0 && !element.has("pivot"))
        {
            this.originalPivot.set(this.originalPosition);
        }
        this.controls.setTransform(this.transform);
    }

    private void applyTransform()
    {
        if (!this.editor.editable())
        {
            return;
        }
        this.editor.session.commands.update(root ->
        {
            MapType bone = root.getMap("model").getMap("groups").getMap(this.editor.session.bone);
            MapType element = this.editor.session.cube < 0 ? bone : bone.getList("cubes").getMap(this.editor.session.cube);
            String key = this.editor.session.cube < 0 ? "origin" : "from";
            boolean snapped = this.snap ^ Window.isShiftPressed();
            Vector3f translated = snapTo(new Vector3f(this.transform.translate).mul(16F), snapped ? this.positionSnap : 0F);
            if (this.editor.session.cube < 0 && !element.has("pivot"))
            {
                element.put("pivot", DataStorageUtils.vector3fToData(this.originalPivot));
            }
            element.put(key, DataStorageUtils.vector3fToData(translated));
            if (this.editor.session.cube >= 0)
            {
                element.put("origin", DataStorageUtils.vector3fToData(new Vector3f(this.originalPivot).add(translated).sub(this.originalPosition)));
                Vector3f scaledOffset = new Vector3f(this.originalPosition).sub(this.originalPivot).mul(new Vector3f(this.transform.scale).sub(1F, 1F, 1F));
                element.put("from", DataStorageUtils.vector3fToData(translated.add(scaledOffset)));
            }
            element.put("rotate", DataStorageUtils.vector3fToData(snapTo(new Vector3f(this.transform.rotate).mul((float) (180D / Math.PI)), snapped ? this.rotationSnap : 0F)));
            if (this.editor.session.cube >= 0)
            {
                element.put("size", DataStorageUtils.vector3fToData(snapTo(new Vector3f(this.originalSize).mul(this.transform.scale).max(new Vector3f()), snapped ? this.positionSnap : 0F)));
            }
        });
        this.editor.edited();
    }

    /** Rounds each component to the nearest step; no step leaves the vector as it is. */
    private static Vector3f snapTo(Vector3f value, float step)
    {
        if (step > 0F)
        {
            value.set(Math.round(value.x / step) * step, Math.round(value.y / step) * step, Math.round(value.z / step) * step);
        }

        return value;
    }

    private void ensureModel()
    {
        if (this.editor.document() == this.document && this.revision == this.editor.document().revision())
        {
            return;
        }
        this.document = this.editor.document();
        this.revision = this.editor.document().revision();
        this.model = new Model(BBSModClient.getModels().parser);
        this.model.fromData(this.editor.document().source().getMap("model"));
        this.model.initialize();
        this.model.resetPose();
        this.frames = new CubicMatrixRenderer(this.model);
        MatrixStack frame = new MatrixStack();
        frame.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
        CubicRenderer.processRenderModel(this.frames, null, frame, this.model);
        this.instance = new ModelInstance(this.editor.document().getId(), this.model, new Animations(BBSModClient.getModels().parser), null);
        this.instance.onCpu = true;
    }

    void render(UIContext context, MatrixStack stack)
    {
        if (this.editor.document() == null)
        {
            return;
        }
        this.ensureModel();
        for (ModelGroup group : this.model.getAllGroups())
        {
            group.visible = true;
            for (ModelGroup ancestor = group; ancestor != null; ancestor = ancestor.parent)
            {
                if (this.editor.session.hidden.contains(ancestor.id))
                {
                    group.visible = false;
                }
            }
        }
        Link texture = this.editor.panel.preview().texture();
        if (texture != null)
        {
            BBSModClient.getTextures().bindTexture(texture);
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        if (BBSShaders.getModel().getUniform("NormalMat") != null)
        {
            BBSShaders.getModel().getUniform("NormalMat").set(new Matrix3f());
        }
        GameRenderer renderer = MinecraftClient.getInstance().gameRenderer;
        renderer.getLightmapTextureManager().enable();
        renderer.getOverlayTexture().setupOverlayColor();
        stack.push();
        stack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180F));
        try
        {
            if (this.mode != Mode.WIREFRAME)
            {
                if (this.mode == Mode.XRAY)
                {
                    RenderSystem.enableBlend();
                    RenderSystem.defaultBlendFunc();
                }

                this.instance.render(stack, BBSShaders::getModel, new Color().set(1F, 1F, 1F, this.mode == Mode.XRAY ? XRAY_ALPHA : 1F), LightmapTextureManager.pack(15, 15), OverlayTexture.DEFAULT_UV, null, null);
            }
        }
        finally
        {
            if (this.mode == Mode.XRAY)
            {
                RenderSystem.disableBlend();
            }

            stack.pop();
            renderer.getOverlayTexture().teardownOverlayColor();
            renderer.getLightmapTextureManager().disable();
        }
        this.wireframe(stack);
        this.outline(stack);
        if (!this.editor.editable())
        {
            return;
        }
        this.updateParent();
        stack.push();
        stack.multiplyPositionMatrix(this.placement());
        Gizmo.INSTANCE.setViewportHeight(this.getGizmoArea().h);
        RenderSystem.disableDepthTest();
        Gizmo.INSTANCE.render(stack);
        if (this.getGizmoArea().isInside(context))
        {
            boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
            try
            {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
                this.stencil.setup(Link.bbs("model_geometry_gizmo"));
                this.stencil.resizeGUI(this.getGizmoArea().w, this.getGizmoArea().h);
                this.stencil.apply();
                Gizmo.INSTANCE.renderStencil(stack);
                this.stencil.pickGUI(context, this.getGizmoArea(), BBSSettings.gizmoHoverTolerance.get(), Gizmo.STENCIL_MAX);
                this.stencil.unbind();
            }
            finally
            {
                MinecraftClient.getInstance().getFramebuffer().beginWrite(false);
                UIUtils.viewportArea(this.getGizmoArea());
                if (scissor)
                {
                    GL11.glEnable(GL11.GL_SCISSOR_TEST);
                }
            }
        }
        else
        {
            this.stencil.clearPicking();
        }
        stack.pop();
        RenderSystem.enableDepthTest();
        this.interaction.update(context);
    }

    private void updateParent()
    {
        ModelGroup bone = this.model.getGroup(this.editor.session.bone);
        this.parent.rotationY((float) Math.PI);
        if (bone == null)
        {
            return;
        }
        if (this.editor.session.cube >= 0)
        {
            this.parent.set(this.frames.matrices.get(bone.index));
        }
        else if (bone.parent != null) this.parent.set(this.frames.matrices.get(bone.parent.index));
    }

    private Matrix4f placement()
    {
        Vector3f position;
        if (this.editor.session.cube >= 0)
        {
            position = new Vector3f(this.originalPivot).div(16F).add(this.transform.translate).sub(new Vector3f(this.originalPosition).div(16F));
        }
        else
        {
            position = new Vector3f(this.transform.translate);
            position.x = 2F * this.originalPivot.x / 16F - position.x;
        }
        Matrix4f frame = new Matrix4f(this.parent).translate(position);

        /* Only the local space sits the gizmo on the turn of the selection; the others keep the frame it is edited in */
        return this.controls.getSpace().placesOnOwnFrame() ? frame.rotate(this.transform.createRotation()) : frame;
    }

    private Matrix4f cubeFrame(ModelGroup group, ModelCube cube)
    {
        return new Matrix4f(this.frames.matrices.get(group.index))
            .translate(new Vector3f(cube.pivot).div(16F))
            .rotateZYX((float) Math.toRadians(cube.rotate.z), (float) Math.toRadians(cube.rotate.y), (float) Math.toRadians(cube.rotate.x))
            .translate(new Vector3f(cube.pivot).div(-16F));
    }

    /** Points the camera of the preview at the selected cube, or at the origin of the selected bone. */
    void focus()
    {
        if (this.editor.document() == null)
        {
            return;
        }

        this.ensureModel();

        ModelGroup group = this.model.getGroup(this.editor.session.bone);
        int index = this.editor.session.cube;

        if (group == null)
        {
            return;
        }

        Vector3f point = new Vector3f(group.initial.translate);

        if (index >= 0 && index < group.cubes.size())
        {
            ModelCube cube = group.cubes.get(index);

            point.set(cube.size).mul(0.5F).add(cube.origin);
        }

        /* The matrices of the frame already hold the half turn the model is drawn with */
        this.frames.matrices.get(group.index).transformPosition(point.div(16F));
        this.editor.panel.preview().pos.set(point);
    }

    /** The ways to draw the model, in the tools menu. */
    void menu(ContextMenuManager menu)
    {
        menu.action(Icons.SEARCH, UIKeys.MODELS_GEOMETRY_FOCUS, this::focus);

        for (TransformSpace space : TransformSpace.DISPLAY_ORDER)
        {
            menu.action(this.controls.pickedSpace() == space ? Icons.SAVED : Icons.NONE, space.label, () -> this.controls.setSpace(space));
        }

        menu.action(this.snap ? Icons.SAVED : Icons.NONE, this.snap ? UIKeys.MODELS_GEOMETRY_SNAP_ON : UIKeys.MODELS_GEOMETRY_SNAP_OFF, () -> this.snap = !this.snap);

        float[] grids = {1F, 0.5F, 0.25F, 0.125F, 0.0625F};
        IKey[] gridLabels = {UIKeys.MODELS_GEOMETRY_SNAP_POS_1, UIKeys.MODELS_GEOMETRY_SNAP_POS_05, UIKeys.MODELS_GEOMETRY_SNAP_POS_025, UIKeys.MODELS_GEOMETRY_SNAP_POS_0125, UIKeys.MODELS_GEOMETRY_SNAP_POS_00625};

        for (int i = 0; i < grids.length; i++)
        {
            float grid = grids[i];

            menu.action(this.positionSnap == grid ? Icons.SAVED : Icons.NONE, gridLabels[i], () ->
            {
                this.positionSnap = grid;
                this.snap = true;
            });
        }

        float[] steps = {15F, 22.5F, 45F, 90F};
        IKey[] stepLabels = {UIKeys.MODELS_GEOMETRY_SNAP_ANGLE_15, UIKeys.MODELS_GEOMETRY_SNAP_ANGLE_225, UIKeys.MODELS_GEOMETRY_SNAP_ANGLE_45, UIKeys.MODELS_GEOMETRY_SNAP_ANGLE_90};

        for (int i = 0; i < steps.length; i++)
        {
            float step = steps[i];

            menu.action(this.rotationSnap == step ? Icons.SAVED : Icons.NONE, stepLabels[i], () ->
            {
                this.rotationSnap = step;
                this.snap = true;
            });
        }

        for (Mode option : Mode.values())
        {
            menu.action(this.mode == option ? Icons.SAVED : Icons.NONE, option.label, () -> this.mode = option);
        }
    }

    /** The box of every cube that is not hidden, for the modes that show the structure. */
    private void wireframe(MatrixStack stack)
    {
        if (this.mode == Mode.TEXTURED)
        {
            return;
        }

        for (ModelGroup group : this.model.getAllGroups())
        {
            if (!group.visible)
            {
                continue;
            }

            for (ModelCube cube : group.cubes)
            {
                stack.push();
                stack.multiplyPositionMatrix(this.cubeFrame(group, cube));

                Vector3f from = new Vector3f(cube.origin).sub(cube.inflate, cube.inflate, cube.inflate).div(16F);
                Vector3f size = new Vector3f(cube.size).add(2F * cube.inflate, 2F * cube.inflate, 2F * cube.inflate).div(16F);

                Draw.renderBox(stack, from.x, from.y, from.z, size.x, size.y, size.z, 0.4F, 0.7F, 1F, 0.75F);
                stack.pop();
            }
        }
    }

    private void outline(MatrixStack stack)
    {
        ModelGroup group = this.model.getGroup(this.editor.session.bone);
        if (group == null || !group.visible)
        {
            return;
        }
        int selected = this.editor.session.cube;
        for (int i = 0; i < group.cubes.size(); i++)
        {
            if (selected >= 0 && selected != i)
            {
                continue;
            }
            ModelCube cube = group.cubes.get(i);
            stack.push();
            stack.multiplyPositionMatrix(this.cubeFrame(group, cube));
            Vector3f from = new Vector3f(cube.origin).sub(cube.inflate, cube.inflate, cube.inflate).div(16F);
            Vector3f size = new Vector3f(cube.size).add(2F * cube.inflate, 2F * cube.inflate, 2F * cube.inflate).div(16F);
            Draw.renderBox(stack, from.x, from.y, from.z, size.x, size.y, size.z, 0.2F, 0.65F, 1F);
            stack.pop();
        }
    }

    boolean clicked(UIContext context)
    {
        if (!this.getGizmoArea().isInside(context) || context.mouseButton != 0)
        {
            return false;
        }
        if (this.editor.editable() && this.interaction.mouseClicked(context))
        {
            return true;
        }
        if (this.model == null)
        {
            return false;
        }
        Vector3f origin = new Vector3f().set(this.editor.panel.preview().camera.position);
        Vector3f direction = new Vector3f(this.editor.panel.preview().camera.getMouseDirection(context.mouseX, context.mouseY,
            this.getGizmoArea().x, this.getGizmoArea().y, this.getGizmoArea().w, this.getGizmoArea().h));
        float distance = Float.POSITIVE_INFINITY;
        String picked = null;
        int selected = -1;
        for (ModelGroup group : this.model.getAllGroups())
        {
            if (!group.visible || this.editor.session.locked.contains(group.id))
            {
                continue;
            }
            for (int i = 0; i < group.cubes.size(); i++)
            {
                ModelCube cube = group.cubes.get(i);
                Matrix4f inverse = this.cubeFrame(group, cube).invert();
                Vector3f localOrigin = inverse.transformPosition(new Vector3f(origin));
                Vector3f localRay = inverse.transformDirection(new Vector3f(direction));
                Vector3f min = new Vector3f(cube.origin).sub(cube.inflate, cube.inflate, cube.inflate).div(16F);
                Vector3f max = new Vector3f(cube.origin).add(cube.size).add(cube.inflate, cube.inflate, cube.inflate).div(16F);
                Vector2f hit = new Vector2f();
                if (Intersectionf.intersectRayAab(localOrigin, localRay, min, max, hit) && hit.y >= 0F && Math.max(0F, hit.x) < distance)
                {
                    distance = Math.max(0F, hit.x);
                    picked = group.id;
                    selected = i;
                }
            }
        }
        if (picked != null)
        {
            this.editor.select(picked, selected);
            return true;
        }
        return false;
    }

    boolean released(UIContext context)
    {
        return this.interaction.mouseReleased(context);
    }

    @Override
    public StencilFormFramebuffer getGizmoStencil()
    {
        return this.stencil;
    }
    @Override
    public Matrix4f getGizmoProjection()
    {
        return this.editor.panel.preview().camera.projection;
    }
    @Override
    public Area getGizmoArea()
    {
        return this.editor.panel.preview().area;
    }
    @Override
    public void pickGizmoForm(UIContext context, Form form, String bone)
    {
    }
    @Override
    public boolean startGizmo(UIContext context, int stencilIndex)
    {
        if (!this.editor.editable())
        {
            return false;
        }
        GizmoDrag drag = GizmoDrag.fromRenderedGizmo(this.editor.panel.preview().camera, this.getGizmoArea());
        if (drag == null)
        {
            return false;
        }
        drag.setJacobian(GizmoDrag.computeTranslateJacobian(this.transform,
            () -> this.placement().getTranslation(new Vector3f())));
        drag.setRotateAxes(GizmoDrag.computeRotateAxes(this.transform,
            () -> MatrixStackUtils.stripScale(this.placement())));
        drag.setFrameAxes(this.placement(), this.parent);
        return Gizmo.INSTANCE.start(stencilIndex, context.mouseX, context.mouseY, this.controls, drag);
    }
}
