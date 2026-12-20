package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.SoundActionClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.UITransformRow;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UISoundEventOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;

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
        this.category = new UIDropdown(value -> this.editor.editMultiple(this.clip.category, field -> field.set(SoundCategory.values()[value.getValue()].name())));

        for (SoundCategory category : SoundCategory.values())
        {
            this.category.addLabel(IKey.raw(Text.translatable("soundCategory." + category.getName()).getString()));
        }

        this.volume = new UITrackpad(value -> this.editor.editMultiple(this.clip.volume, field -> field.set(value.floatValue())));
        this.volume.limit(0D, 16D).tooltip(UIKeys.CAMERA_PANELS_AUDIO_VOLUME);
        this.pitch = new UITrackpad(value -> this.editor.editMultiple(this.clip.pitch, field -> field.set(value.floatValue())));
        this.pitch.limit(0D, 4D).tooltip(UIKeys.ACTIONS_SOUND_PITCH);
        this.x = new UITrackpad(value -> this.editor.editMultiple(this.clip.position, field -> field.get().x = value));
        this.y = new UITrackpad(value -> this.editor.editMultiple(this.clip.position, field -> field.get().y = value));
        this.z = new UITrackpad(value -> this.editor.editMultiple(this.clip.position, field -> field.get().z = value));
        this.follow = new UIToggle(UIKeys.ACTIONS_SOUND_FOLLOW, (b) -> this.editor.editMultiple(this.clip.follow, field -> field.set(b.getValue())));
        this.follow.tooltip(UIKeys.ACTIONS_SOUND_FOLLOW_TOOLTIP);
        this.fit = new UIToggle(UIKeys.ACTIONS_SOUND_FIT, (b) -> this.editor.editMultiple(this.clip.fit, field -> field.set(b.getValue())));
        this.fit.tooltip(UIKeys.ACTIONS_SOUND_FIT_TOOLTIP);
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.panels.add(new UISection(UIKeys.OVERLAYS_SOUNDS_MAIN, UI.row(this.pickSound, this.previewSound), this.sound, this.category, UI.row(this.volume, this.pitch), this.fit),
            new UISection(UIKeys.ACTIONS_ITEM_POSITION, new UITransformRow(this.x, this.y, this.z), this.follow));
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.sound.setText(this.clip.sound.get());
        int category = 0;

        for (SoundCategory value : SoundCategory.values())
        {
            if (value.name().equals(this.clip.category.get()))
            {
                category = value.ordinal();
            }
        }

        this.category.setValue(category);
        this.volume.setValue(this.clip.volume.get());
        this.pitch.setValue(this.clip.pitch.get());
        this.x.setValue(this.clip.position.get().x);
        this.y.setValue(this.clip.position.get().y);
        this.z.setValue(this.clip.position.get().z);
        this.follow.setValue(this.clip.follow.get());
        this.fit.setValue(this.clip.fit.get());
    }
}
