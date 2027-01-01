package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Map;

public class LetterboxPass
{
    public void render(Batcher2D batcher, int screenW, int screenH, Map<String, Double> values, Map<String, Integer> colorValues)
    {
        if (values == null)
        {
            return;
        }

        Double size = values.get(EffectsClip.LETTERBOX_SIZE);

        if (size == null || size <= 0D)
        {
            return;
        }

        int color = colorValues != null ? colorValues.getOrDefault(EffectsClip.LETTERBOX_COLOR, 0xFF000000) : 0xFF000000;
        float rotation = values.containsKey(EffectsClip.LETTERBOX_ROTATION) ? values.get(EffectsClip.LETTERBOX_ROTATION).floatValue() : 0F;
        float zoom = values.containsKey(EffectsClip.LETTERBOX_ZOOM) ? values.get(EffectsClip.LETTERBOX_ZOOM).floatValue() : 1F;
        float offsetX = values.containsKey(EffectsClip.LETTERBOX_OFFSET_X) ? values.get(EffectsClip.LETTERBOX_OFFSET_X).floatValue() : 0F;
        float offsetY = values.containsKey(EffectsClip.LETTERBOX_OFFSET_Y) ? values.get(EffectsClip.LETTERBOX_OFFSET_Y).floatValue() : 0F;

        float height = (float) (screenH * Math.max(0D, Math.min(0.5D, size)));
        int barH = (int) height;
        int edge = Colors.mulA(color, height - barH);

        if (height <= 0F)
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

        /* Bars that are turned or moved go on out of the picture, so its corners are covered too */
        int reach = rotation != 0F || offsetX != 0F || offsetY != 0F ? (screenW + screenH) * 2 : 0;

        /* Top and Bottom Bars */
        batcher.box(-reach, -reach, screenW + reach, barH, color);
        batcher.box(-reach, screenH - barH, screenW + reach, screenH + reach, color);

        /* The part of a pixel that is left, so a bar that moves slowly does not go pixel by pixel */
        if (height > barH && barH * 2 < screenH)
        {
            batcher.box(-reach, barH, screenW + reach, barH + 1, edge);
            batcher.box(-reach, screenH - barH - 1, screenW + reach, screenH - barH, edge);
        }

        if (transformed)
        {
            GuiMatrices.pop(graphics);
        }
    }
}
