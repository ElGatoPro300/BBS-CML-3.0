package mchorse.bbs_mod.forms.renderers.label;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.RenderStateGuard;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.effects.color.render.ColorModifierPlans;
import mchorse.bbs_mod.effects.color.render.FlatQuadGlow;
import mchorse.bbs_mod.effects.color.render.PackEmission;
import mchorse.bbs_mod.effects.color.render.TextColorPass;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.effects.glint.render.GlintModifierPlans;
import mchorse.bbs_mod.effects.glint.render.GlintVanillaPass;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.FlatShellRoutes;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineAfterComposite;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineBodyMask;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGradientAnchor;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextContour;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGeometry;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGlint;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGlow;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextGrid;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextPass;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextQuads;
import mchorse.bbs_mod.forms.renderers.outline.geometry.ShellGroupPasses;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.modifiers.color.ColorPassPlan;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.modifiers.glint.GlintFamily;
import mchorse.bbs_mod.modifiers.glint.GlintTable;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Manages cached glyph silhouettes, outline shells, outline glow redraws, and text glint passes
 * for {@link LabelForm}.
 */
public class LabelOutlinePass
{
    private List<String> silhouetteKey;
    private List<String> glintKey;
    private List<OutlineTextGrid.Quad> glintQuads = List.of();
    private OutlineTextGrid silhouette;

    public void drawOutline(
        LabelForm form,
        FormRenderingContext context,
        MatrixStack root,
        CustomVertexConsumerProvider consumers,
        TextRenderer renderer,
        int light,
        float opacity,
        List<OutlineLine> lines,
        int x,
        int y,
        int w,
        int h,
        Set<FlatShellRoutes.Key> routed,
        FlatShellRoutes.Key onlyShell
    )
    {
        ColorPassPlan wholePlan = context.isPicking() ? ColorPassPlan.EMPTY : ColorModifierPlans.planOf(form);
        GlintTable wholeGlint = context.isPicking() ? null : GlintModifierPlans.tableOf(form);
        ModelOutlineRenderer contour = ModelOutlineRenderer.get();

        if (contour.isActive() && !context.isPicking() && LabelGlowPass.channel(opacity) < 4 && onlyShell == null)
        {
            OutlineTextContour.captureBody(this.glyphQuads(renderer, lines), new Matrix4f(context.stack.peek().getPositionMatrix()));
        }

        ShellGroupPasses.eachByMembership(form, wholePlan, ShellGroupPasses.formOpacityOf(wholePlan, opacity), opacity, wholeGlint, (pass) ->
        {
            FlatShellRoutes.Key key = FlatShellRoutes.Key.of(pass);

            if (onlyShell != null)
            {
                if (!onlyShell.equals(key))
                {
                    return;
                }
            }
            else if (routed.contains(key))
            {
                if (contour.isActive())
                {
                    try (RenderStateGuard guard = new RenderStateGuard())
                    {
                        GlStateManager._colorMask(false, false, false, false);
                        GlStateManager._depthMask(false);

                        contour.withShellScope(pass.membership(), () -> this.drawOutlineGroup(form, context, root, consumers, renderer, light, pass.opacity(), lines, x, y, w, h, pass.plan(), pass.glint()));
                    }
                }

                return;
            }

            contour.withShellScope(pass.membership(), () -> this.drawOutlineGroup(form, context, root, consumers, renderer, light, pass.opacity(), lines, x, y, w, h, pass.plan(), pass.glint()));
        });
    }

    public void drawGlint(
        LabelForm form,
        FormRenderingContext context,
        MatrixStack root,
        CustomVertexConsumerProvider consumers,
        TextRenderer renderer,
        float opacity,
        int light,
        List<OutlineLine> lines
    )
    {
        if (context.isPicking())
        {
            return;
        }

        GlintTable table = GlintModifierPlans.bodyTableOf(form);

        if (table == null || table.isEmpty())
        {
            return;
        }

        this.glyphQuads(renderer, lines);

        Matrix4f matrix = new Matrix4f(context.stack.peek().getPositionMatrix());
        boolean pack = OutlineAfterComposite.usesPackProgram();

        /* A label with No shading is drawn after the frame of the pack was composed (see OutlineAfterComposite): the program of the glint of the pack has no frame to draw in then, and drawn with it the
         * glint came out in places where it does not belong, so it is the own program of the glint, as without a pack */
        boolean afterFrame = !pack && BBSRendering.isIrisShadersEnabled() && BBSRendering.isRenderingWorld();

        if (!pack || LabelGlowPass.isScreen())
        {
            if (pack || afterFrame)
            {
                VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() -> OutlineTextGlint.draw(table, this.glintQuads, root, matrix, opacity, light)));
            }
            else
            {
                OutlineTextGlint.draw(table, this.glintQuads, root, matrix, opacity, light);
            }

