package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.cubic.render.DebugOverlay;
import mchorse.bbs_mod.cubic.render.ModelPivotFrames;
import mchorse.bbs_mod.cubic.render.ScreenMarks;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.settings.values.ui.ValueDebugElement;
import mchorse.bbs_mod.settings.values.ui.ValueIKDebug;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The IK controls over a model in the editors: small dots to click and move, and thin lines that say what they pull.
 */
public final class ModelIKDebug
{
    /** How far around a dot a click still takes it, in pixels. */
    private static final float PICK_MARGIN = 4F;
    /** The biggest radius of a dot and the length of a dash, in average bones of the model. */
    private static final float LIMIT = 0.2F;
    private static final float DASH = 0.1F;
    /** The ring of the hips is this much bigger than the other controls. */
    private static final float HIPS = 1.75F;

    private ModelIKDebug()
    {
    }

    public static void render(MatrixStack stack, IModel model, ModelForm form)
    {
        ValueIKDebug config = BBSSettings.ikDebug;

        /* They are tools: not for the game, nor for a video */
        if (form == null || UIScreen.getCurrentMenu() == null || BBSRendering.isIrisShadowPass() || BBSModClient.getVideoRecorder().isRecording())
        {
            return;
        }

        draw(stack, model, form, config == null ? 0F : config.opacity.get(), !form.editedBone.isEmpty(), (scene) ->
        {
            for (ModelIKCache.CompiledChain chain : scene.chains)
            {
                drawChain(scene, model, chain, config, getColor(config, getOwnColor(form, chain), chain.target()));
            }

            scene.controls.forEach((bone, control) -> (control.faded ? scene.getFaded() : scene.marks).mark(control.size, control.shape, control.color, scene.position(bone)));
        });
    }

    public static void renderStencil(MatrixStack stack, IModel model, ModelForm modelForm, StencilMap stencilMap, Form form)
    {
        if (stencilMap == null)
        {
            return;
        }

        draw(stack, model, modelForm, 1F, false, (scene) -> scene.controls.forEach((bone, control) ->
        {
            scene.marks.pick(scene.position(bone), control.size + PICK_MARGIN, stencilMap.objectIndex);
            stencilMap.addPicking(form, bone);
        }));
    }

    /** @param faded whether some marks may be seen less than the rest; never for the picking, which reads the colors as they are */
    private static void draw(MatrixStack stack, IModel model, ModelForm form, float alpha, boolean faded, Consumer<Scene> drawing)
    {
        ValueIKDebug config = BBSSettings.ikDebug;

        if (config == null || !config.enabled.get() || model == null || form == null)
        {
            return;
        }

        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);
        List<RigLooks.Look> looks = RigLooks.getActive(model, form);

        if (compiled == null && looks.isEmpty())
        {
            return;
        }

        ModelIKCache.Compiled rig = compiled == null ? ModelIKCache.NONE : compiled;

        stack.push();

        if (model.isFacingFlipped())
        {
            stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
        }

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
        float unit = DebugOverlay.modelUnit(model);

        drawing.accept(Scene.create(new ScreenMarks(builder, stack, unit * LIMIT, alpha, config.outline.get()), model, form, rig, looks, config, unit * DASH));
        stack.pop();

        BuiltBuffer built = builder.endNullable();

        if (built == null)
        {
            return;
        }

        if (config.xray.get())
        {
            RenderSystem.disableDepthTest();
        }

        RenderSystem.disableCull();

        if (alpha < 1F || faded)
        {
            RenderSystem.enableBlend();
        }

        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(built);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    /** The color a bone gives its target, or {@link FormBone#NO_COLOR}. */
    private static int getOwnColor(ModelForm form, ModelIKCache.CompiledChain chain)
    {
        FormBone bone = form.bones.getBone(chain.tip());

        return bone == null ? FormBone.NO_COLOR : bone.ikTargetColor.get();
    }

