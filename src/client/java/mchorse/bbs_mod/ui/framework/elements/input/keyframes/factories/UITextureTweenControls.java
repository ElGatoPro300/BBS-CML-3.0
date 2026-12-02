package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UICirculate;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UITextureTweenOrigin3DPicker;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenMode;
import mchorse.bbs_mod.utils.keyframes.texture.TextureTweenPbrFormat;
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
        modeButton.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_MODE_TOOLTIP);

        scroll.add(modeButton.marginTop(6));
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

        if (mode == TextureTweenMode.PIXEL_DISSOLVE || mode == TextureTweenMode.DISSIPATION)
        {
            UIToggle reverseToggle = new UIToggle(UIKeys.KEYFRAMES_TEXTURE_TWEEN_REVERSE, settings.isReverse(), (b) ->
            {
                boolean value = b.getValue();

                applyToSelected(editor, keyframe, (s) -> s.setReverse(value));
            });

            reverseToggle.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_REVERSE_TOOLTIP);
            container.add(reverseToggle);

            int initialSize = settings.getBlockSize();
            UILabel blockSizeLabel = UI.label(UIKeys.KEYFRAMES_TEXTURE_TWEEN_BLOCK_SIZE.format(initialSize, initialSize));
            blockSizeLabel.marginTop(4);
            UITrackpad blockSize = new UITrackpad((v) ->
            {
                int size = Math.max(1, Math.min(64, v.intValue()));

                blockSizeLabel.label = UIKeys.KEYFRAMES_TEXTURE_TWEEN_BLOCK_SIZE.format(size, size);
                applyToSelected(editor, keyframe, (s) -> s.setBlockSize(size));
            });

            blockSize.integer().limit(1D, 64D).values(1D, 1D, 4D).setValue(initialSize);
            blockSize.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_BLOCK_SIZE_TOOLTIP);
            container.add(blockSizeLabel);
            container.add(blockSize);
        }

        if (mode == TextureTweenMode.DISSIPATION)
        {
            appendDissipationControls(container, keyframe, editor, settings);
        }

        appendFlashControls(scroll, container, keyframe, editor, settings);

        scroll.resize();
    }

    private static void appendDissipationControls(
        UIElement container,
        Keyframe<Link> keyframe,
        UIKeyframes editor,
        TextureTweenSettings settings
    )
    {
        UIToggle replaceToggle = new UIToggle(UIKeys.KEYFRAMES_TEXTURE_TWEEN_REPLACE, settings.isReplace(), (b) ->
        {
            boolean value = b.getValue();

            applyToSelected(editor, keyframe, (s) -> s.setReplace(value));
        });

        replaceToggle.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_REPLACE_TOOLTIP);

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
        originX.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN_X);
        originY.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN_Y);
        originZ.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN_Z);

        UIButton openPicker = new UIButton(UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN, (b) ->
        {
            UITextureTweenOrigin3DPicker.openOverlay(
                b.getContext(),
                () -> resolveTargetModelForm(editor, keyframe),
                keyframe::getValue,
                () -> TextureTweenSettings.of(keyframe) == null ? null : TextureTweenSettings.of(keyframe).style(),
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
        });

        openPicker.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_ORIGIN_TOOLTIP);

        UITrackpad edgeHardness = new UITrackpad((v) ->
        {
            float hardness = Math.max(0F, Math.min(1F, v.floatValue() / 100F));

            applyToSelected(editor, keyframe, (s) -> s.setEdgeHardness(hardness));
        });

        edgeHardness.integer().limit(0D, 100D).values(5D, 1D, 10D).setValue(Math.round(settings.getEdgeHardness() * 100F));
        edgeHardness.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_EDGE_HARDNESS_TOOLTIP);

        container.add(replaceToggle);
        container.add(UI.label(UIKeys.KEYFRAMES_TEXTURE_TWEEN_EDGE_HARDNESS).marginTop(4));
        container.add(edgeHardness);
        container.add(openPicker.marginTop(4));
        container.add(UI.row(originX, originY, originZ));
    }

    private static void appendFlashControls(
        UIScrollView scroll,
        UIElement container,
        Keyframe<Link> keyframe,
        UIKeyframes editor,
        TextureTweenSettings settings
    )
    {
        UIElement flashDetailsHolder = UI.column();
        UIColor flashColor = new UIColor((c) ->
        {
            int rgb = c & 0xFFFFFF;

            applyToSelected(editor, keyframe, (s) -> s.setFlashColor(rgb));
        });

        flashColor.setColor(new Color().set(settings.getFlashColor(), false).getARGBColor());
        flashColor.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_FLASH_COLOR_TOOLTIP);

        UIElement glowDetailsHolder = UI.column();
        UICirculate pbrFormat = new UICirculate((b) ->
        {
            int format = TextureTweenPbrFormat.clamp(b.getValue());

            applyToSelected(editor, keyframe, (s) -> s.setPbrFormat(format));
        });

        pbrFormat.addLabel(UIKeys.KEYFRAMES_TEXTURE_TWEEN_PBR_FORMAT_LABPBR);
        pbrFormat.addLabel(UIKeys.KEYFRAMES_TEXTURE_TWEEN_PBR_FORMAT_SEUSPBR);
        pbrFormat.addLabel(UIKeys.KEYFRAMES_TEXTURE_TWEEN_PBR_FORMAT_BOTH);
        pbrFormat.setValue(settings.getPbrFormat());
        pbrFormat.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_PBR_FORMAT_TOOLTIP);

        UITrackpad glowStrength = new UITrackpad((v) ->
        {
            float strength = Math.max(0F, Math.min(2F, v.floatValue() / 100F));

            applyToSelected(editor, keyframe, (s) -> s.setPbrGlowStrength(strength));
        });

        glowStrength.integer().limit(0D, 200D).values(5D, 1D, 10D).setValue(Math.round(settings.getPbrGlowStrength() * 100F));
        glowStrength.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_PBR_GLOW_STRENGTH_TOOLTIP);

        UIToggle pbrGlowToggle = new UIToggle(UIKeys.KEYFRAMES_TEXTURE_TWEEN_PBR_GLOW, settings.isPbrGlow(), (b) ->
        {
            boolean enabled = b.getValue();

            applyToSelected(editor, keyframe, (s) -> s.setPbrGlow(enabled));
            updateGlowDetailsVisibility(scroll, glowDetailsHolder, pbrFormat, glowStrength, enabled);
        });

        pbrGlowToggle.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_PBR_GLOW_TOOLTIP);

        UIToggle flashToggle = new UIToggle(UIKeys.KEYFRAMES_TEXTURE_TWEEN_FLASH, settings.isFlash(), (b) ->
        {
            boolean enabled = b.getValue();

            applyToSelected(editor, keyframe, (s) -> s.setFlash(enabled));
            updateFlashDetailsVisibility(
                scroll,
                flashDetailsHolder,
                flashColor,
                pbrGlowToggle,
                glowDetailsHolder,
                pbrFormat,
                glowStrength,
                enabled,
                pbrGlowToggle.getValue()
            );
        });

        flashToggle.tooltip(UIKeys.KEYFRAMES_TEXTURE_TWEEN_FLASH_TOOLTIP);

        container.add(flashToggle);
        container.add(flashDetailsHolder);
        updateFlashDetailsVisibility(
            scroll,
            flashDetailsHolder,
            flashColor,
            pbrGlowToggle,
            glowDetailsHolder,
            pbrFormat,
            glowStrength,
            settings.isFlash(),
            settings.isPbrGlow()
        );
    }

    private static void updateFlashDetailsVisibility(
        UIScrollView scroll,
        UIElement holder,
        UIColor colorInput,
        UIToggle pbrGlowToggle,
        UIElement glowDetailsHolder,
        UICirculate pbrFormat,
        UITrackpad strengthInput,
        boolean flashEnabled,
        boolean glowEnabled
    )
    {
        holder.removeAll();

        if (flashEnabled)
        {
            holder.add(UI.label(UIKeys.KEYFRAMES_TEXTURE_TWEEN_FLASH_COLOR).marginTop(4));
            holder.add(colorInput);
            holder.add(pbrGlowToggle.marginTop(4));
            holder.add(glowDetailsHolder);
            updateGlowDetailsVisibility(scroll, glowDetailsHolder, pbrFormat, strengthInput, glowEnabled);
        }

        scroll.resize();
    }

    private static void updateGlowDetailsVisibility(
        UIScrollView scroll,
        UIElement holder,
        UICirculate pbrFormat,
        UITrackpad strengthInput,
        boolean enabled
    )
    {
        holder.removeAll();

        if (enabled)
        {
            holder.add(UI.label(UIKeys.KEYFRAMES_TEXTURE_TWEEN_PBR_FORMAT).marginTop(4));
            holder.add(pbrFormat);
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