            return;
        }

        List<OutlineTextGrid.Quad> quads = this.glintQuads;

        /* In the pass of the pack, with the program of its glint and the atlas of the glyphs as the mask by alpha, so the bloom of the pack reaches the glint (a draw after the frame cannot bloom) */
        if (!quads.isEmpty())
        {
            GlintModelPass.withModelMask(() -> OutlineTextGlint.draw(table, quads, root, matrix, opacity, light));

            return;
        }

        MatrixStack kept = SoftFlatDraw.copyOf(context.stack);
        MatrixStack keptRoot = SoftFlatDraw.copyOf(root);

        if (!quads.isEmpty() && SoftFlatDraw.deferPostComposite(context.ui, false, true, () -> SoftFlatDraw.eyeDistanceSq(kept), () ->
            VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() -> OutlineTextGlint.draw(table, quads, keptRoot, matrix, opacity, light)))))
        {
            return;
        }

        GlintVanillaPass.render(table, opacity, GlintFamily.ITEM, false, () ->
        {
            for (OutlineLine line : lines)
            {
                renderer.draw(line.text(), line.x(), line.y(), 0xFFFFFFFF, false, context.stack.peek().getPositionMatrix(), consumers, TextRenderer.TextLayerType.NORMAL, 0, light);
            }

            GlStateManager._enableDepthTest();
            consumers.draw();
        });
    }

    private void drawOutlineGroup(
        LabelForm form,
        FormRenderingContext context,
        MatrixStack root,
        CustomVertexConsumerProvider consumers,
        TextRenderer renderer,
        int light,
        float opacity,
        List<OutlineLine> lines,
        int x,
        int y,
        int w,
        int h,
        ColorPassPlan wholePlan,
        GlintTable shellGlint
    )
    {
        boolean glowing = !context.isPicking() && root != null;
        ColorBounds glowBounds = TextColorPass.bounds(LabelGlowPass.SCALE, x, y, w, h);
        ColorPassPlan formGlow = glowing ? VanillaFormColorPass.addedEffectsOf(wholePlan, glowBounds) : null;
        ShaderProgram emissiveProgram = glowing ? LabelGlowPass.emissiveText() : null;

        OutlineTextPass.Copy copy = (dx, dy, depth, argb, lineLight) ->
        {
            for (OutlineLine line : lines)
            {
                LabelGlowPass.drawVisible(renderer, line.text(), line.x() + dx, line.y() + dy, argb, false, context.stack.peek().getPositionMatrix(), consumers, TextRenderer.TextLayerType.NORMAL, 0, lineLight);
            }
        };
        OutlineTextPass.Flush emit = this.createFlush(consumers, emissiveProgram);

        OutlineTextPass.Geometry geometry = context.isPicking() || root == null || formGlow == null ? null : (layer, index, count) ->
        {
            if (!OutlineTextGeometry.eligible(layer))
            {
                return false;
            }

            if (FlatShellRoutes.faintAfterFrame() && OutlineAfterComposite.usesPackProgram() && opacity < FlatShellRoutes.FAINT)
            {
                return false;
            }

            OutlineTextGrid grid = this.silhouette(renderer, lines);

            if (grid == null)
            {
                return false;
            }

            Matrix4f toForm = new Matrix4f(root.peek().getPositionMatrix()).invert();
            ColorPassPlan steps = wholePlan.forLimb(null).visibleIn(glowBounds).shaderSteps();

            OutlineTextGeometry.draw(grid, layer, index, count, new Matrix4f(context.stack.peek().getPositionMatrix()), toForm, glowBounds, steps, root, opacity, light);

            return true;
        };

        if (context.isPicking() && OutlineBodyMask.drawing())
        {
            OutlineTextGrid whole = this.silhouette(renderer, lines);

            if (whole != null)
            {
                OutlineTextGeometry.drawIntoMask(whole, new Matrix4f(context.stack.peek().getPositionMatrix()));
            }
        }

        OutlineGradientAnchor anchor = root == null || context.isPicking() ? null : OutlineGroupShells.anchorFor(form, () -> glowBounds, root.peek().getPositionMatrix());

        OutlineGradientAnchor.with(anchor, () -> OutlineTextPass.draw(form, formGlow, opacity, context.isPicking(), light, copy, emit, geometry));

        if (root == null || context.isPicking())
        {
            return;
        }

        ColorPassPlan plan = VanillaFormColorPass.addedEffectsOf(wholePlan, glowBounds);

        OutlineTextGlow.glow(form, plan, opacity, false, glowBounds, root, copy, (program, tint, restricted, copies) ->
        {
            ShaderProgram effect = VanillaFormColorPass.shaderOf(program);

            if (effect == null || (!restricted && !FlatQuadGlow.isCapturing()))
            {
                return;
            }

            LabelGlowPass.redrawGlow(effect, tint, true, (r, g, b) -> copies.run(r, g, b));
        }, emit, geometry != null);

        OutlineTextGrid grid = geometry == null || !OutlineTextGeometry.needsRedraw(form, plan) ? null : this.silhouette(renderer, lines);

        if (grid != null)
        {
            OutlineTextGeometry.redraw(grid, form, plan, glowBounds, root, new Matrix4f(context.stack.peek().getPositionMatrix()), new Matrix4f(root.peek().getPositionMatrix()).invert(), opacity);
        }

        GlintTable glint = geometry == null ? null : shellGlint;
        OutlineTextGrid glinted = glint == null || glint.isEmpty() ? null : this.silhouette(renderer, lines);

        if (glinted != null)
        {
            Matrix4f glintMatrix = new Matrix4f(context.stack.peek().getPositionMatrix());
            int whole = OutlineGroupShells.premask();

            if (OutlineAfterComposite.usesPackProgram() && LabelGlowPass.isScreen())
            {
                VanillaFormColorPass.forcingNativePrograms(() -> GlintModelPass.forcingOwnProgram(() -> GlintModelPass.withBodyMask(whole, () -> OutlineTextGeometry.glint(glint, glinted, form, root, glintMatrix, opacity, light))));
            }
            else
            {
                GlintModelPass.withBodyMask(whole, () -> OutlineTextGeometry.glint(glint, glinted, form, root, glintMatrix, opacity, light));
            }
        }
    }

    private OutlineTextPass.Flush createFlush(CustomVertexConsumerProvider consumers, ShaderProgram emissiveProgram)
    {
        return (emission, depth) ->
        {
            GlStateManager._enableDepthTest();
            GlStateManager._depthFunc(GL11.GL_LESS);

            Consumer<RenderLayer> previous = CustomVertexConsumerProvider.getHijack();

            LabelGlowPass.setOffsetUnits(depth * LabelGlowPass.UNITS_PER_DEPTH);
            CustomVertexConsumerProvider.hijackVertexFormat((layer) ->
            {
                if (previous != null)
                {
                    previous.accept(layer);
                }

                LabelGlowPass.applyOffset();
            });
            LabelGlowPass.applyOffset();

            boolean emitted = emission > 0F && emissiveProgram != null;

            if (emission > 0F && !emitted)
            {
                ShaderDrawScope.setColor(1F + emission, 1F + emission, 1F + emission, 1F);
            }

            try (PackEmission boost = emitted ? new PackEmission(emissiveProgram, emission) : null)
            {
                consumers.draw();
            }
            finally
            {
                ShaderDrawScope.setColor(1F, 1F, 1F, 1F);
                LabelGlowPass.setOffsetUnits(0F);
                GlStateManager._disablePolygonOffset();
                GlStateManager._polygonOffset(0F, 0F);

                if (previous == null)
                {
                    CustomVertexConsumerProvider.clearRunnables();
                }
                else
                {
                    CustomVertexConsumerProvider.hijackVertexFormat(previous);
                }
            }

            GlStateManager._depthFunc(GL11.GL_LEQUAL);
        };
    }

    private List<OutlineTextGrid.Quad> glyphQuads(TextRenderer renderer, List<OutlineLine> lines)
    {
        List<String> key = lineKey(lines);

        if (!key.equals(this.glintKey))
        {
            this.glintKey = key;
            this.glintQuads = OutlineTextQuads.quadsOf((provider) ->
            {
                for (OutlineLine line : lines)
                {
                    renderer.draw(line.text(), line.x(), line.y(), 0xFFFFFFFF, false, new Matrix4f(), provider, TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
                }
            });
        }

        return this.glintQuads;
    }

    private OutlineTextGrid silhouette(TextRenderer renderer, List<OutlineLine> lines)
    {
        List<String> key = lineKey(lines);

        if (!key.equals(this.silhouetteKey))
        {
            this.silhouetteKey = key;
            this.silhouette = OutlineTextQuads.gridOf((provider) ->
            {
                for (OutlineLine line : lines)
                {
                    renderer.draw(line.text(), line.x(), line.y(), 0xFFFFFFFF, false, new Matrix4f(), provider, TextRenderer.TextLayerType.NORMAL, 0, LightmapTextureManager.MAX_LIGHT_COORDINATE);
                }
            });
        }

        return this.silhouette;
    }

    private static List<String> lineKey(List<OutlineLine> lines)
    {
        List<String> key = new ArrayList<>(lines.size());

        for (OutlineLine line : lines)
        {
            key.add(line.text() + "@" + line.x() + "," + line.y());
        }

        return key;
    }

    public record OutlineLine(String text, int x, int y)
    {}
}
