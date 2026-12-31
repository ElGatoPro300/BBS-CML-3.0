package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.camera.clips.hud.HudContent;
import mchorse.bbs_mod.camera.clips.hud.HudLayout;
import mchorse.bbs_mod.camera.clips.hud.HudOverlayClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.clips.SubtitleClipMigrator;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.InterpolationMigration;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.text.style.TextSpans;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.ArrayList;
import java.util.List;

public class SubtitleClip extends HudOverlayClip
{
    public final HudLayout layout = new HudLayout("layout", 480, 100);
    public final SubtitleContent content = new SubtitleContent("content");
    public final ValueBoolean animateContent = new ValueBoolean("animate_content", false);
    public final ValueBoolean legacyLayout = new ValueBoolean("legacy_layout", false);
    public final ValueDouble canvasWidth = new ValueDouble("canvas_width", 480D, 1D, 100000D);
    public final ValueDouble canvasHeight = new ValueDouble("canvas_height", 100D, 1D, 100000D);
    public ValueInt x = new ValueInt("x", 0);
    public ValueInt y = new ValueInt("y", 0);
    public ValueFloat size = new ValueFloat("size", 10F);
    public ValueFloat anchorX = new ValueFloat("anchorX", 0.5F);
    public ValueFloat anchorY = new ValueFloat("anchorY", 0.5F);
    public ValueInt color = new ValueInt("color", Colors.WHITE);
    public ValueBoolean textShadow = new ValueBoolean("textShadow", true);
    public ValueFloat windowX = new ValueFloat("windowX", 0.5F);
    public ValueFloat windowY = new ValueFloat("windowY", 0.5F);
    public ValueInt background = new ValueInt("background", 0);
    public ValueFloat backgroundOffset = new ValueFloat("backgroundOffset", 2F);
    public ValueFloat shadow = new ValueFloat("shadow", 0F);
    public ValueBoolean shadowOpaque = new ValueBoolean("shadowOpaque", false);
    public ValueTransform transform = new ValueTransform("transform", new Transform());
    public ValueInt lineHeight = new ValueInt("lineHeight", 12);
    public ValueInt maxWidth = new ValueInt("maxWidth", 0);
    public ValueLink image = new ValueLink("image", null);
    public ValueBoolean imageRight = new ValueBoolean("imageRight", true);
    public ValueFloat imageScale = new ValueFloat("imageScale", 1F);

    private Subtitle subtitle = new Subtitle();

    public static List<Subtitle> getSubtitles(ClipContext context)
    {
        return context.clipData.get("subtitles", ArrayList::new);
    }

    public SubtitleClip()
    {
        this.layout.uniform.anchorY.set(1D);
        this.layout.uniform.windowY.set(1D);
        this.layout.uniform.y.set(-24D);
        this.add(this.id);
        this.add(this.layout);
        this.add(this.content);
        this.add(this.animateContent);
        this.add(this.legacyLayout);
        this.add(this.canvasWidth);
        this.add(this.canvasHeight);
        this.add(this.x);
        this.add(this.y);
        this.add(this.size);
        this.add(this.anchorX);
        this.add(this.anchorY);
        this.add(this.color);
        this.add(this.textShadow);
        this.add(this.windowX);
        this.add(this.windowY);
        this.add(this.background);
        this.add(this.backgroundOffset);
        this.add(this.shadow);
        this.add(this.shadowOpaque);
        this.add(this.transform);
        this.add(this.lineHeight);
        this.add(this.maxWidth);
        this.add(this.image);
        this.add(this.imageRight);
        this.add(this.imageScale);
    }

    @Override
    protected void applyClip(ClipContext context, Position position)
    {
        this.overlayContext = context;
        this.subtitle.clip = this;
        this.subtitle.tick = context.relativeTick + context.transition;
        this.subtitle.order = context.count;
        getSubtitles(context).add(this.subtitle);
    }

    public void evaluate(Subtitle target)
    {
        float factor = this.envelope.factorEnabled(this.duration.get(), target.tick);
        this.content.sample(
            target, target.tick, this.animateContent.get(), this, this.overlayContext
        );
        target.image = this.image.get();
        target.updateTransform(this.transform.get(), factor);
        this.layout.evaluate(target.tick, factor, this, this.overlayContext);
        this.layout.overlay.renderOrder = target.order;
        if (this.legacyLayout.get())
        {
            if (this.layout.useKeyframes.get())
            {
                target.x = (int) this.layout.value(this.layout.x, target.tick);
                target.y = (int) this.layout.value(this.layout.y, target.tick);
                target.anchorX = (float) this.layout.value(this.layout.anchorX, target.tick);
                target.anchorY = (float) this.layout.value(this.layout.anchorY, target.tick);
                target.windowX = (float) this.layout.value(this.layout.windowX, target.tick);
                target.windowY = (float) this.layout.value(this.layout.windowY, target.tick);
            }
            else
            {
                target.x = this.x.get();
                target.y = this.y.get();
                target.anchorX = this.anchorX.get();
                target.anchorY = this.anchorY.get();
                target.windowX = this.windowX.get();
                target.windowY = this.windowY.get();
            }
        }
    }

