package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.film.pov.PovToastPresets;
import mchorse.bbs_mod.film.replays.pov.actions.PovToastClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UILabelListOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Label;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.List;

public final class UIPovToastClip extends UIPovVisualClip<PovToastClip>
{
    public UIPovToastClip(PovToastClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void contentSheets()
    {
        this.sheet(this.clip.heading, UIKeys.CAMERA_PANELS_TITLE);
        this.sheet(this.clip.message, UIKeys.ACTIONS_CHAT_MESSAGE);
        this.sheet(this.clip.item, UIKeys.ACTIONS_ITEM_STACK);
        this.sheet(this.clip.progress, UIKeys.BOSS_BAR.get("progress"));
        this.sheet(this.clip.progressVisible, UIKeys.FORMS_EDITORS_GENERAL_VISIBLE);
        this.sheet(this.clip.headingColor, UIKeys.BOSS_BAR.get("text_color"));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.panels.add(new UISection(UIKeys.PRESETS_TITLE, new UIButton(UIKeys.GENERAL_PRESETS, button -> this.openPresets())));
        this.panels.add(new UISection(UIKeys.BOSS_BAR.get("style"), new UIButton(UIKeys.BOSS_BAR.get("style"), button ->
            this.getContext().replaceContextMenu(menu ->
            {
                for (String type : List.of("advancement", "recipe", "tutorial", "system"))
                {
                    menu.action(Icons.MATERIAL, IKey.constant("minecraft:toast/" + type), () ->
                        this.editor.editMultiple(this.clip.type, value -> value.set(type)));
                }
            }))));
    }

    private void openPresets()
    {
        List<Label<String>> labels = PovToastPresets.entries().stream()
            .map(entry -> new Label<>(() -> PovToastPresets.label(entry).getString(), entry.id())).toList();
        UILabelListOverlayPanel overlay = new UILabelListOverlayPanel(UIKeys.PRESETS_TITLE, labels, null);
        overlay.callback(id ->
        {
            PovToastPresets.Entry entry = PovToastPresets.entries().stream().filter(value -> value.id().equals(id)).findFirst().orElseThrow();
            this.editor.editMultiple(this.clip, value -> PovToastPresets.apply(value, entry));
            this.editor.embedView(null);
            this.resetKeyframes();
            this.fillData();
            overlay.close();
        });
        UIOverlay.addOverlay(this.getContext(), overlay, 0.6F, 0.7F);
    }
}
