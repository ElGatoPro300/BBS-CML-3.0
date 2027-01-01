package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.SoundActionClip;
import mchorse.bbs_mod.camera.data.Point;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.camera.values.ValuePoint;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.capture.SoundFileLength;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITransformRow;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UISoundEventOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

public class UISoundActionClip extends UIActionClip<SoundActionClip>
{
    private UIButton pickSound;
    private UIIcon previewSound;
    private UITextbox sound;
    private UIDropdown category;
    private UITrackpad volume;
    private UITrackpad pitch;
    private UITrackpad x;
    private UITrackpad y;
    private UITrackpad z;
    private UIToggle follow;
    private UIToggle fit;
    private UIToggle loop;
    private UITrackpad offset;
    private UIButton extend;
    private UIToggle animateVolume;
    private UIKeyframeEditor keyframes;

    public UISoundActionClip(SoundActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();
        this.pickSound = new UIButton(UIKeys.OVERLAYS_SOUND_EVENTS_PICK, (b) ->
        {
            UISoundEventOverlayPanel.open(this.getContext(), this.clip.sound.get(), this.clip.pitch.get(), (id) ->
            {
                this.editor.editMultiple(this.clip.sound, field -> field.set(id));
                this.sound.setText(id);
            });
        });
        this.previewSound = new UIIcon(Icons.PLAY, (b) ->
            UISoundEventOverlayPanel.playSoundEvent(this.clip.sound.get(), this.clip.pitch.get(), this.clip.volume.get())
        );
        this.previewSound.tooltip(UIKeys.OVERLAYS_SOUND_EVENTS_PREVIEW);
        this.sound = new UITextbox(256, value -> this.editor.editMultiple(this.clip.sound, field -> field.set(value)));
        this.category = new UIDropdown(value -> this.editor.editMultiple(this.clip.category, field -> field.set(SoundSource.values()[value.getValue()].name())));

        for (SoundSource category : SoundSource.values())
        {
            this.category.addLabel(IKey.raw(Component.translatable("soundCategory." + category.getName()).getString()));
        }

        this.volume = new UITrackpad(value -> this.editor.editMultiple(this.clip.volume, field -> field.set(value.floatValue())));
        this.volume.limit(0D, 16D).tooltip(UIKeys.CAMERA_PANELS_AUDIO_VOLUME);
        this.pitch = new UITrackpad(value -> this.editor.editMultiple(this.clip.pitch, field -> field.set(value.floatValue())));
        this.pitch.limit(0D, 4D).tooltip(UIKeys.ACTIONS_SOUND_PITCH);
        this.x = new UITrackpad(value -> this.editor.editMultiple(this.originValue(), field -> field.get().x = value));
        this.y = new UITrackpad(value -> this.editor.editMultiple(this.originValue(), field -> field.get().y = value));
        this.z = new UITrackpad(value -> this.editor.editMultiple(this.originValue(), field -> field.get().z = value));
        this.follow = new UIToggle(UIKeys.ACTIONS_SOUND_FOLLOW, (b) ->
        {
            this.editor.editMultiple(this.clip.follow, field -> field.set(b.getValue()));
            this.fillOrigin();
        });
        this.follow.tooltip(UIKeys.ACTIONS_SOUND_FOLLOW_TOOLTIP);
        this.keyframes = UIClip.inspect(new UIKeyframeEditor((consumer) -> new UIFilmKeyframes(this.editor, consumer)), this.editor);
        this.keyframes.sidePanelOnDemand();
        this.keyframes.setUndoId("sound_volume_keyframes");
        this.keyframes.view.duration(() -> this.clip.duration.get());
        this.animateVolume = new UIToggle(UIKeys.ACTIONS_SOUND_ANIMATE_VOLUME, (b) ->
        {
            this.editor.editMultiple(this.clip.animateVolume, (field) ->
            {
                /* The first time it is turned on the track gets a key at the start, so there is a point to edit; the keys stay when it is turned off */
                if (b.getValue() && field.getParent() instanceof SoundActionClip sound && sound.volumeTrack.isEmpty())
                {
                    sound.volumeTrack.insert(0F, 1D);
                }

                field.set(b.getValue());
            });
        });
        this.animateVolume.tooltip(UIKeys.ACTIONS_SOUND_ANIMATE_VOLUME_TOOLTIP);
        this.fit = new UIToggle(UIKeys.ACTIONS_SOUND_FIT, (b) -> this.editor.editMultiple(this.clip.fit, field -> field.set(b.getValue())));
        this.fit.tooltip(UIKeys.ACTIONS_SOUND_FIT_TOOLTIP);
        this.offset = new UITrackpad((value) -> this.editor.editMultiple(this.clip.offset, value.intValue()));
        this.offset.integer().tooltip(UIKeys.CAMERA_PANELS_AUDIO_OFFSET);
        this.loop = new UIToggle(UIKeys.ACTIONS_SOUND_LOOP, (b) -> this.editor.editMultiple(this.clip.loop, field -> field.set(b.getValue())));
        this.loop.tooltip(UIKeys.ACTIONS_SOUND_LOOP_TOOLTIP);
        this.extend = new UIButton(UIKeys.ACTIONS_SOUND_EXTEND, (b) -> this.extendToSound());
        this.extend.tooltip(UIKeys.ACTIONS_SOUND_EXTEND_TOOLTIP);
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.panels.add(new UISection(UIKeys.OVERLAYS_SOUNDS_MAIN, UI.row(this.pickSound, this.previewSound), this.sound, this.category, UI.row(this.volume, this.pitch), this.offset, this.fit, this.loop, this.extend),
            new UISection(UIKeys.CAMERA_PANELS_KEYFRAMES, this.animateVolume, new UIButton(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES, (b) -> this.embedKeyframes(this.keyframes))),
            new UISection(UIKeys.ACTIONS_SOUND_ORIGIN, new UITransformRow(this.x, this.y, this.z), this.follow));
    }

