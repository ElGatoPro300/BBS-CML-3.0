package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.render.CubicRenderer.PivotFrame;
import mchorse.bbs_mod.cubic.render.DebugOverlay;
import mchorse.bbs_mod.cubic.render.ModelPivotFrames;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.utils.FormBone;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.settings.values.ui.ValueDebugElement;
import mchorse.bbs_mod.settings.values.ui.ValueIKDebug;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Minimal IK overlay and stencil picking pass.
 */
public final class ModelIKDebug
{
    private ModelIKDebug()
    {
    }

    public static void render(MatrixStack stack, IModel model, ModelForm form, String selectedTip)
    {
        ValueIKDebug config = BBSSettings.ikDebug;

        if (config == null || !config.enabled.get() || model == null || form == null)
        {
            return;
        }

        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);

        if (compiled == null || compiled.chains() == null || compiled.chains().isEmpty())
        {
            return;
        }

        Map<String, PivotFrame> frames = collectFrames(model, compiled);

        if (config.xray.get())
        {
            GlStateManager._disableDepthTest();
        }

        GlStateManager._disableCull();
        GlStateManager._enableBlend();

        stack.push();

        if (model.isFacingFlipped())
        {
            stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
        }

        float unit = DebugOverlay.modelUnit(model);

        for (ModelIKCache.CompiledChain chain : compiled.chains())
        {
            FormBone bone = form.bones.getBone(chain.tip());

            if (bone == null || !bone.ik.get().enabled)
            {
                continue;
            }

            drawChain(stack, frames, chain, selectedTip, config, unit);
        }

        stack.pop();

