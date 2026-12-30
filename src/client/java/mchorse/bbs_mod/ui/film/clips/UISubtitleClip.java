package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.camera.clips.hud.HudProperty;
import mchorse.bbs_mod.camera.clips.misc.SubtitleClip;
import mchorse.bbs_mod.client.hud.SubtitleTracks;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.text.style.TextSpans;
import mchorse.bbs_mod.text.style.TextStyle;
import mchorse.bbs_mod.text.style.TextStyleField;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.widgets.HudPropertyBinding;
import mchorse.bbs_mod.ui.film.clips.widgets.UIHudLayout;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
import mchorse.bbs_mod.ui.framework.elements.input.text.utils.TextLine;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIFontOverlayPanel;
import mchorse.bbs_mod.ui.text.UITextSpans;
import mchorse.bbs_mod.ui.text.UITextStyle;
import mchorse.bbs_mod.ui.text.UITextStyleLink;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.LinkedHashMap;
import java.util.Map;

/** Subtitle properties reuse HUD layout, binding, keyframe and persistent section controls. */
public final class UISubtitleClip extends UIClip<SubtitleClip>
{
    public UIHudLayout layout;
    public UIKeyframeEditor keyframes;
    public UITextarea<TextLine> text;
    public UIButton font;
    private UIToggle animateContent;
    private Map<HudProperty<Double>, UITrackpad> numbers;
    private Map<HudProperty<Color>, UIColor> colors;
    private Map<HudProperty<Boolean>, UIToggle> flags;
    private Map<String, UISection> groups;
    private UITextStyle style;
    private UITextSpans spans;
    private UITextStyleLink link;

    public UISubtitleClip(SubtitleClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        this.numbers = new LinkedHashMap<>();
        this.colors = new LinkedHashMap<>();
        this.flags = new LinkedHashMap<>();
        this.groups = new LinkedHashMap<>();
        this.layout = new UIHudLayout(this.clip, this.editor, this::fillData);
        this.keyframes = UIClip.inspect(new UIKeyframeEditor(consumer -> new UIFilmKeyframes(this.editor, consumer)), this.editor);
        this.keyframes.setUndoId("subtitle_keyframes");
        this.keyframes.view.duration(() -> this.clip.duration.get());
        this.animateContent = new UIToggle(UIKeys.HOTBAR.get("animate_content"), button ->
        {
            HudPropertyBinding.animate(this.editor, this.clip.animateContent, button.getValue());
            this.fillData();
        });
        UITextSpans.Access access = this.createSpanAccess();

        this.text = new UITextarea<TextLine>(value -> UITextSpans.writeText(access, value)).background();
        this.spans = new UITextSpans(this.text, access);
        this.text.h(80).tooltip(UIKeys.SUBTITLE.get("text"));
        this.font = new UIButton(UIKeys.FONT_DEFAULT, button ->
        {
            float tick = this.editor.getCursor() - this.clip.tick.get();
            String current = this.clip.content.font.sample(tick, this.clip.animateContent.get());

            UIFontOverlayPanel.open(this.getContext(), current, selected ->
            {
                HudPropertyBinding.write(this.editor, this.clip.content.font, selected);
                this.font.label = UIFontOverlayPanel.labelFor(selected);
            });
        });
        for (String group : new String[] {"text", "background", "shadow", "image"})
        {
            this.groups.put(group, new UISection(UIKeys.SUBTITLE.get(group)));
        }
        this.groups.get("text").addFields(this.text, UI.label(SubtitleTracks.label("font")), this.font);
        this.number(this.clip.content.size, 0.1D, 100D);
        this.number(this.clip.content.lineHeight, 1D, 200D);
        this.number(this.clip.content.maxWidth, 0D, 2000D);
        this.number(this.clip.content.alignment, 0D, 1D);
        this.number(this.clip.content.padding, 0D, 100D);
        this.number(this.clip.content.shadow, 0D, 32D);
        this.number(this.clip.content.imageScale, 0D, 100D);
        this.color(this.clip.content.color);
        this.color(this.clip.content.background);
        this.flag(this.clip.content.textShadow);
        this.flag(this.clip.content.opaque);
        this.flag(this.clip.content.imageRight);
        this.style = new UITextStyle(this.clip.content.style.keySet(), new UITextStyle.Access()
        {
            @Override
            public <T> T read(TextStyleField<T> field)
            {
                return UISubtitleClip.this.clip.content.getStyle(field).sample(UISubtitleClip.this.getTick(), UISubtitleClip.this.clip.animateContent.get());
            }

            @Override
            public <T> void write(TextStyleField<T> field, T value)
            {
                HudPropertyBinding.write(UISubtitleClip.this.editor, UISubtitleClip.this.clip.content.getStyle(field), value);
            }
        });
        this.link = new UITextStyleLink(() -> this.clip.content.link,
            (name) -> this.editor.editMultiple(this.clip.content, (content) -> BaseValue.edit(content, (value) -> value.link.pick(name, BBSMod.getTextStyles()))), this::fillData);
        this.groups.get("image").addFields(new UIButton(UIKeys.CAMERA_PANELS_SUBTITLE_IMAGE_PICK, button ->
            UITexturePicker.open(this.getContext(), this.clip.image.get(), link -> this.editor.editMultiple(this.clip.image, value -> value.set(link)))));
    }

