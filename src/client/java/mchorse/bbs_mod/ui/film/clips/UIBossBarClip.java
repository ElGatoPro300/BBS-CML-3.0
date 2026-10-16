package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.hud.BossBarClip;
import mchorse.bbs_mod.camera.clips.hud.BossBarContent;
import mchorse.bbs_mod.camera.clips.hud.HudProperty;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.widgets.HudPropertyBinding;
import mchorse.bbs_mod.ui.film.clips.widgets.UIHudLayout;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/** Boss bar editor composes shared layout, content bindings and keyframe controls. */
public final class UIBossBarClip extends UIClip<BossBarClip>
{
    public UIHudLayout layout;
    public UIKeyframeEditor keyframes;
    public UITextbox text;
    public UITrackpad progress;
    private UIToggle animateContent;
    private UIButton style;
    private UIColor tint;
    private UIColor textColor;
    private UITrackpad textSize;
    private UIToggle shadow;
    private UISection contentSection;
    private UISection textSection;
    private UISection animationSection;

    public UIBossBarClip(BossBarClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        this.layout = new UIHudLayout(this.clip, this.editor, this::fillData);
        this.keyframes = new UIKeyframeEditor(consumer -> new UIFilmKeyframes(this.editor, consumer));
        this.keyframes.setUndoId("boss_bar_keyframes");
        this.keyframes.view.duration(() -> this.clip.duration.get());
        this.animateContent = new UIToggle(UIKeys.HOTBAR.get("animate_content"), button ->
        {
            HudPropertyBinding.animate(this.editor, this.clip.animateContent, button.getValue());
            this.fillData();
        });
        this.animationSection = new UISection(UIKeys.CAMERA_PANELS_KEYFRAMES, this.layout.animate, this.animateContent,
            new UIButton(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES, button -> this.editor.embedView(this.keyframes)));
        this.text = new UITextbox(1000, value -> HudPropertyBinding.write(this.editor, this.clip.content.text, value));
        this.text.tooltip(UIKeys.BOSS_BAR.get("text"));
        this.progress = new UITrackpad(value -> this.write(this.clip.content.progress, value / 100D)).limit(0D, 100D);
        this.progress.tooltip(UIKeys.BOSS_BAR.get("progress"));
        this.style = new UIButton(UIKeys.BOSS_BAR.get("style"), button -> this.choose(this.clip.content.style, 5));
        this.tint = new UIColor(value ->
        {
            HudPropertyBinding.write(this.editor, this.clip.content.palette, 6D);
            HudPropertyBinding.write(this.editor, this.clip.content.tint, Color.rgba(value));
            this.fillData();
        }).withAlpha();
        this.textColor = new UIColor(value -> this.write(this.clip.content.textColor, Color.rgba(value))).withAlpha();
        this.textSize = new UITrackpad(value -> this.write(this.clip.content.textSize, value)).limit(0.25D, 4D);
        this.shadow = new UIToggle(UIKeys.CAMERA_PANELS_SUBTITLE_TEXT_SHADOW, button -> this.write(this.clip.content.shadow, button.getValue()));
        UIButton presets = new UIButton(UIKeys.BOSS_BAR.get("presets"), button -> this.getContext().replaceContextMenu(menu ->
        {
            menu.action(Icons.CONSOLE, UIKeys.BOSS_BAR.get("preset_dragon"), () -> this.applyPalette(0, true));
            menu.action(Icons.CONSOLE, UIKeys.BOSS_BAR.get("preset_wither"), () -> this.applyPalette(5, true));
        }));
        this.contentSection = new UISection(UIKeys.BOSS_BAR.get("bar"), presets, UI.label(UIKeys.BOSS_BAR.get("progress")), this.progress,
            UI.label(UIKeys.BOSS_BAR.get("style")), this.style,
            UI.label(UIKeys.BOSS_BAR.get("tint")), this.tint);
        this.textSection = new UISection(UIKeys.BOSS_BAR.get("text"), this.text,
            UI.label(UIKeys.BOSS_BAR.get("text_color")), this.textColor,
            UI.label(UIKeys.CAMERA_PANELS_SUBTITLE_SIZE), this.textSize, this.shadow);
    }

