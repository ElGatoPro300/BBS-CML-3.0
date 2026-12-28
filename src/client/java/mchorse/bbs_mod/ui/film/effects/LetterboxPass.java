package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;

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
        MatrixStack stack = batcher.getContext().getMatrices();

        if (transformed)
        {
            stack.push();
            stack.translate(offsetX * screenW, offsetY * screenH, 0F);
            stack.translate(screenW / 2F, screenH / 2F, 0F);
            stack.multiply(RotationAxis.POSITIVE_Z.rotation(MathUtils.toRad(rotation)));
            stack.scale(zoom <= 0F ? 1F : zoom, zoom <= 0F ? 1F : zoom, 1F);
            stack.translate(-screenW / 2F, -screenH / 2F, 0F);
        }

        /* Bars that are turned or moved go on out of the picture, so its corners are covered too */
        int reach = rotation != 0F || offsetX != 0F || offsetY != 0F ? (screenW + screenH) * 2 : 0;

        /* Top and Bottom Bars */
        batcher.box(-reach, -reach, screenW + reach, barH, color);
        batcher.box(-reach, screenH - barH, screenW + reach, screenH + reach, color);

        if (transformed)
        {
            stack.pop();
        }
    }
}