        GlStateManager._enableCull();
        GlStateManager._enableDepthTest();
    }

    private static Map<String, PivotFrame> collectFrames(IModel model, ModelIKCache.Compiled compiled)
    {
        Set<String> wanted = new HashSet<>();

        for (ModelIKCache.CompiledChain chain : compiled.chains())
        {
            wanted.addAll(chain.chainRootToEffector());

            if (chain.target() != null && !chain.target().isEmpty())
            {
                wanted.add(chain.target());
            }

            if (chain.poleTarget() != null && !chain.poleTarget().isEmpty())
            {
                wanted.add(chain.poleTarget());
            }
        }

        Map<String, PivotFrame> out = new HashMap<>();

        ModelPivotFrames.collect(model, wanted, out);

        return out;
    }

    public static void renderPicking(MatrixStack stack, StencilMap stencilMap, IModel model, ModelForm form, Form parent)
    {
        ValueIKDebug config = BBSSettings.ikDebug;

        if (config == null || !config.enabled.get() || model == null || form == null || stencilMap == null)
        {
            return;
        }

        ModelIKCache.Compiled compiled = ModelIKCache.compile(model, form);

        if (compiled == null || compiled.chains() == null || compiled.chains().isEmpty())
        {
            return;
        }

        Map<String, PivotFrame> frames = collectFrames(model, compiled);

        if (config.xray.get())
        {
            GlStateManager._disableDepthTest();
        }

        GlStateManager._disableCull();

        stack.push();

        if (model.isFacingFlipped())
        {
            stack.multiply(RotationAxis.POSITIVE_Y.rotation(MathUtils.PI));
        }

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
        float unit = DebugOverlay.modelUnit(model);

        for (ModelIKCache.CompiledChain chain : compiled.chains())
        {
            FormBone bone = form.bones.getBone(chain.tip());

            if (bone == null || !bone.ik.get().enabled)
            {
                continue;
            }

            if (chain.target() != null && !chain.target().isEmpty())
            {
                Vector3f target = position(frames, chain.target());

                if (target != null)
                {
                    pickMarker(builder, stack, stencilMap, form, config.target, target, unit, chain.target());
                }
            }

            if (chain.poleTarget() != null && !chain.poleTarget().isEmpty())
            {
                Vector3f pole = position(frames, chain.poleTarget());

                if (pole != null)
                {
                    pickMarker(builder, stack, stencilMap, form, config.pole, pole, unit, chain.poleTarget());
                }
            }
        }

        Draw.flush(builder, Draw.getPositionColorLayer());

        stack.pop();

        GlStateManager._enableCull();
        GlStateManager._enableDepthTest();
    }

    private static void pickMarker(BufferBuilder builder, MatrixStack stack, StencilMap stencilMap, Form form, ValueDebugElement element, Vector3f p, float unit, String bone)
    {
        int id = stencilMap.objectIndex;
        float[] col = {(id & 0xFF) / 255F, (id >> 8 & 0xFF) / 255F, (id >> 16 & 0xFF) / 255F};

        DebugOverlay.marker(builder, stack, element.shape.get(), p, unit * element.size.get(), col, 1F);
        stencilMap.addPicking(form, bone);
    }

    private static List<Vector3f> chainPoints(Map<String, PivotFrame> frames, ModelIKCache.CompiledChain chain)
    {
        List<String> bones = chain.chainRootToEffector();
        List<Vector3f> pts = new ArrayList<>(bones.size());

        for (String id : bones)
        {
            Vector3f p = position(frames, id);

            if (p != null)
            {
                pts.add(p);
            }
        }

        return pts;
    }

    private static Vector3f position(Map<String, PivotFrame> frames, String id)
    {
        PivotFrame f = frames.get(id);

        return f == null ? null : f.position();
    }

    private static void drawChain(MatrixStack stack, Map<String, PivotFrame> frames, ModelIKCache.CompiledChain chain, String selectedTip, ValueIKDebug config, float unit)
    {
        List<Vector3f> pts = chainPoints(frames, chain);

        if (pts.size() < 2)
        {
            return;
        }

        boolean sel = selectedTip == null || selectedTip.isEmpty() || chain.tip().equals(selectedTip);
        float a = (sel ? 1F : 0.4F) * config.opacity.get();

        Vector3f tip = pts.get(pts.size() - 1);
        Vector3f target = chain.target() == null ? null : position(frames, chain.target());
        Vector3f pole = chain.poleTarget() == null ? null : position(frames, chain.poleTarget());

        int n = pts.size();
        boolean joints = config.joints.visible.get() && n > 2;
        boolean tipDot = config.tip.visible.get();
        boolean targetDot = target != null && config.target.visible.get();
        boolean poleDot = pole != null && config.pole.visible.get();

        boolean anyLine = config.lines.visible.get() || targetDot || poleDot;
        float thickness = unit * config.lines.size.get();
        boolean boxes = anyLine && thickness > 0F;
        boolean anyDot = joints || tipDot || targetDot || poleDot;

        Matrix4f matrix = stack.peek().getPositionMatrix();
        float dash = unit * 0.12F;

        if (anyLine && !boxes)
        {
            BufferBuilder lines = Tessellator.getInstance().begin(VertexFormat.DrawMode.DEBUG_LINES, VertexFormats.POSITION_COLOR);
            emitLines(lines, matrix, 0F, dash, pts, target, pole, a, config);

            Draw.flushLines(lines);
        }

        if (!anyDot && !boxes)
        {
            return;
        }

        BufferBuilder dots = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        if (boxes)
        {
            emitLines(dots, matrix, thickness, dash, pts, target, pole, a, config);
        }

        if (joints)
        {
            float[] color = DebugOverlay.rgb(config.joints.color.get());
            float radius = unit * config.joints.size.get();
            int shape = config.joints.shape.get();

            for (int i = 0; i < n - 1; i++)
            {
                DebugOverlay.marker(dots, stack, shape, pts.get(i), radius, color, a);
            }
        }

        if (tipDot)
        {
            DebugOverlay.marker(dots, stack, config.tip.shape.get(), tip, unit * config.tip.size.get(), DebugOverlay.rgb(config.tip.color.get()), a);
        }

        if (targetDot)
        {
            DebugOverlay.marker(dots, stack, config.target.shape.get(), target, unit * config.target.size.get(), DebugOverlay.rgb(config.target.color.get()), a);
        }

        if (poleDot)
        {
            DebugOverlay.marker(dots, stack, config.pole.shape.get(), pole, unit * config.pole.size.get(), DebugOverlay.rgb(config.pole.color.get()), a);
        }

        Draw.flush(dots, Draw.getPositionColorLayer());
    }

    private static void emitLines(BufferBuilder builder, Matrix4f matrix, float thickness, float dash, List<Vector3f> pts, Vector3f target, Vector3f pole, float a, ValueIKDebug config)
    {
        if (config.lines.visible.get())
        {
            float[] wire = DebugOverlay.rgb(config.lines.color.get());
            boolean dashed = config.dashed.get();

            for (int i = 0; i < pts.size() - 1; i++)
            {
                DebugOverlay.segment(builder, matrix, thickness, dashed, dash, pts.get(i), pts.get(i + 1), wire, 0.9F * a);
            }
        }

        if (target != null && config.target.visible.get())
        {
            DebugOverlay.segment(builder, matrix, thickness, true, dash, pts.get(pts.size() - 1), target, DebugOverlay.rgb(config.target.color.get()), 0.55F * a);
        }

        if (pole != null && config.pole.visible.get())
        {
            Vector3f mid = pts.get(pts.size() / 2);

            DebugOverlay.segment(builder, matrix, thickness, true, dash, mid, pole, DebugOverlay.rgb(config.pole.color.get()), 0.55F * a);
        }
    }
}
