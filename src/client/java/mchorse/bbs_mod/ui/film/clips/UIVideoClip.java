package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.audio.AudioReader;
import mchorse.bbs_mod.camera.clips.misc.VideoClientClip;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueColor;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UISubtitleRenderer;
import mchorse.bbs_mod.ui.film.gizmo.ImageOverlayPlaceable;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.forms.editors.utils.UICropOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIStringOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.video.VideoPlayer;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class UIVideoClip extends UIClip<VideoClientClip>
{
    public UITextbox id;
    public UIButton pickVideo;
    public UIIcon openFolder;
    public UIIcon extendDuration;
    public UIToggle loop;
    public UIToggle global;
    public UITrackpad offset;
    public UITrackpad volume;

    public UIToggle linear;
    public UIToggle mipmap;
    public UIButton openCrop;
    public UIToggle resizeCrop;
    public UIColor color;
    public UITrackpad offsetX;
    public UITrackpad offsetY;
    public UITrackpad rotationX;
    public UITrackpad rotationY;
    public UITrackpad rotation;
    public UITrackpad x;
    public UITrackpad y;
    public UITrackpad width;
    public UIIcon uniformSize;
    public UIStringList blendModeList;
    public UITrackpad height;
    public UIButton resetNativeSize;
    public UITrackpad anchorX;
    public UITrackpad anchorY;
    public UITrackpad windowX;
    public UITrackpad windowY;
    public UITrackpad opacity;
    public UIToggle useKeyframes;
    public UIButton edit;
    public UIKeyframeEditor keyframes;

    public UISection idSection;
    public UISection videoSection;
    public UISection audioParamsSection;
    public UISection filterSection;
    public UISection cropSection;
    public UISection uvShiftSection;
    public UISection rotationSection;
    public UISection offsetSection;
    public UISection sizeSection;
    public UISection anchorSection;
    public UISection windowSection;
    public UISection opacitySection;
    public UISection blendModeSection;
    public UISection keyframesSection;

    public static List<Link> getVideoLinks()
    {
        List<Link> links = new ArrayList<>();

        for (Link link : BBSMod.getProvider().getLinksFromPath(Link.assets("video")))
        {
            if (AudioReader.isVideo(link.path.toLowerCase()))
            {
                links.add(link);
            }
        }

        return links;
    }

    public UIVideoClip(VideoClientClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.id = new UITextbox(1000, (t) -> this.editor.editMultiple(this.clip.id, (value) -> value.set(t)));
        this.id.tooltip(UIKeys.CAMERA_PANELS_IMAGE_ID_TOOLTIP);
        this.id.placeholder(UIKeys.CAMERA_PANELS_IMAGE_ID);

        this.pickVideo = new UIButton(UIKeys.CAMERA_PANELS_VIDEO_PICK, (b) ->
        {
            UIStringOverlayPanel panel = UIStringOverlayPanel.links(UIKeys.CAMERA_PANELS_VIDEO_PICK, getVideoLinks(), (l) ->
            {
                this.editor.editMultiple(this.clip.audio, (value) -> value.set(l));

                if (l != null)
                {
                    VideoPlayer player = BBSModClient.getVideos().get(l);

                    if (player != null)
                    {
                        player.ensureProbed();

                        if (player.isValid() && player.getWidth() > 0 && player.getHeight() > 0)
                        {
                            int canvasW = UISubtitleRenderer.getCanvasWidth();
                            int canvasH = UISubtitleRenderer.getCanvasHeight();
                            double[] fit = ImageOverlayPlaceable.computeFit75(player.getWidth(), player.getHeight(), canvasW, canvasH);

                            this.writeDouble(this.clip.width, this.clip.uniform.width, fit[0]);
                            this.writeDouble(this.clip.height, this.clip.uniform.height, fit[1]);
                        }
                    }
                }

                this.fillData();
            });

            UIOverlay.addOverlay(this.getContext(), panel.set(this.clip.audio.get()));
        });

        this.openFolder = new UIIcon(Icons.FOLDER, (b) ->
        {
            File folder = BBSMod.getAssetsPath("video");

            folder.mkdirs();
            UIUtils.openFolder(folder);
        });

        this.extendDuration = new UIIcon(Icons.RIGHTLOAD, (b) ->
        {
            Link link = this.clip.audio.get();

            if (link != null)
            {
                VideoPlayer player = BBSModClient.getVideos().get(link);

                if (player != null)
                {
                    player.ensureProbed();

                    if (player.isValid())
                    {
                        this.clip.duration.set((int) ((player.getDuration() * 20F) - this.clip.offset.get()));
                        this.fillData();
                    }
                }
            }
        });
        this.extendDuration.tooltip(UIKeys.CAMERA_PANELS_VIDEO_EXTEND_DURATION);

        this.loop = new UIToggle(UIKeys.CAMERA_PANELS_VIDEO_LOOP, (b) ->
        {
            this.editor.editMultiple(this.clip.loop, (value) -> value.set(b.getValue()));
        });

        this.global = new UIToggle(UIKeys.CAMERA_PANELS_VIDEO_GLOBAL, (b) ->
        {
            this.editor.editMultiple(this.clip.global, (value) -> value.set(b.getValue()));
        });

        this.offset = new UITrackpad((v) -> this.clip.offset.set(v.intValue()));
        this.offset.integer();

        this.volume = new UITrackpad((v) -> this.clip.volume.set(v.floatValue()));
        this.volume.limit(this.clip.volume).values(0.05F, 0.01F, 0.2F).increment(0.1F).tooltip(UIKeys.CAMERA_PANELS_AUDIO_VOLUME);

        this.linear = this.createBooleanField(this.clip.linear, this.clip.uniform.linear, UIKeys.TEXTURES_LINEAR);
        this.mipmap = this.createBooleanField(this.clip.mipmap, this.clip.uniform.mipmap, UIKeys.TEXTURES_MIPMAP);

        this.openCrop = new UIButton(UIKeys.FORMS_EDITORS_BILLBOARD_EDIT_CROP, (b) ->
        {
            UIOverlay.addOverlay(this.getContext(), new UICropOverlayPanel(this.clip.audio.get(), this.clip.crop.get()), 0.5F, 0.5F);
        });
        this.resizeCrop = this.createBooleanField(this.clip.resizeCrop, this.clip.uniform.resizeCrop, UIKeys.FORMS_EDITORS_BILLBOARD_RESIZE_CROP);

        this.color = new UIColor((c) ->
        {
            this.writeColor(this.clip.color, this.clip.uniform.color, Color.rgba(c));
            this.fillData();
        }).withAlpha();

        this.offsetX = this.createDoubleTrackpad(this.clip.offsetX, this.clip.uniform.offsetX, UIKeys.CAMERA_PANELS_IMAGE_UV_OFFSET_X, false, null, null);
        this.offsetY = this.createDoubleTrackpad(this.clip.offsetY, this.clip.uniform.offsetY, UIKeys.CAMERA_PANELS_IMAGE_UV_OFFSET_Y, false, null, null);
        this.rotationX = this.createDoubleTrackpad(this.clip.rotationX, this.clip.uniform.rotationX, UIKeys.CAMERA_PANELS_IMAGE_ROTATION_X, false, null, null);
        this.rotationY = this.createDoubleTrackpad(this.clip.rotationY, this.clip.uniform.rotationY, UIKeys.CAMERA_PANELS_IMAGE_ROTATION_Y, false, null, null);
        this.rotation = this.createDoubleTrackpad(this.clip.rotation, this.clip.uniform.rotation, UIKeys.CAMERA_PANELS_IMAGE_ROTATION_Z, false, null, null);

        this.x = this.createDoubleTrackpad(this.clip.x, this.clip.uniform.x, UIKeys.CAMERA_PANELS_IMAGE_POSITION_X, false, null, null);
        this.y = this.createDoubleTrackpad(this.clip.y, this.clip.uniform.y, UIKeys.CAMERA_PANELS_IMAGE_POSITION_Y, false, null, null);

        this.width = new UITrackpad((v) ->
        {
            this.writeDouble(this.clip.width, this.clip.uniform.width, v);

            if (this.clip.uniformSize.get())
            {
                this.writeDouble(this.clip.height, this.clip.uniform.height, this.computeHeightForWidth(v, this.clip.audio.get()));
            }

            this.fillData();
        });
        this.width.tooltip(UIKeys.CAMERA_PANELS_IMAGE_WIDTH);

        this.height = new UITrackpad((v) ->
        {
            this.writeDouble(this.clip.height, this.clip.uniform.height, v);

            if (this.clip.uniformSize.get())
            {
                this.writeDouble(this.clip.width, this.clip.uniform.width, this.computeWidthForHeight(v, this.clip.audio.get()));
            }

            this.fillData();
        });
        this.height.tooltip(UIKeys.CAMERA_PANELS_IMAGE_HEIGHT);

        this.uniformSize = new UIIcon(Icons.LINK, (b) ->
        {
            boolean next = !this.clip.uniformSize.get();

            this.editor.editMultiple(this.clip.uniformSize, (value) -> value.set(next));
            this.uniformSize.active(next);
        });
        this.uniformSize.tooltip(UIKeys.CAMERA_PANELS_IMAGE_UNIFORM_SIZE);

        this.resetNativeSize = new UIButton(UIKeys.CAMERA_PANELS_IMAGE_RESET_NATIVE_SIZE, (b) -> this.applyNativeSize());

        this.anchorX = this.createDoubleTrackpad(this.clip.anchorX, this.clip.uniform.anchorX, UIKeys.CAMERA_PANELS_IMAGE_ANCHOR_X, false, null, null);
        this.anchorY = this.createDoubleTrackpad(this.clip.anchorY, this.clip.uniform.anchorY, UIKeys.CAMERA_PANELS_IMAGE_ANCHOR_Y, false, null, null);
        this.windowX = this.createDoubleTrackpad(this.clip.windowX, this.clip.uniform.windowX, UIKeys.CAMERA_PANELS_IMAGE_WINDOW_X, false, null, null);
        this.windowY = this.createDoubleTrackpad(this.clip.windowY, this.clip.uniform.windowY, UIKeys.CAMERA_PANELS_IMAGE_WINDOW_Y, false, null, null);

        this.opacity = new UITrackpad((v) ->
        {
            double clamped = Math.max(0D, Math.min(100D, v));

            this.writeDouble(this.clip.opacity, this.clip.uniform.opacity, clamped / 100D);
            this.fillData();
        });
        this.opacity.limit(0, 100).tooltip(UIKeys.CAMERA_PANELS_IMAGE_OPACITY);

        this.blendModeList = new UIStringList((l) ->
        {
            this.editor.editMultiple(this.clip.blendMode, (value) -> value.set(this.blendModeList.getIndex()));
        });
        this.blendModeList.add(UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_NORMAL.get());
        this.blendModeList.add(UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_MULTIPLY.get());
        this.blendModeList.add(UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_SCREEN.get());
        this.blendModeList.add(UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_ADD.get());
        this.blendModeList.add(UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_SATURATION.get());
        this.blendModeList.add(UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_INCRUSTATION.get());
        this.blendModeList.add(UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_EXCLUSION.get());
        this.blendModeList.add(UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_OVERLAY.get());
        this.blendModeList.add(UIKeys.CAMERA_PANELS_IMAGE_BLEND_MODE_COLOR_DODGE.get());
        this.blendModeList.tooltip(UIKeys.CAMERA_PANELS_IMAGE_OPACITY_STYLE);

        this.useKeyframes = new UIToggle(UIKeys.CAMERA_PANELS_KEYFRAMES, (b) ->
        {
            boolean enabled = b.getValue();

            this.editor.editMultiple(this.clip.useKeyframes, (value) -> value.set(enabled));

            float tick = this.getClipTick();

            if (enabled)
            {
                this.clip.ensureChannelsSeeded(tick);
            }
            else
            {
                this.clip.ensureUniformSeeded(tick);
            }

            this.updateKeyframesControls();
            this.fillData();
        });

        this.keyframes = new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer));
        this.keyframes.view.backgroundRenderer((context) ->
        {
            UIReplaysEditor.renderBackground(context, this.keyframes.view, (Clips) this.clip.getParent(), this.clip.tick.get());
        });
        this.keyframes.view.duration(() -> this.clip.duration.get());
        this.keyframes.setUndoId("video_keyframes");

        this.edit = new UIButton(UIKeys.GENERAL_EDIT, (b) ->
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
            this.keyframes.view.getGraph().clearSelection();
        });
        this.edit.keys().register(Keys.FORMS_EDIT, () -> this.edit.clickItself());
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.idSection = new UISection(UIKeys.CAMERA_PANELS_IMAGE_ID, this.id);
        this.panels.addBefore(this.metricsSection, this.idSection);

        this.videoSection = new UISection(UIKeys.C_CLIP.get("bbs:video"), UI.row(this.pickVideo, this.extendDuration, this.openFolder), UI.row(this.loop, this.global));
        this.audioParamsSection = new UISection(UIKeys.CAMERA_PANELS_AUDIO_OFFSET, this.offset, this.volume);
        this.filterSection = new UISection(UIKeys.CAMERA_PANELS_IMAGE_TEXTURE, this.linear, this.mipmap, this.color);
        this.cropSection = new UISection(UIKeys.CAMERA_PANELS_IMAGE_CROP, this.openCrop, this.resizeCrop);
        this.uvShiftSection = new UISection(UIKeys.CAMERA_PANELS_IMAGE_UV_SHIFT, UI.row(this.offsetX, this.offsetY));
        this.rotationSection = new UISection(UIKeys.CAMERA_PANELS_IMAGE_ROTATION, UI.row(this.rotationX, this.rotationY, this.rotation));
        this.offsetSection = new UISection(UIKeys.CAMERA_PANELS_IMAGE_OFFSET, UI.row(this.x, this.y));
        this.sizeSection = new UISection(UIKeys.CAMERA_PANELS_IMAGE_SIZE, UI.row(this.width, this.uniformSize, this.height), this.resetNativeSize);
        this.anchorSection = new UISection(UIKeys.CAMERA_PANELS_IMAGE_ANCHOR, UI.row(this.anchorX, this.anchorY));
        this.windowSection = new UISection(UIKeys.CAMERA_PANELS_IMAGE_WINDOW, UI.row(this.windowX, this.windowY));
        this.opacitySection = new UISection(UIKeys.CAMERA_PANELS_IMAGE_OPACITY, this.opacity);
        this.blendModeSection = new UISection(UIKeys.CAMERA_PANELS_IMAGE_OPACITY_STYLE, this.blendModeList.h(128));
        this.keyframesSection = new UISection(UIKeys.CAMERA_PANELS_KEYFRAMES, this.useKeyframes, this.edit);

        this.panels.add(
            this.videoSection,
            this.audioParamsSection,
            this.filterSection,
            this.cropSection,
            this.uvShiftSection,
            this.rotationSection,
            this.offsetSection,
            this.sizeSection,
            this.anchorSection,
            this.windowSection,
            this.opacitySection,
            this.blendModeSection,
            this.keyframesSection
        );
    }

    @Override
    public void fillData()
    {
        super.fillData();

        this.id.setText(this.clip.id.get());
        this.loop.setValue(this.clip.loop.get());
        this.global.setValue(this.clip.global.get());
        this.offset.setValue(this.clip.offset.get());
        this.volume.setValue(this.clip.volume.get());

        this.linear.setValue(this.getBooleanValue(this.clip.linear, this.clip.uniform.linear, false));
        this.mipmap.setValue(this.getBooleanValue(this.clip.mipmap, this.clip.uniform.mipmap, false));
        this.resizeCrop.setValue(this.getBooleanValue(this.clip.resizeCrop, this.clip.uniform.resizeCrop, false));
        this.color.setColor(this.getColorValue(this.clip.color, this.clip.uniform.color, Color.white()).getARGBColor());
        this.offsetX.setValue(this.getChannelValue(this.clip.offsetX, this.clip.uniform.offsetX, 0D));
        this.offsetY.setValue(this.getChannelValue(this.clip.offsetY, this.clip.uniform.offsetY, 0D));
        this.rotationX.setValue(this.getChannelValue(this.clip.rotationX, this.clip.uniform.rotationX, 0D));
        this.rotationY.setValue(this.getChannelValue(this.clip.rotationY, this.clip.uniform.rotationY, 0D));
        this.rotation.setValue(this.getChannelValue(this.clip.rotation, this.clip.uniform.rotation, 0D));
        this.x.setValue(this.getChannelValue(this.clip.x, this.clip.uniform.x, 0D));
        this.y.setValue(this.getChannelValue(this.clip.y, this.clip.uniform.y, 0D));
        this.width.setValue(this.getChannelValue(this.clip.width, this.clip.uniform.width, 75D));
        this.height.setValue(this.getChannelValue(this.clip.height, this.clip.uniform.height, 75D));
        this.anchorX.setValue(this.getChannelValue(this.clip.anchorX, this.clip.uniform.anchorX, 0.5D));
        this.anchorY.setValue(this.getChannelValue(this.clip.anchorY, this.clip.uniform.anchorY, 0.5D));
        this.windowX.setValue(this.getChannelValue(this.clip.windowX, this.clip.uniform.windowX, 0.5D));
        this.windowY.setValue(this.getChannelValue(this.clip.windowY, this.clip.uniform.windowY, 0.5D));
        this.opacity.setValue(this.getChannelValue(this.clip.opacity, this.clip.uniform.opacity, 1D) * 100F);
        this.blendModeList.setIndex(this.clip.blendMode.get());
        this.uniformSize.active(this.clip.uniformSize.get());
        this.useKeyframes.setValue(this.clip.useKeyframes.get());
        this.updateKeyframesControls();

        if (this.keyframes.view.getGraph().getSheets().isEmpty()
            || this.keyframes.view.getGraph().getSheets().size() != this.clip.channels.length)
        {
            this.keyframes.view.removeAllSheets();

            for (int i = 0; i < this.clip.channels.length; i++)
            {
                KeyframeChannel<?> channel = this.clip.channels[i];
                int color = UIKeyframeEditor.COLORS[i % UIKeyframeEditor.COLORS.length];

                this.keyframes.view.addSheet(new UIKeyframeSheet(channel.getId(), this.getTrackTitle(channel.getId()), color, false, channel, null));
            }
        }

        this.keyframes.view.organizeTracks();
        this.updateTrackTitles();
    }

    private void updateKeyframesControls()
    {
        boolean useKf = this.clip.useKeyframes.get();

        this.edit.setEnabled(useKf);
    }

    private float getClipTick()
    {
        return this.editor.getCursor() - this.clip.tick.get();
    }

    private UIToggle createBooleanField(KeyframeChannel<Boolean> channel, ValueBoolean uniform, IKey label)
    {
        return new UIToggle(label, (b) ->
        {
            this.writeBoolean(channel, uniform, b.getValue());
            this.fillData();
        });
    }

    private UITrackpad createDoubleTrackpad(KeyframeChannel<Double> channel, ValueDouble uniform, IKey tooltip, boolean isInteger, Double min, Double max)
    {
        UITrackpad trackpad = new UITrackpad((v) ->
        {
            this.writeDouble(channel, uniform, v);
            this.fillData();
        });

        if (isInteger)
        {
            trackpad.integer();
        }

        if (min != null && max != null)
        {
            trackpad.limit(min, max);
        }

        trackpad.tooltip(tooltip);

        return trackpad;
    }

    private void writeDouble(KeyframeChannel<Double> channel, ValueDouble uniform, double value)
    {
        if (this.clip.useKeyframes.get())
        {
            this.clip.ensureChannelsSeeded(this.getClipTick());
            channel.insert(this.getClipTick(), value);
        }
        else
        {
            this.editor.editMultiple(uniform, (val) -> val.set(value));
        }
    }

    private void writeBoolean(KeyframeChannel<Boolean> channel, ValueBoolean uniform, boolean value)
    {
        if (this.clip.useKeyframes.get())
        {
            this.clip.ensureChannelsSeeded(this.getClipTick());
            channel.insert((int) this.getClipTick(), value);
        }
        else
        {
            this.editor.editMultiple(uniform, (val) -> val.set(value));
        }
    }

    private void writeColor(KeyframeChannel<Color> channel, ValueColor uniform, Color value)
    {
        if (this.clip.useKeyframes.get())
        {
            this.clip.ensureChannelsSeeded(this.getClipTick());
            channel.insert((int) this.getClipTick(), value);
        }
        else
        {
            this.editor.editMultiple(uniform, (val) -> val.set(value));
        }
    }

    private double getChannelValue(KeyframeChannel<Double> channel, ValueDouble uniform, double fallback)
    {
        if (!this.clip.useKeyframes.get())
        {
            return uniform.get();
        }

        if (channel.isEmpty())
        {
            return this.clip.uniformSeeded.get() ? uniform.get() : fallback;
        }

        return this.readDouble(channel, this.getClipTick(), fallback);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private double readDouble(KeyframeChannel<Double> channel, float tick, double fallback)
    {
        Object value = ((KeyframeChannel) channel).interpolate(tick);

        if (value instanceof Number)
        {
            return ((Number) value).doubleValue();
        }

        return fallback;
    }

    private boolean getBooleanValue(KeyframeChannel<Boolean> channel, ValueBoolean uniform, boolean fallback)
    {
        if (!this.clip.useKeyframes.get())
        {
            return uniform.get();
        }

        if (channel.isEmpty())
        {
            return this.clip.uniformSeeded.get() ? uniform.get() : fallback;
        }

        return channel.interpolate(this.getClipTick(), fallback);
    }

    private Color getColorValue(KeyframeChannel<Color> channel, ValueColor uniform, Color fallback)
    {
        if (!this.clip.useKeyframes.get())
        {
            return uniform.get();
        }

        if (channel.isEmpty())
        {
            return this.clip.uniformSeeded.get() ? uniform.get() : fallback;
        }

        return channel.interpolate(this.getClipTick(), fallback);
    }

    private void applyNativeSize()
    {
        Link link = this.clip.audio.get();

        if (link == null)
        {
            return;
        }

        VideoPlayer player = BBSModClient.getVideos().get(link);

        if (player != null)
        {
            player.ensureProbed();
        }

        if (player == null || !player.isValid() || player.getWidth() <= 0 || player.getHeight() <= 0)
        {
            return;
        }

        int canvasW = UISubtitleRenderer.getCanvasWidth();
        int canvasH = UISubtitleRenderer.getCanvasHeight();

        if (canvasW <= 0 || canvasH <= 0)
        {
            canvasW = 1920;
            canvasH = 1080;
        }

        double widthPercent = ((double) player.getWidth() / (double) canvasW) * 100D;
        double heightPercent = ((double) player.getHeight() / (double) canvasH) * 100D;

        this.writeDouble(this.clip.width, this.clip.uniform.width, widthPercent);
        this.writeDouble(this.clip.height, this.clip.uniform.height, heightPercent);
        this.fillData();
    }

    private double computeHeightForWidth(double widthVal, Link link)
    {
        if (link == null)
        {
            return widthVal;
        }

        VideoPlayer player = BBSModClient.getVideos().get(link);

        if (player != null)
        {
            player.ensureProbed();
        }

        if (player == null || !player.isValid() || player.getWidth() <= 0 || player.getHeight() <= 0)
        {
            return widthVal;
        }

        int canvasW = UISubtitleRenderer.getCanvasWidth();
        int canvasH = UISubtitleRenderer.getCanvasHeight();

        if (canvasW <= 0 || canvasH <= 0)
        {
            canvasW = 1920;
            canvasH = 1080;
        }

        return widthVal * ((double) canvasW / (double) canvasH) * ((double) player.getHeight() / (double) player.getWidth());
    }

    private double computeWidthForHeight(double heightVal, Link link)
    {
        if (link == null)
        {
            return heightVal;
        }

        VideoPlayer player = BBSModClient.getVideos().get(link);

        if (player != null)
        {
            player.ensureProbed();
        }

        if (player == null || !player.isValid() || player.getWidth() <= 0 || player.getHeight() <= 0)
        {
            return heightVal;
        }

        int canvasW = UISubtitleRenderer.getCanvasWidth();
        int canvasH = UISubtitleRenderer.getCanvasHeight();

        if (canvasW <= 0 || canvasH <= 0)
        {
            canvasW = 1920;
            canvasH = 1080;
        }

        return heightVal * ((double) canvasH / (double) canvasW) * ((double) player.getWidth() / (double) player.getHeight());
    }

    private void updateTrackTitles()
    {
        for (UIKeyframeSheet sheet : this.keyframes.view.getGraph().getSheets())
        {
            sheet.title = this.getTrackTitle(sheet.id);
        }
    }

    private IKey getTrackTitle(String id)
    {
        return switch (id)
        {
            case "video_track" -> UIKeys.C_CLIP.get("bbs:video");
            case "linear" -> UIKeys.TEXTURES_LINEAR;
            case "mipmap" -> UIKeys.TEXTURES_MIPMAP;
            case "resizeCrop" -> UIKeys.FORMS_EDITORS_BILLBOARD_RESIZE_CROP;
            case "offsetX" -> UIKeys.CAMERA_PANELS_IMAGE_UV_OFFSET_X;
            case "offsetY" -> UIKeys.CAMERA_PANELS_IMAGE_UV_OFFSET_Y;
            case "rotationX" -> UIKeys.CAMERA_PANELS_IMAGE_ROTATION_X;
            case "rotationY" -> UIKeys.CAMERA_PANELS_IMAGE_ROTATION_Y;
            case "rotation" -> UIKeys.CAMERA_PANELS_IMAGE_ROTATION_Z;
            case "x" -> UIKeys.CAMERA_PANELS_IMAGE_POSITION_X;
            case "y" -> UIKeys.CAMERA_PANELS_IMAGE_POSITION_Y;
            case "width" -> UIKeys.CAMERA_PANELS_IMAGE_WIDTH;
            case "height" -> UIKeys.CAMERA_PANELS_IMAGE_HEIGHT;
            case "anchorX" -> UIKeys.CAMERA_PANELS_IMAGE_ANCHOR_X;
            case "anchorY" -> UIKeys.CAMERA_PANELS_IMAGE_ANCHOR_Y;
            case "windowX" -> UIKeys.CAMERA_PANELS_IMAGE_WINDOW_X;
            case "windowY" -> UIKeys.CAMERA_PANELS_IMAGE_WINDOW_Y;
            case "opacity" -> UIKeys.CAMERA_PANELS_IMAGE_OPACITY;
            case "color" -> UIKeys.CAMERA_PANELS_IMAGE_COLOR;
            default -> IKey.constant(id);
        };
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        if (data.getString("embed").equals("video_keyframes") && this.clip.useKeyframes.get())
        {
            this.editor.embedView(this.keyframes);
            this.keyframes.view.resetView();
        }
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        if (this.keyframes.hasParent())
        {
            data.putString("embed", "video_keyframes");
        }
    }
}
