package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.film.pov.gui.PovGuiMountAdapter;
import mchorse.bbs_mod.film.replays.pov.actions.PovGuiClip;
import mchorse.bbs_mod.film.replays.pov.actions.PovText;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.undo.IUndo;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public final class UIPovGuiClip extends UIPovVisualClip<PovGuiClip>
{
    private UISection bookPages;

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
        if (this.clip.type.get().equals("minecraft:game_mode"))
        {
            this.sheet(this.clip.mode, UIKeys.POV.get("game_mode"));
        }
        this.sheet(this.clip.cursorVisible, UIKeys.POV.get("cursor"));
        this.sheet(this.clip.cursorX, UIKeys.POV.get("cursor_x"));
        this.sheet(this.clip.cursorY, UIKeys.POV.get("cursor_y"));
        if (this.clip.type.get().equals("minecraft:book") || this.clip.type.get().equals("minecraft:book_edit") || this.clip.type.get().equals("minecraft:lectern"))
        {
            this.sheet("book/page", this.clip.book.pageIndex, UIKeys.POV.get("book_page"));
            this.sheet("book/count", this.clip.book.count, UIKeys.POV.get("book_pages"));
            for (int i = 0; i < this.clip.book.pages.getList().size(); i++)
            {
                this.sheet("book/pages/" + i, this.clip.book.page(i).text, UIKeys.POV.get("book_page_number").format(i + 1));
            }
            if (this.clip.type.get().equals("minecraft:book_edit"))
            {
                this.sheet("book/title", this.clip.book.title, UIKeys.CAMERA_PANELS_TITLE);
                this.sheet("book/signing", this.clip.book.signing, UIKeys.POV.get("book_signing"));
                this.sheet("book/signed_by", this.clip.book.signedBy, UIKeys.POV.get("book_byline"));
                this.sheet("book/cursor", this.clip.book.cursor, UIKeys.POV.get("cursor"));
                this.sheet("book/selection", this.clip.book.selection, UIKeys.POV.get("selection"));
                this.sheet("book/title_cursor", this.clip.book.titleCursor, UIKeys.POV.get("cursor"));
                this.sheet("book/title_selection", this.clip.book.titleSelection, UIKeys.POV.get("selection"));
            }
        }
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
                List<String> types = new ArrayList<>(List.of("minecraft:inventory", "minecraft:creative_inventory", "minecraft:book", "minecraft:book_edit", "minecraft:horse", "minecraft:game_mode"));
                for (ResourceLocation id : BuiltInRegistries.MENU.keySet())
                {
                    if (id.getNamespace().equals("minecraft"))
                    {
                        types.add(id.toString());
                    }
                }
                types.sort(String::compareTo);
                for (String type : types)
                {
                    menu.action(Icons.BLOCK, IKey.constant(type), () ->
                    {
                        this.editor.editMultiple(this.clip, value ->
                        {
                            value.type.set(type);
                            if (type.equals("minecraft:horse"))
                            {
                                PovGuiMountAdapter.preset(value);
                            }
                            if ((type.equals("minecraft:book") || type.equals("minecraft:book_edit")) && value.book.pages.getList().isEmpty())
                            {
                                value.book.page(0).text.insert(0, PovText.empty());
                                value.book.count.insert(0, 1);
                            }
                        });
                        this.refreshSheets();
                    });
                }
            }))));
        this.bookPages = new UISection(UIKeys.POV.get("book_pages"), new UIButton(UIKeys.POV.get("book_add_page"), button ->
        {
            this.editor.editMultiple(this.clip, value ->
            {
                int index = value.book.pages.getList().size();
                value.book.page(index).text.insert(0, PovText.empty());
                value.book.count.insert(0, index + 1);
            });
            this.refreshSheets();
        }));
        this.panels.add(this.bookPages);
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.bookPages.setVisible(this.clip.type.get().equals("minecraft:book") || this.clip.type.get().equals("minecraft:book_edit") || this.clip.type.get().equals("minecraft:lectern"));
    }

    @Override
    public void handleUndo(IUndo<ValueGroup> undo, boolean redo)
    {
        this.refreshSheets();
    }

    private void refreshSheets()
    {
        this.editor.embedView(null);
        this.resetKeyframes();
        this.fillData();
    }
}
