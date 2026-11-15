package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UITextureTweenOrigin3DPicker;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenSettings;

import java.util.function.Consumer;

public final class UITextureTweenControls
{
    private UITextureTweenControls()
    {}

    public static void appendControls(UIScrollView scroll, Keyframe<Link> keyframe, UIKeyframes editor)
    {
        BaseValue parent = keyframe.getParent();

        if (parent == null || !TextureTweenMode.isTextureChannel(parent.getId()))
        {
            return;
        }

        UIKeyframeSheet sheet = editor.getGraph().getSheet(keyframe);

        if (sheet == null || sheet.property == null)
        {
            return;
        }

        Form ownerForm = FormUtils.getForm(sheet.property);

        if (!(ownerForm instanceof ModelForm))
        {
            return;
        }

        TextureTweenSettings settings = TextureTweenSettings.of(keyframe);

        if (settings == null)
        {
            return;
        }

        UIElement dynamicContainer = UI.column();

        UICirculate modeButton = new UICirculate((b) ->
        {
            int nextMode = TextureTweenMode.clamp(b.getValue());

            applyToSelected(editor, keyframe, (s) -> s.setMode(nextMode));
            rebuildDynamicFields(scroll, dynamicContainer, keyframe, editor, nextMode);
        });

        modeButton.addLabel(UIKeys.KEYFRAMES_TEXTURE_TWEEN_MODE_COLOR);
        modeButton.addLabel(UIKeys.KEYFRAMES_TEXTURE_TWEEN_MODE_PIXEL_DISSOLVE);
        modeButton.addLabel(UIKeys.KEYFRAMES_TEXTURE_TWEEN_MODE_DISSIPATE);
        modeButton.addLabel(UIKeys.KEYFRAMES_TEXTURE_TWEEN_MODE_OFF);
        modeButton.setValue(settings.getMode());

        scroll.add(UI.label(UIKeys.KEYFRAMES_TEXTURE_TWEEN_MODE_TOOLTIP).marginTop(6));
        scroll.add(modeButton);
        scroll.add(dynamicContainer);

        rebuildDynamicFields(scroll, dynamicContainer, keyframe, editor, settings.getMode());
    }

    private static void rebuildDynamicFields(
        UIScrollView scroll,
        UIElement container,
        Keyframe<Link> keyframe,
        UIKeyframes editor,
        int mode
    )
    {
        container.removeAll();

        TextureTweenSettings settings = TextureTweenSettings.of(keyframe);

        if (settings == null || mode == TextureTweenMode.DIRECT_REPLACEMENT)
        {
            scroll.resize();
            return;
        }

        UIToggle reverseToggle = new UIToggle(UIKeys.KEYFRAMES_TEXTURE_TWEEN_REVERSE, settings.isReverse(), (b) ->
        {
            boolean value = b.getValue();

            applyToSelected(editor, keyframe, (s) -> s.setReverse(value));
        });

        container.add(reverseToggle);

        if (mode == TextureTweenMode.PIXEL_DISSOLVE || mode == TextureTweenMode.DISSIPATION)
        {
            UITrackpad blockSize = new UITrackpad((v) ->
            {
                int size = Math.max(1, Math.min(64, v.intValue()));

                applyToSelected(editor, keyframe, (s) -> s.setBlockSize(size));
            });

            blockSize.integer().limit(1D, 64D).values(1D, 1D, 4D).setValue(settings.getBlockSize());
            container.add(UI.label(UIKeys.KEYFRAMES_TEXTURE_TWEEN_BLOCK_SIZE).marginTop(4));
            container.add(blockSize);
        }

        if (mode == TextureTweenMode.DISSIPATION)
        {
            UIToggle replaceToggle = new UIToggle(UIKeys.KEYFRAMES_TEXTURE_TWEEN_REPLACE, settings.isReplace(), (b) ->
            {
                boolean value = b.getValue();

                applyToSelected(editor, keyframe, (s) -> s.setReplace(value));
            });

            UITrackpad originX = new UITrackpad((v) ->
            {
                float x = clamp01(v.floatValue());

                applyToSelected(editor, keyframe, (s) -> s.setOriginX(x));
            });
            UITrackpad originY = new UITrackpad((v) ->
            {
                float y = clamp01(v.floatValue());

                applyToSelected(editor, keyframe, (s) -> s.setOriginY(y));
            });
            UITrackpad originZ = new UITrackpad((v) ->
            {
                float z = clamp01(v.floatValue());

                applyToSelected(editor, keyframe, (s) -> s.setOriginZ(z));
            });

            originX.limit(0D, 1D).values(0.05D, 0.01D, 0.1D).setValue(settings.getOriginX());
            originY.limit(0D, 1D).values(0.05D, 0.01D, 0.1D).setValue(settings.getOriginY());
            originZ.limit(0D, 1D).values(0.05D, 0.01D, 0.1D).setValue(settings.getOriginZ());

            UITextureTweenOrigin3DPicker picker = new UITextureTweenOrigin3DPicker(
                () -> resolveTargetModelForm(editor, keyframe),
                keyframe::getValue,
                () -> TextureTweenSettings.of(keyframe),
                (picked) ->
                {
                    originX.setValue(picked.x);
                    originY.setValue(picked.y);
                    originZ.setValue(picked.z);

                    applyToSelected(editor, keyframe, (s) ->
                    {
                        s.setOriginX(picked.x);
                        s.setOriginY(picked.y);
                        s.setOriginZ(picked.z);
                    });
                }
            );

            container.add(replaceToggle);
            container.add(UI.label(UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN).marginTop(4));
            container.add(UI.row(originX, originY, originZ));
            container.add(UI.label(UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN_TOOLTIP).marginTop(4));
            container.add(picker);
        }

        UIElement flashColorHolder = UI.column();
        UIColor flashColor = new UIColor((c) ->
        {
            int rgb = c & 0xFFFFFF;

            applyToSelected(editor, keyframe, (s) -> s.setFlashColor(rgb));
        });

        flashColor.setColor(new Color().set(settings.getFlashColor(), false).getARGBColor());

        UIToggle flashToggle = new UIToggle(UIKeys.KEYFRAMES_TEXTURE_TWEEN_FLASH, settings.isFlash(), (b) ->
        {
            boolean enabled = b.getValue();

            applyToSelected(editor, keyframe, (s) -> s.setFlash(enabled));
            updateFlashColorVisibility(scroll, flashColorHolder, flashColor, enabled);
        });

        container.add(flashToggle);
        container.add(flashColorHolder);
        updateFlashColorVisibility(scroll, flashColorHolder, flashColor, settings.isFlash());

        UIElement glowStrengthHolder = UI.column();
        UITrackpad glowStrength = new UITrackpad((v) ->
        {
            float strength = Math.max(0F, Math.min(2F, v.floatValue()));

            applyToSelected(editor, keyframe, (s) -> s.setPbrGlowStrength(strength));
        });

        glowStrength.limit(0D, 2D).values(0.05D, 0.01D, 0.2D).setValue(settings.getPbrGlowStrength());

        UIToggle pbrGlowToggle = new UIToggle(UIKeys.KEYFRAMES_TEXTURE_TWEEN_PBR_GLOW, settings.isPbrGlow(), (b) ->
        {
            boolean enabled = b.getValue();

            applyToSelected(editor, keyframe, (s) -> s.setPbrGlow(enabled));
            updateGlowStrengthVisibility(scroll, glowStrengthHolder, glowStrength, enabled);
        });

        container.add(pbrGlowToggle);
        container.add(glowStrengthHolder);
        updateGlowStrengthVisibility(scroll, glowStrengthHolder, glowStrength, settings.isPbrGlow());

        scroll.resize();
    }