    private static int getColor(ValueIKDebug config, int own, String target)
    {
        return own == FormBone.NO_COLOR ? config.getColor(config.target, target) : own;
    }

    private static void drawChain(Scene scene, IModel model, ModelIKCache.CompiledChain chain, ValueIKDebug config, int targetColor)
    {
        List<String> ids = chain.chainRootToEffector();
        List<Vector3f> joints = new ArrayList<>();

        for (String id : ids)
        {
            Vector3f joint = scene.position(id);

            if (joint == null)
            {
                return;
            }

            joints.add(joint);
        }

        if (joints.isEmpty())
        {
            return;
        }

        Vector3f elbow = chain.bend() ? BendLimbApplier.getJoint(model, ids, scene.frames) : null;

        if (elbow != null)
        {
            joints.add(1, elbow);
        }

        Vector3f tip = joints.get(joints.size() - 1);
        Vector3f target = scene.position(chain.target());
        Vector3f pole = joints.size() < 2 ? null : scene.position(chain.poleTarget());
        float width = config.lines.size.get();
        ScreenMarks marks = scene.getMarks(chain);

        if (config.lines.visible.get())
        {
            scene.line(marks, joints, width, config.lines.color.get(), config.dashed.get());
        }

        if (target != null && config.target.visible.get())
        {
            scene.line(marks, List.of(tip, target), width, targetColor, true);
        }

        if (pole != null && config.pole.visible.get())
        {
            scene.line(marks, List.of(joints.get(joints.size() / 2), pole), width, config.getColor(config.pole, chain.poleTarget()), true);
        }

        if (config.joints.visible.get())
        {
            joints.subList(0, joints.size() - 1).forEach((joint) -> marks.mark(config.joints, joint));
        }

        if (config.tip.visible.get())
        {
            marks.mark(config.tip, tip);
        }
    }

    /**
     * How the control of a bone looks.
     *
     * @param element what it is of, or {@code null} for the hips, which any other control of the same bone replaces
     */
    private record Control(ValueDebugElement element, float size, int shape, int color, boolean faded)
    {
        private static Control create(ValueIKDebug config, ValueDebugElement element, String bone, int color, boolean faded)
        {
            int shape = element.shape.get();

            if (config.limbShapes.get() && element == config.target)
            {
                shape = ControlNames.isLeg(bone) ? ValueDebugElement.SHAPE_RING
                    : ControlNames.isArmOrLeg(bone) ? ValueDebugElement.SHAPE_CUBE
                    : shape;
            }

            return new Control(element, element.size.get(), shape, color, faded);
        }

        private static Control createHips(ValueIKDebug config)
        {
            int color = config.sides.get() ? config.center.get() : config.target.color.get();

            return new Control(null, config.target.size.get() * HIPS, ValueDebugElement.SHAPE_RING, color, false);
        }

        private Control faded(boolean faded)
        {
            return new Control(this.element, this.size, this.shape, this.color, faded);
        }
    }