    private void choose(HudProperty<Double> property, int count)
    {
        this.getContext().replaceContextMenu(menu ->
        {
            for (int i = 0; i < count; i++)
            {
                int index = i;
                menu.action(Icons.CONSOLE, option(property, index), () ->
                {
                    if (property == this.clip.content.palette)
                    {
                        this.applyPalette(index, false);
                    }
                    else
                    {
                        this.write(property, (double) index);
                    }
                });
            }
        });
    }

    private void applyPalette(int palette, boolean continuous)
    {
        HudPropertyBinding.write(this.editor, this.clip.content.palette, (double) palette);
        HudPropertyBinding.write(this.editor, this.clip.content.tint, Color.rgba(0xFFFFFFFF));
        if (continuous)
        {
            HudPropertyBinding.write(this.editor, this.clip.content.style, 0D);
        }
        this.fillData();
    }

    private static IKey option(HudProperty<Double> property, int index)
    {
        if (property.getId().equals("palette"))
        {
            return UIKeys.BOSS_BAR.get("palette_" + index);
        }
        return index == 0 ? UIKeys.BOSS_BAR.get("solid")
            : UIKeys.BOSS_BAR.get("segments").format(switch (index) { case 1 -> 6; case 2 -> 10; case 3 -> 12; default -> 20; });
    }

    private <T> void write(HudProperty<T> property, T value)
    {
        HudPropertyBinding.write(this.editor, property, value);
        this.fillData();
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.panels.add(this.contentSection, this.textSection, this.layout.transform, this.layout.opacity, this.animationSection);
    }

    @Override
    public void fillData()
    {
        super.fillData();
        float tick = this.editor.getCursor() - this.clip.tick.get();
        boolean animated = this.clip.animateContent.get();
        BossBarContent.State state = this.clip.content.sample(tick, animated);
        this.layout.fill();
        this.animateContent.setValue(animated);
        this.text.setText(this.clip.content.text.sample(tick, animated));
        this.progress.setValue(this.clip.content.progress.sample(tick, animated) * 100D);
        this.style.label = option(this.clip.content.style, state.style());
        this.tint.setColor(this.clip.content.tint.sample(tick, animated).getARGBColor());
        this.textColor.setColor(this.clip.content.textColor.sample(tick, animated).getARGBColor());
        this.textSize.setValue(this.clip.content.textSize.sample(tick, animated));
        this.shadow.setValue(this.clip.content.shadow.sample(tick, animated));
        if (this.keyframes.view.getGraph().getSheets().isEmpty())
        {
            for (KeyframeChannel<Double> channel : this.clip.layout.channels())
            {
                this.keyframes.view.addSheet(new UIKeyframeSheet("boss/layout/" + channel.getId(), UIKeys.HOTBAR.get(channel.getId()), 0x55CCAA, false, channel, null));
            }
            for (HudProperty<?> property : this.clip.content.properties())
            {
                IKey label = property == this.clip.content.textSize ? UIKeys.CAMERA_PANELS_SUBTITLE_SIZE
                    : property == this.clip.content.shadow ? UIKeys.CAMERA_PANELS_SUBTITLE_TEXT_SHADOW : UIKeys.BOSS_BAR.get(property.getId());
                this.keyframes.view.addSheet(new UIKeyframeSheet("boss/content/" + property.getId(), label, 0xEE88BB, false, property.track, null));
            }
            this.keyframes.view.organizeTracks();
        }
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);
        if (data.getString("embed").equals("boss_bar_keyframes"))
        {
            this.editor.embedView(this.keyframes);
        }
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);
        if (this.keyframes.hasParent())
        {
            data.putString("embed", "boss_bar_keyframes");
        }
    }

    @Override
    public UIKeyframeEditor getKeyframeEmbedEditor()
    {
        return this.keyframes;
    }
}
