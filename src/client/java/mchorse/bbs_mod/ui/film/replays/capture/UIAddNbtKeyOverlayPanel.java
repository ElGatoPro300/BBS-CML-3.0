package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules;
import mchorse.bbs_mod.film.capture.nbt.NbtValueKind;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIDropdown;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.Locale;
import java.util.Map;

/**
 * Adds a track: an NBT key (picked from the keys the mob writes, or typed, with its type) or an entry of the data tracker
 * that the mob of a mod declares. The key names are data, shown as they are.
 */
public class UIAddNbtKeyOverlayPanel extends UIOverlayPanel
{
    private final Map<String, NbtValueKind> keys;
    private final Map<String, String> entries;
    private final Listener listener;

    private boolean data;
    private NbtValueKind kind = NbtValueKind.INT;

    private final UIButton source;
    private final UIDropdown type;
    private final UISearchList<String> list;
    private final UITextbox name;

    /** What was chosen: an NBT key with its kind, or a data entry by its name. */
    public interface Listener
    {
        void add(boolean data, String name, NbtValueKind kind);
    }

    /**
     * @param keys    the NBT keys known for the mob, with their kinds
     * @param entries the entries of the data tracker that can be tracks
     */
    public UIAddNbtKeyOverlayPanel(Map<String, NbtValueKind> keys, Map<String, String> entries, Listener listener)
    {
        super(UIKeys.FILM_MOB_CAPTURE_ADD_KEY);

        this.resizable(260, 260);
        this.keys = keys;
        this.entries = entries;
        this.listener = listener;

        this.source = new UIButton(UIKeys.FILM_MOB_CAPTURE_SOURCE_NBT, (b) -> this.switchSource());
        this.type = new UIDropdown((b) -> this.kind = NbtValueKind.values()[b.getValue()]);

        for (NbtValueKind option : NbtValueKind.values())
        {
            this.type.addLabel(typeLabel(option));
        }

        this.type.setValue(this.kind.ordinal());
        this.list = new UISearchList<>(this.createList());
        this.name = new UITextbox(256, null);

        UIButton add = new UIButton(UIKeys.GENERAL_ADD, (b) -> this.add());

        this.list.label(UIKeys.GENERAL_SEARCH);
        this.source.relative(this.content).x(6).y(6).w(1F, -12).h(20);
        this.list.relative(this.content).x(6).y(30).w(1F, -12).h(1F, -88);

        add.w(60).h(20);
        this.name.w(1F, -66).h(20);

        UIElement row = UI.row(6, 0, 20, this.name, add);

        row.relative(this.content).x(6).y(1F, -52).w(1F, -12).h(20);
        this.type.relative(this.content).x(6).y(1F, -28).w(1F, -12).h(20);

        this.content.add(this.source, this.list, row, this.type);
        this.fill();
    }

    /** The keys or entries: an entry is shown with its type, and no entry at all is explained. */
    private UIStringList createList()
    {
        return new UIStringList((picked) -> this.pick(picked.get(0)))
        {
            @Override
            public void render(UIContext context)
            {
                super.render(context);

                if (UIAddNbtKeyOverlayPanel.this.data && UIAddNbtKeyOverlayPanel.this.entries.isEmpty())
                {
                    context.batcher.wallText(UIKeys.FILM_MOB_CAPTURE_NO_DATA_ENTRIES.get(), this.area.x + 4, this.area.y + 4, Colors.LIGHTEST_GRAY, Math.max(1, this.area.w - 8));
                }
            }

            @Override
            protected String elementToString(UIContext context, int i, String element)
            {
                String type = UIAddNbtKeyOverlayPanel.this.data ? UIAddNbtKeyOverlayPanel.this.entries.get(element) : null;

                /* The type names are NBT terms, the same in every language */
                return type == null ? element : element + " (" + type.toLowerCase(Locale.ROOT) + ")";
            }
        };
    }

    private void switchSource()
    {
        this.data = !this.data;
        this.source.label = this.data ? UIKeys.FILM_MOB_CAPTURE_SOURCE_DATA : UIKeys.FILM_MOB_CAPTURE_SOURCE_NBT;
        this.type.setVisible(!this.data);
        this.name.setText("");
        this.fill();
    }

    /** The type names are NBT terms, the same in every language. */
    private static IKey typeLabel(NbtValueKind kind)
    {
        return IKey.raw(kind == NbtValueKind.COMPLEX ? "SNBT" : kind.name().toLowerCase(Locale.ROOT));
    }

    private void fill()
    {
        this.list.list.clear();
        this.list.list.add(this.data ? this.entries.keySet() : this.keys.keySet());
        this.list.list.sort();
        this.list.filter("", true);
    }

    private void pick(String picked)
    {
        this.name.setText(picked);

        NbtValueKind known = this.data ? null : this.keys.get(picked);

        if (known != null)
        {
            this.kind = known;
            this.type.setValue(known.ordinal());
        }
    }

    private void add()
    {
        String typed = this.name.getText().trim();
        boolean valid = this.data ? this.entries.containsKey(typed) : NbtKeyRules.listKey(typed) != null;

        if (!valid)
        {
            this.getContext().notifyError(UIKeys.FILM_MOB_CAPTURE_KEY_INVALID);

            return;
        }

        this.listener.add(this.data, typed, this.kind);
        this.close();
    }
}
