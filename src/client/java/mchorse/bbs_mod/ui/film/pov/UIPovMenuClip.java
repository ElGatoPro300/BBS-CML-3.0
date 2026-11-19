package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.film.pov.PovMenuPresets;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuButton;
import mchorse.bbs_mod.film.replays.pov.actions.PovMenuClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;

public final class UIPovMenuClip extends UIPovVisualClip<PovMenuClip>
{
    public UIPovMenuClip(PovMenuClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void contentSheets()
    {
        this.sheet(this.clip.heading, UIKeys.CAMERA_PANELS_TITLE);
        this.sheet(this.clip.message, UIKeys.ACTIONS_CHAT_MESSAGE);
        this.sheet(this.clip.score, UIKeys.POV.get("score"));
        this.sheet(this.clip.shade, UIKeys.CAMERA_PANELS_IMAGE_OPACITY);
        this.sheet(this.clip.cursorVisible, UIKeys.POV.get("cursor"));
        this.sheet(this.clip.cursorX, UIKeys.POV.get("cursor_x"));
        this.sheet(this.clip.cursorY, UIKeys.POV.get("cursor_y"));
        for (PovMenuButton button : this.clip.buttons.getList())
        {
            String path = "buttons/" + button.getId() + "/";
            this.buttonSheet(path, button.text, UIKeys.BOSS_BAR.get("text"));
            this.buttonSheet(path, button.active, UIKeys.CAMERA_PANELS_ENABLED);
            this.buttonSheet(path, button.visible, UIKeys.FORMS_EDITORS_GENERAL_VISIBLE);
            for (KeyframeChannel<Double> channel : List.of(button.x, button.y, button.width, button.height))
            {
                this.buttonSheet(path, channel, UIKeys.HOTBAR.get(channel.getId()));
            }
        }
    }

    private void buttonSheet(String path, KeyframeChannel<?> channel, IKey label)
    {
        this.keyframes.view.addSheet(new UIKeyframeSheet(path + channel.getId(), label, 0x55CCFF, false, channel, null));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.panels.add(new UISection(UIKeys.BOSS_BAR.get("presets"), new UIButton(UIKeys.BOSS_BAR.get("presets"), button ->
            this.getContext().replaceContextMenu(menu ->
            {
                for (String type : List.of("game_menu", "death", "sleep"))
                {
                    menu.action(Icons.GEAR, IKey.constant("minecraft:" + type), () ->
                    {
                        this.editor.editMultiple(this.clip, value -> PovMenuPresets.apply(value, type, value.canvasWidth.get(), value.canvasHeight.get()));
                        this.editor.embedView(null);
                        this.resetKeyframes();
                        this.fillData();
                    });
                }
            }))));
    }
}
