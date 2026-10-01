package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix3x2fStack;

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

        int barH = (int) Math.round(screenH * Math.max(0D, Math.min(0.5D, size)));

        if (barH <= 0)
        {
            return;
        }

        boolean transformed = rotation != 0F || zoom != 1F || offsetX != 0F || offsetY != 0F;
        Matrix3x2fStack stack = batcher.getContext().getMatrices();

        if (transformed)
        {
            stack.pushMatrix();
            stack.translate(offsetX * screenW, offsetY * screenH);
            stack.translate(screenW / 2F, screenH / 2F);
            stack.rotate(MathUtils.toRad(rotation));
            stack.scale(zoom <= 0F ? 1F : zoom, zoom <= 0F ? 1F : zoom);
            stack.translate(-screenW / 2F, -screenH / 2F);
        }

        /* Top and Bottom Bars */
        batcher.box(0, 0, screenW, barH, color);
        batcher.box(0, screenH - barH, screenW, screenH, color);

        if (transformed)
        {
            stack.popMatrix();
        }
    }
}