    private static void updateFlashColorVisibility(
        UIScrollView scroll,
        UIElement holder,
        UIColor colorInput,
        boolean enabled
    )
    {
        holder.removeAll();

        if (enabled)
        {
            holder.add(UI.label(UIKeys.KEYFRAMES_TEXTURE_TWEEN_FLASH_COLOR).marginTop(4));
            holder.add(colorInput);
        }

        scroll.resize();
    }

    private static void updateGlowStrengthVisibility(
        UIScrollView scroll,
        UIElement holder,
        UITrackpad strengthInput,
        boolean enabled
    )
    {
        holder.removeAll();

        if (enabled)
        {
            holder.add(UI.label(UIKeys.KEYFRAMES_TEXTURE_TWEEN_PBR_GLOW_STRENGTH).marginTop(4));
            holder.add(strengthInput);
        }

        scroll.resize();
    }

    private static void applyToSelected(UIKeyframes editor, Keyframe<Link> fallback, Consumer<TextureTweenSettings> mutator)
    {
        boolean appliedAny = false;

        for (UIKeyframeSheet sheet : editor.getGraph().getSheets())
        {
            if (sheet.channel == null || !TextureTweenMode.isTextureChannel(sheet.channel.getId()))
            {
                continue;
            }

            for (Keyframe<?> selected : sheet.selection.getSelected())
            {
                TextureTweenSettings settings = TextureTweenSettings.of(selected);

                if (settings != null)
                {
                    selected.preNotify();
                    mutator.accept(settings);
                    selected.postNotify();
                    appliedAny = true;
                }
            }
        }

        if (!appliedAny)
        {
            TextureTweenSettings settings = TextureTweenSettings.of(fallback);

            if (settings != null)
            {
                fallback.preNotify();
                mutator.accept(settings);
                fallback.postNotify();
            }
        }
    }

    private static ModelForm resolveTargetModelForm(UIKeyframes editor, Keyframe<Link> keyframe)
    {
        UIKeyframeSheet sheet = editor.getGraph().getSheet(keyframe);

        if (sheet == null || sheet.property == null)
        {
            return null;
        }

        Form form = FormUtils.getForm(sheet.property);

        return form instanceof ModelForm modelForm ? modelForm : null;
    }

    private static float clamp01(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}
