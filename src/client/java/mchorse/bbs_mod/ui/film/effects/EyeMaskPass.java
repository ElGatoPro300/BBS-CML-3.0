package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Map;

public class EyeMaskPass
{
    /** From this size on the eyelids are drawn whole. */
    private static final float APPEARS = 0.1F;

    public void render(Batcher2D batcher, int screenW, int screenH, Map<String, Double> values, Map<String, Integer> colorValues)
    {
        if (values == null)
        {
            return;
        }

        Double size = values.get(EffectsClip.EYE_SIZE);

        if (size == null || size <= 0D)
        {
            return;
        }

        int color = colorValues != null ? colorValues.getOrDefault(EffectsClip.EYE_COLOR, 0xFF000000) : 0xFF000000;
        float widthFactor = values.containsKey(EffectsClip.EYE_WIDTH) ? values.get(EffectsClip.EYE_WIDTH).floatValue() : 1F;
        float smoothness = values.containsKey(EffectsClip.EYE_SMOOTHNESS) ? values.get(EffectsClip.EYE_SMOOTHNESS).floatValue() : 0.5F;
        float rotation = values.containsKey(EffectsClip.EYE_ROTATION) ? values.get(EffectsClip.EYE_ROTATION).floatValue() : 0F;
        float zoom = values.containsKey(EffectsClip.EYE_ZOOM) ? values.get(EffectsClip.EYE_ZOOM).floatValue() : 1F;
        float offsetX = values.containsKey(EffectsClip.EYE_OFFSET_X) ? values.get(EffectsClip.EYE_OFFSET_X).floatValue() : 0F;
        float offsetY = values.containsKey(EffectsClip.EYE_OFFSET_Y) ? values.get(EffectsClip.EYE_OFFSET_Y).floatValue() : 0F;

        float eyeSize = size.floatValue();
        float open = Math.max(0F, 1F - eyeSize);

        if (open <= 0.001F)
        {
            batcher.box(0, 0, screenW, screenH, color);

            return;
        }

        if (open >= 1F)
        {
            return;
        }

        boolean transformed = rotation != 0F || zoom != 1F || offsetX != 0F || offsetY != 0F;
        GuiGraphicsExtractor graphics = batcher.getContext();

        if (transformed)
        {
            GuiMatrices.push(graphics);
            GuiMatrices.translate(graphics, offsetX * screenW, offsetY * screenH);
            GuiMatrices.translate(graphics, screenW / 2F, screenH / 2F);
            GuiMatrices.rotate(graphics, MathUtils.toRad(rotation));
            GuiMatrices.scale(graphics, zoom <= 0F ? 1F : zoom, zoom <= 0F ? 1F : zoom);
            GuiMatrices.translate(graphics, -screenW / 2F, -screenH / 2F);
        }

        /* The eyelids touch the corners of the picture from the first moment, so they come in with their opacity too */
        renderMask(batcher, screenW, screenH, open, widthFactor, smoothness, Colors.mulA(color, Math.min(1F, eyeSize / APPEARS)));

        if (transformed)
        {
            GuiMatrices.pop(graphics);
        }
    }

    private void renderMask(Batcher2D batcher, int screenW, int screenH, float open, float widthFactor, float smoothness, int color)
    {
        float halfW = (screenW / 2F) * Math.max(0.01F, widthFactor);
        float halfH = (screenH / 2F) * open;
        float centerX = screenW / 2F;
        float centerY = screenH / 2F;

        if (open > 0.3F && widthFactor > 0F)
        {
            double aspect = Math.sqrt(1D + Math.pow(screenW / (double) screenH / widthFactor, 2D));
            float eased = Math.min(1F, (open - 0.3F) / 0.7F);
            float scale = 1F + ((float) aspect - 1F) * eased;

            halfW *= scale;
            halfH *= scale;
        }

        float inner = 1F - MathUtils.clamp(smoothness, 0F, 1F);
        float halfWIn = halfW * inner;
        float halfHIn = halfH * inner;
        boolean feather = inner < 1F;
        int transparent = Colors.setA(color, 0F);

        int spanStart = -1;

        for (int y = 0; y <= screenH; y++)
        {
            if (y < screenH && Math.abs((y + 0.5F) - centerY) / halfH >= 1F)
            {
                if (spanStart < 0)
                {
                    spanStart = y;
                }

                continue;
            }

            if (spanStart >= 0)
            {
                batcher.box(0F, spanStart, screenW, y, color);
                spanStart = -1;
            }

            if (y >= screenH)
            {
                break;
            }

            float dy = Math.abs((y + 0.5F) - centerY);
            float vy = dy / halfH;
            float halfEllipseW = halfW * (float) Math.sqrt(Math.max(0D, 1D - (double) vy * vy));
            int ellLeft = (int) Math.ceil(centerX - halfEllipseW);
            int ellRight = (int) Math.floor(centerX + halfEllipseW);

            if (feather)
            {
                float halfInnerW = 0F;

                if (halfHIn > 0F && dy < halfHIn)
                {
                    float viy = dy / halfHIn;
                    halfInnerW = halfWIn * (float) Math.sqrt(Math.max(0D, 1D - (double) viy * viy));
                }

                int inLeft = (int) Math.ceil(centerX - halfInnerW);
                int inRight = (int) Math.floor(centerX + halfInnerW);

                if (ellLeft > 0)
                {
                    batcher.box(0, y, ellLeft, y + 1, color);
                }

                if (inLeft > ellLeft)
                {
                    batcher.gradientHBox(ellLeft, y, inLeft, y + 1, color, transparent);
                }

                if (ellRight > inRight)
                {
                    batcher.gradientHBox(inRight, y, ellRight, y + 1, transparent, color);
                }

                if (screenW > ellRight)
                {
                    batcher.box(ellRight, y, screenW, y + 1, color);
                }
            }
            else
            {
                if (ellLeft > 0)
                {
                    batcher.box(0, y, ellLeft, y + 1, color);
                }

                if (screenW > ellRight)
                {
                    batcher.box(ellRight, y, screenW, y + 1, color);
                }
            }
        }
    }
}