    /**
     * Lengthens the clip to the length of its sound, up to where the next clip of its row starts. It is one change of the value, so it is one
     * step of undo and redo.
     */
    private void extendToSound()
    {
        ResourceLocation id = ResourceLocation.tryParse(this.clip.sound.get());
        int sound = id == null ? 0 : SoundFileLength.ticksOf(id, this.clip.seed.get(), this.clip.pitch.get()) - this.clip.offset.get();
        int start = this.clip.tick.get();
        int limit = Integer.MAX_VALUE;

        if (this.clip.getParent() instanceof Clips clips)
        {
            for (Clip other : clips.get())
            {
                if (other != this.clip && other.layer.get().equals(this.clip.layer.get()) && other.tick.get() > start)
                {
                    limit = Math.min(limit, other.tick.get());
                }
            }
        }

        int duration = limit == Integer.MAX_VALUE ? sound : Math.min(sound, limit - start);

        if (duration <= this.clip.duration.get())
        {
            this.getContext().notifyError(UIKeys.ACTIONS_SOUND_EXTEND_NONE);

            return;
        }

        this.editor.markLastUndoNoMerging();
        this.editor.editMultiple(this.clip.duration, duration);
        this.editor.markLastUndoNoMerging();
        this.duration.setValue(TimeUtils.toTime(this.clip.duration.get()));
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);

        if (this.keyframes.hasParent())
        {
            data.putString("embed", "sound_volume_keyframes");
        }
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);

        if (data.getString("embed").equals("sound_volume_keyframes"))
        {
            this.editor.embedView(this.keyframes);
        }
    }

    @Override
    public UIKeyframeEditor getKeyframeEmbedEditor()
    {
        return this.keyframes;
    }

    /** The origin that the fields edit: the offset from the form when the sound follows it, and the place otherwise; each keeps its own value. */
    private ValuePoint originValue()
    {
        return this.clip.follow.get() ? this.clip.followOffset : this.clip.position;
    }

    private void fillOrigin()
    {
        Point point = this.originValue().get();

        this.x.setValue(point.x);
        this.y.setValue(point.y);
        this.z.setValue(point.z);
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.sound.setText(this.clip.sound.get());
        int category = 0;

        for (SoundSource value : SoundSource.values())
        {
            if (value.name().equals(this.clip.category.get()))
            {
                category = value.ordinal();
            }
        }

        this.category.setValue(category);
        this.volume.setValue(this.clip.volume.get());
        this.pitch.setValue(this.clip.pitch.get());
        this.fillOrigin();
        this.follow.setValue(this.clip.follow.get());
        this.fit.setValue(this.clip.fit.get());
        this.loop.setValue(this.clip.loop.get());
        this.offset.setValue(this.clip.offset.get());
        this.animateVolume.setValue(this.clip.animateVolume.get());

        if (this.keyframes.view.getGraph().getSheets().isEmpty())
        {
            this.keyframes.view.addSheet(new UIKeyframeSheet("sound/volume", UIKeys.CAMERA_PANELS_AUDIO_VOLUME, 0x55CCAA, false, this.clip.volumeTrack, null));
            this.keyframes.view.organizeTracks();
        }
    }
}
