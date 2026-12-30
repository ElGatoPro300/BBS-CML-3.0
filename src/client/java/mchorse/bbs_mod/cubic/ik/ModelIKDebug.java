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
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.BufferRenderer;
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
    private static final float LIMIT = 0.13F;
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
        if (UIScreen.getCurrentMenu() == null || BBSRendering.isIrisShadowPass() || BBSModClient.getVideoRecorder().isRecording())
        {
            return;
        }

        draw(stack, model, form, config == null ? 0F : config.opacity.get(), (scene) ->
        {
            for (ModelIKCache.CompiledChain chain : scene.chains)
            {
                drawChain(scene, model, chain, config);
            }

            scene.controls.forEach((bone, control) -> scene.marks.mark(control.size(), control.shape(), control.color(), scene.position(bone)));
        });
    }

    public static void renderStencil(MatrixStack stack, IModel model, ModelForm modelForm, StencilMap stencilMap, Form form)
    {
        if (stencilMap == null)
        {
            return;
        }

        draw(stack, model, modelForm, 1F, (scene) -> scene.controls.forEach((bone, control) ->
        {
            scene.marks.pick(scene.position(bone), control.size() + PICK_MARGIN, stencilMap.objectIndex);
            stencilMap.addPicking(form, bone);
        }));
    }

    private static void draw(MatrixStack stack, IModel model, ModelForm form, float alpha, Consumer<Scene> drawing)
    {
        ValueIKDebug config = BBSSettings.ikDebug;

        if (config == null || !config.enabled.get() || model == null || form == null)
        {
            return;
        }

        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);

        if (compiled == null)
        {
            return;
        }

        stack.push();

        if (model.isFacingFlipped())
        {
            stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
        }

        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
        float unit = DebugOverlay.modelUnit(model);

        drawing.accept(Scene.create(new ScreenMarks(builder, stack, unit * LIMIT, alpha), model, form, compiled, config, unit * DASH));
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

        if (alpha < 1F)
        {
            RenderSystem.enableBlend();
        }

        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        BufferRenderer.drawWithGlobalProgram(built);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    private static void drawChain(Scene scene, IModel model, ModelIKCache.CompiledChain chain, ValueIKDebug config)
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

        if (config.lines.visible.get() && chain.mode() != IKMode.LOOK)
        {
            scene.line(joints, width, config.lines.color.get(), config.dashed.get());
        }

        if (target != null && config.target.visible.get())
        {
            CurveChainSolver curve = chain.mode() == IKMode.CURVE ? CurveChainApplier.createSolver(chain, scene.frames) : null;

            if (curve != null && curve.hasCurve())
            {
                scene.marks.lines(curve.getCurve(), width, getColor(config, config.target, chain.target()));
            }
            else
            {
                scene.line(List.of(tip, target), width, getColor(config, config.target, chain.target()), true);
            }
        }

        if (pole != null && config.pole.visible.get())
        {
            scene.line(List.of(joints.get(joints.size() / 2), pole), width, getColor(config, config.pole, chain.poleTarget()), true);
        }

        if (config.joints.visible.get())
        {
            joints.subList(0, joints.size() - 1).forEach((joint) -> scene.marks.mark(config.joints, joint));
        }

        if (config.tip.visible.get())
        {
            scene.marks.mark(config.tip, tip);
        }
    }

    private static int getColor(ValueIKDebug config, ValueDebugElement element, String bone)
    {
        return config.sides.get() ? config.getColor(ControlNames.getSide(bone)).get() : element.color.get();
    }

    /** How the control of a bone looks. */
    private record Control(float size, int shape, int color)
    {
        private static Control create(ValueIKDebug config, ValueDebugElement element, String bone)
        {
            int shape = element.shape.get();

            if (config.sides.get() && element == config.target)
            {
                shape = ControlNames.isLeg(bone) ? ValueDebugElement.SHAPE_RING
                    : ControlNames.isArmOrLeg(bone) ? ValueDebugElement.SHAPE_CUBE
                    : shape;
            }

            return new Control(element.size.get(), shape, getColor(config, element, bone));
        }

        private static Control createHips(ValueIKDebug config)
        {
            int color = config.sides.get() ? config.center.get() : config.target.color.get();

            return new Control(config.target.size.get() * HIPS, ValueDebugElement.SHAPE_RING, color);
        }
    }

    /**
     * What there is to draw of a model.
     *
     * @param controls the bones to move by hand that can be seen, each once: many chains can go after the same one
     */
    private record Scene(ScreenMarks marks, List<ModelIKCache.CompiledChain> chains, Map<String, PivotFrame> frames, Map<String, Control> controls, float dash)
    {
        private static Scene create(ScreenMarks marks, IModel model, ModelForm form, ModelIKCache.Compiled compiled, ValueIKDebug config, float dash)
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

                if (config.pole.visible.get() && chain.poleTarget() != null && !chain.poleTarget().isEmpty())
                {
                    controls.put(chain.poleTarget(), Control.create(config, config.pole, chain.poleTarget()));
                }
            }

            if (targets)
            {
                String hips = RigControls.findHips(model, chains);

                if (hips != null)
                {
                    controls.put(hips, Control.createHips(config));
                }

                for (ModelIKCache.CompiledChain chain : chains)
                {
                    chain.points().forEach((point) -> controls.put(point, Control.create(config, config.target, point)));
                    controls.put(chain.target(), Control.create(config, config.target, chain.target()));
                }

                compiled.controls().forEach((control) -> controls.put(control, Control.create(config, config.target, control)));
            }

            wanted.addAll(controls.keySet());

            Map<String, PivotFrame> frames = new HashMap<>(wanted.size() * 2);

            ModelPivotFrames.collect(model, wanted, frames, null, true);
            controls.keySet().removeIf((bone) -> !frames.containsKey(bone));

            return new Scene(marks, chains, frames, controls, dash);
        }

        private Vector3f position(String bone)
        {
            PivotFrame frame = this.frames.get(bone);

            return frame == null ? null : new Vector3f(frame.position());
        }

        private void line(List<Vector3f> points, float width, int color, boolean dashed)
        {
            if (!dashed)
            {
                this.marks.lines(points, width, color);

                return;
            }

            for (int i = 0; i < points.size() - 1; i++)
            {
                this.marks.dashes(points.get(i), points.get(i + 1), width, this.dash, color);
            }
        }
    }
}