    @Override
    public void fromData(BaseType data)
    {
        if (data instanceof MapType source && !source.has("content") && !source.has("layout")
            && (source.has("size") || source.has("text") || source.has("uniform")))
        {
            MapType copy = source.copy().asMap();
            MigrationContext context = new MigrationContext();

            InterpolationMigration.visit(copy, "$", context);
            data = SubtitleClipMigrator.migrate(copy, context);
        }

        super.fromData(data);
        if (data.isMap() && data.asMap().has("size") && !data.asMap().has("content") && !data.asMap().has("layout"))
        {
            this.legacyLayout.set(true);
            this.content.text.value.set(this.title.get());
            this.content.size.value.set((double) this.size.get());
            this.content.color.value.set(Color.rgba(this.color.get()));
            this.content.textShadow.value.set(this.textShadow.get());
            this.content.background.value.set(Color.rgba(this.background.get()));
            this.content.padding.value.set((double) this.backgroundOffset.get());
            this.content.lineHeight.value.set((double) this.lineHeight.get());
            this.content.maxWidth.value.set((double) this.maxWidth.get());
            this.content.shadow.value.set((double) this.shadow.get());
            this.content.opaque.value.set(this.shadowOpaque.get());
            this.content.imageRight.value.set(this.imageRight.get());
            this.content.imageScale.value.set((double) this.imageScale.get());
        }
    }

    @Override
    public void prepareLayoutEdit()
    {
        if (!this.legacyLayout.get())
        {
            return;
        }
        ImageOverlay overlay = this.layout.overlay;
        this.canvasWidth.set((double) Math.max(1F, this.subtitle.surfaceWidth));
        this.canvasHeight.set((double) Math.max(1F, this.subtitle.surfaceHeight));
        this.layout.uniform.x.set((double) overlay.x);
        this.layout.uniform.y.set((double) overlay.y);
        this.layout.uniform.width.set((double) overlay.width);
        this.layout.uniform.height.set((double) overlay.height);
        this.layout.uniform.anchorX.set((double) this.anchorX.get());
        this.layout.uniform.anchorY.set((double) this.anchorY.get());
        this.layout.uniform.windowX.set((double) this.windowX.get());
        this.layout.uniform.windowY.set((double) this.windowY.get());
        this.legacyLayout.set(false);
    }

    @Override
    public double layoutValue(KeyframeChannel<Double> channel, float tick)
    {
        if (this.legacyLayout.get())
        {
            if (this.layout.useKeyframes.get())
            {
                return this.layout.value(channel, tick);
            }

            return switch (channel.getId())
            {
                case "x" -> this.x.get();
                case "y" -> this.y.get();
                case "anchorX" -> this.anchorX.get();
                case "anchorY" -> this.anchorY.get();
                case "windowX" -> this.windowX.get();
                case "windowY" -> this.windowY.get();
                case "width" -> this.layout.overlay.width;
                case "height" -> this.layout.overlay.height;
                default -> super.layoutValue(channel, tick);
            };
        }
        return super.layoutValue(channel, tick);
    }

    @Override
    public double nativeWidth()
    {
        return this.legacyLayout.get() ? this.subtitle.surfaceWidth : this.canvasWidth.get();
    }

    @Override
    public double nativeHeight()
    {
        return this.legacyLayout.get() ? this.subtitle.surfaceHeight : this.canvasHeight.get();
    }

    @Override
    public HudLayout getHudLayout()
    {
        return this.layout;
    }

    @Override
    public HudContent getHudContent()
    {
        return this.content;
    }

    @Override
    public ValueBoolean getAnimateContent()
    {
        return this.animateContent;
    }

    /** What it says when it starts. */
    public String getText()
    {
        return this.content.text.sample(0F, this.animateContent.get());
    }

    /** Changes what it says when it starts, with the looks of its letters still on them. */
    public void setText(String text)
    {
        this.write(text, this.content.spans.get().edit(this.getText(), text));
    }

    /** Its title is what it says unless the user gave it another one. */
    void write(String text, TextSpans spans)
    {
        String title = this.title.get();

        if (title.isEmpty() || title.equals(titleOf(this.getText())))
        {
            this.title.set(titleOf(text));
        }

        if (this.animateContent.get() && !this.content.text.track.isEmpty())
        {
            this.content.text.track.findSegment(0F).a.setValue(text, true);
        }
        else
        {
            this.content.text.value.set(text);
        }

        if (!spans.equals(this.content.spans.get()))
        {
            this.content.spans.set(spans);
        }
    }

    private static String titleOf(String text)
    {
        return text.replace('\n', ' ').replace("\\[", "[").strip();
    }

    public Subtitle getSubtitle()
    {
        return this.subtitle;
    }

    @Override
    protected Clip create()
    {
        return new SubtitleClip();
    }
}
