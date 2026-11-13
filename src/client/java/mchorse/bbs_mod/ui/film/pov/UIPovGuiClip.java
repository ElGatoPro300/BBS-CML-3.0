package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

public final class UIPovGuiClip extends UIPovVisualClip<PovGuiClip>
{
    public UIPovGuiClip(PovGuiClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void contentSheets()
    {
        this.sheet(this.clip.heading, UIKeys.CAMERA_PANELS_TITLE);
        this.sheet(this.clip.carried, UIKeys.POV.get("cursor_item"));
        this.sheet(this.clip.level, UIKeys.HOTBAR.get("level"));
        this.sheet(this.clip.cursorVisible, UIKeys.POV.get("cursor"));
        this.sheet(this.clip.cursorX, UIKeys.POV.get("cursor_x"));
        this.sheet(this.clip.cursorY, UIKeys.POV.get("cursor_y"));
        for (int i = 0; i < this.clip.slots.getList().size(); i++)
        {
            this.sheet("slots/" + i, this.clip.slot(i).item, UIKeys.POV.get("inventory_slot").format(i + 1));
        }
        for (int i = 0; i < this.clip.properties.getList().size(); i++)
        {
            this.sheet("properties/" + i, this.clip.property(i).value, UIKeys.FILM_WORKSPACE_PROPERTIES);
        }
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.panels.add(new UISection(UIKeys.BOSS_BAR.get("style"), new UIButton(UIKeys.BOSS_BAR.get("style"), button ->
            this.getContext().replaceContextMenu(menu ->
            {
                List<String> types = new ArrayList<>(List.of("minecraft:inventory", "minecraft:creative_inventory"));
                for (Identifier id : Registries.SCREEN_HANDLER.getIds())
                {
                    if (id.getNamespace().equals("minecraft") && !id.getPath().equals("lectern"))
                    {
                        types.add(id.toString());
                    }
                }
                types.sort(String::compareTo);
                for (String type : types)
                {
                    menu.action(Icons.BLOCK, IKey.constant(type), () -> this.editor.editMultiple(this.clip.type, value -> value.set(type)));
                }
            }))));
    }
}