    /**
     * What there is to draw of a model.
     *
     * @param edited   the chains of the bone being edited, or all of them when it is in none
     * @param controls the bones to move by hand that can be seen, each once: many chains can go after the same one
     */
    private record Scene(ScreenMarks marks, List<ModelIKCache.CompiledChain> chains, Set<ModelIKCache.CompiledChain> edited, Map<String, PivotFrame> frames, Map<String, Control> controls, float dash)
    {
        private static Scene create(ScreenMarks marks, IModel model, ModelForm form, ModelIKCache.Compiled compiled, List<RigLooks.Look> looks, ValueIKDebug config, float dash)
        {
            List<ModelIKCache.CompiledChain> chains = new ArrayList<>();
            Set<String> wanted = new HashSet<>();
            Map<String, Control> controls = new LinkedHashMap<>();
            boolean targets = config.target.visible.get();

            for (ModelIKCache.CompiledChain chain : compiled.chains())
            {
                FormBone bone = form.bones.getBone(chain.tip());

                if (bone == null || !bone.ik.get().enabled)
                {
                    continue;
                }

                chains.add(chain);
                wanted.addAll(chain.chainRootToEffector());
            }

            String hips = targets ? RigControls.findHips(model, chains) : null;

            /* A bone that looks is drawn as a chain of one bone */
            for (RigLooks.Look look : looks)
            {
                chains.add(new ModelIKCache.CompiledChain(look.bone(), look.target(), "", false, false, false, false, false, List.of(look.bone())));
                wanted.add(look.bone());
            }

            Set<ModelIKCache.CompiledChain> edited = getEdited(chains, form.editedBone);

            for (ModelIKCache.CompiledChain chain : chains)
            {
                String pole = chain.poleTarget();

                if (config.pole.visible.get() && pole != null && !pole.isEmpty())
                {
                    put(controls, pole, Control.create(config, config.pole, pole, config.getColor(config.pole, pole), !edited.contains(chain)), false);
                }
            }

            if (targets)
            {
                if (hips != null)
                {
                    controls.put(hips, Control.createHips(config));
                }

                for (ModelIKCache.CompiledChain chain : chains)
                {
                    int color = getOwnColor(form, chain);
                    boolean own = color != FormBone.NO_COLOR;
                    boolean faded = !edited.contains(chain);

                    put(controls, chain.target(), Control.create(config, config.target, chain.target(), getColor(config, color, chain.target()), faded), own);
                }

                compiled.controls().forEach((control) -> put(controls, control, Control.create(config, config.target, control, config.getColor(config.target, control), false), false));
            }

            if (config.controller.visible.get())
            {
                for (FormBone bone : compiled.controllers())
                {
                    int color = bone.boneControllerColor.get() == FormBone.NO_COLOR ? config.controller.color.get() : bone.boneControllerColor.get();

                    controls.put(bone.getId(), Control.create(config, config.controller, bone.getId(), color, false));
                }
            }

            wanted.addAll(controls.keySet());

            Map<String, PivotFrame> frames = new HashMap<>(wanted.size() * 2);

            ModelPivotFrames.collect(model, wanted, frames, null, true);
            controls.keySet().removeIf((bone) -> !frames.containsKey(bone));

            return new Scene(marks, chains, edited, frames, controls, dash);
        }

        private static Set<ModelIKCache.CompiledChain> getEdited(List<ModelIKCache.CompiledChain> chains, String bone)
        {
            Set<ModelIKCache.CompiledChain> edited = new HashSet<>();

            for (ModelIKCache.CompiledChain chain : chains)
            {
                if (chain.chainRootToEffector().contains(bone) || bone.equals(chain.target()) || bone.equals(chain.poleTarget()))
                {
                    edited.add(chain);
                }
            }

            return edited.isEmpty() ? new HashSet<>(chains) : edited;
        }

        /** Many chains can go after one bone: a color of its own wins over the common one, and it is seen whole when one of them is. */
        private static void put(Map<String, Control> controls, String bone, Control control, boolean own)
        {
            Control before = controls.get(bone);
            boolean faded = control.faded && (before == null || before.faded);
            Control shown = own || before == null || before.element != control.element ? control : before;

            controls.put(bone, shown.faded(faded));
        }

        private ScreenMarks getFaded()
        {
            return this.marks.faded(BBSSettings.ikDebug.unselected.get());
        }

        private ScreenMarks getMarks(ModelIKCache.CompiledChain chain)
        {
            return this.edited.contains(chain) ? this.marks : this.getFaded();
        }

        private Vector3f position(String bone)
        {
            PivotFrame frame = this.frames.get(bone);

            return frame == null ? null : new Vector3f(frame.position());
        }

        private void line(ScreenMarks marks, List<Vector3f> points, float width, int color, boolean dashed)
        {
            if (!dashed)
            {
                marks.lines(points, width, color);

                return;
            }

            for (int i = 0; i < points.size() - 1; i++)
            {
                marks.dashes(points.get(i), points.get(i + 1), width, this.dash, color);
            }
        }
    }
}