    private UITextSpans.Access createSpanAccess()
    {
        return new UITextSpans.Access()
        {
            private <T> T sample(HudProperty<T> property)
            {
                return property.sample(UISubtitleClip.this.getTick(), UISubtitleClip.this.clip.animateContent.get());
            }

            @Override
            public String getText()
            {
                return this.sample(UISubtitleClip.this.clip.content.text);
            }

            @Override
            public String getFont()
            {
                return this.sample(UISubtitleClip.this.clip.content.font);
            }

            @Override
            public TextStyle getStyle()
            {
                TextStyle style = new TextStyle();

                UISubtitleClip.this.clip.content.style.forEach((field, property) -> style.set(field, this.sample(property)));

                return style;
            }

            @Override
            public TextSpans getSpans()
            {
                return UISubtitleClip.this.clip.content.spans.get();
            }

            @Override
            public void setSpans(TextSpans spans)
            {
                UISubtitleClip.this.editor.editMultiple(UISubtitleClip.this.clip.content.spans, (value) -> value.set(spans));
            }

            @Override
            public void setText(String text)
            {
                HudPropertyBinding.write(UISubtitleClip.this.editor, UISubtitleClip.this.clip.content.text, text);
            }
        };
    }

    private float getTick()
    {
        return this.editor.getCursor() - this.clip.tick.get();
    }

    private void number(HudProperty<Double> property, double min, double max)
    {
        UITrackpad field = new UITrackpad(value -> HudPropertyBinding.write(this.editor, property, value)).limit(min, max);
        field.tooltip(SubtitleTracks.label(property.getId()));
        this.numbers.put(property, field);
        this.groups.get(SubtitleTracks.category(property.getId())).addFields(UI.label(SubtitleTracks.label(property.getId())), field);
    }

    private void color(HudProperty<Color> property)
    {
        UIColor field = new UIColor(value -> HudPropertyBinding.write(this.editor, property, Color.rgba(value))).withAlpha();
        this.colors.put(property, field);
        this.groups.get(SubtitleTracks.category(property.getId())).addFields(UI.label(SubtitleTracks.label(property.getId())), field);
    }

    private void flag(HudProperty<Boolean> property)
    {
        UIToggle field = new UIToggle(SubtitleTracks.label(property.getId()), button -> HudPropertyBinding.write(this.editor, property, button.getValue()));
        this.flags.put(property, field);
        this.groups.get(SubtitleTracks.category(property.getId())).addFields(field);
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.panels.add(this.groups.get("text"), this.link, this.spans);
        this.style.getSections().forEach(this.panels::add);
        this.panels.add(this.layout.transform, this.layout.opacity, this.groups.get("background"),
            this.groups.get("shadow"), this.groups.get("image"),
            new UISection(UIKeys.CAMERA_PANELS_KEYFRAMES, this.layout.animate, this.animateContent,
                new UIButton(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES, button -> this.embedKeyframes(this.keyframes))));
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.layout.fill();
        float tick = this.getTick();
        boolean animated = this.clip.animateContent.get();
        this.animateContent.setValue(animated);
        String content = this.clip.content.text.sample(tick, animated);
        if (!content.equals(this.text.getText()))
        {
            this.text.setText(content);
        }
        this.font.label = UIFontOverlayPanel.labelFor(this.clip.content.font.sample(tick, animated));
        this.numbers.forEach((property, field) -> field.setValue(property.sample(tick, animated)));
        this.colors.forEach((property, field) -> field.setColor(property.sample(tick, animated).getARGBColor()));
        this.flags.forEach((property, field) -> field.setValue(property.sample(tick, animated)));
        this.style.fill();
        this.spans.fill();
        if (this.keyframes.view.getGraph().getSheets().isEmpty())
        {
            for (KeyframeChannel<Double> channel : this.clip.layout.channels())
            {
                this.keyframes.view.addSheet(new UIKeyframeSheet("subtitle/layout/" + channel.getId(), UIKeys.HOTBAR.get(channel.getId()), 0x55CCAA, false, channel, null));
            }
            for (HudProperty<?> property : this.clip.content.properties())
            {
                this.keyframes.view.addSheet(new UIKeyframeSheet("subtitle/content/" + property.getId(), SubtitleTracks.label(property.getId()), 0xDDDDFF, false, property.track, null));
            }
            this.keyframes.view.organizeTracks();
        }
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);
        if (this.keyframes.hasParent())
        {
            data.putString("embed", "subtitle_keyframes");
        }
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);
        if (data.getString("embed").equals("subtitle_keyframes"))
        {
            this.editor.embedView(this.keyframes);
        }
    }

    @Override
    public UIKeyframeEditor getKeyframeEmbedEditor()
    {
        return this.keyframes;
    }
}
