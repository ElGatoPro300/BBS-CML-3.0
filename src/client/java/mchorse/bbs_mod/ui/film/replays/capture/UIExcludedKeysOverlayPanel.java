package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The list of the NBT keys that the capture does not record as tracks: the saved one of the capture window, or the one
 * of a replay. A key is added by name, a selected one is taken off, and the defaults can be put back. The list is given
 * to the callback after each change.
 */
public class UIExcludedKeysOverlayPanel extends UIOverlayPanel
{
    private final Set<String> keys;
    private final Consumer<Set<String>> callback;

    private final UIStringList list;
    private final UITextbox name;
    private final UILabel warning;

    public UIExcludedKeysOverlayPanel(Set<String> keys, Consumer<Set<String>> callback)
    {
        super(UIKeys.FILM_MOB_CAPTURE_EXCLUDED_KEYS);

        this.resizable(240, 200);
        this.keys = new HashSet<>(keys);
        this.callback = callback;

        this.list = new UIStringList((selected) -> this.updateWarning(selected));
        this.list.background();
        this.name = new UITextbox(256, null);
        this.warning = UI.label(UIKeys.FILM_MOB_CAPTURE_EXCLUDED_KEYS_HEAVY);
        this.warning.setVisible(false);

        UIButton add = new UIButton(UIKeys.GENERAL_ADD, (b) -> this.addKey());
        UIButton remove = new UIButton(UIKeys.GENERAL_REMOVE, (b) -> this.removeSelected());
        UIButton restore = new UIButton(UIKeys.FILM_MOB_CAPTURE_EXCLUDED_KEYS_RESTORE, (b) -> this.restore());

        add.w(60).h(20);
        this.name.w(1F, -66).h(20);

        UIElement addRow = UI.row(6, 0, 20, this.name, add);
        UIElement buttonRow = UI.row(6, 0, 20, remove, restore);

        this.list.relative(this.content).xy(6, 6).w(1F, -12).h(1F, -82);
        this.warning.relative(this.content).x(6).y(1F, -72).w(1F, -12).h(14);
        addRow.relative(this.content).x(6).y(1F, -54).w(1F, -12).h(20);
        buttonRow.relative(this.content).x(6).y(1F, -28).w(1F, -12).h(20);

        this.content.add(this.list, this.warning, addRow, buttonRow);
        this.fill();
    }

    private void fill()
    {
        this.list.clear();
        this.list.add(this.keys);
        this.list.sort();
        this.warning.setVisible(false);
    }

    private void updateWarning(List<String> selected)
    {
        this.warning.setVisible(!selected.isEmpty() && NbtKeyRules.isHeavy(selected.get(0)));
    }

    private void addKey()
    {
        String key = NbtKeyRules.listKey(this.name.getText());

        if (key != null && this.keys.add(key))
        {
            this.name.setText("");
            this.changed();
        }
    }

    private void removeSelected()
    {
        String selected = this.list.getCurrentFirst();

        if (selected != null && this.keys.remove(selected))
        {
            this.changed();
        }
    }

    private void restore()
    {
        this.keys.clear();
        this.keys.addAll(NbtKeyRules.defaultExcluded());
        this.changed();
    }

    private void changed()
    {
        this.fill();
        this.callback.accept(new HashSet<>(this.keys));
    }
}
