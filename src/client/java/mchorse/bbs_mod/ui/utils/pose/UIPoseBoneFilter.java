package mchorse.bbs_mod.ui.utils.pose;

import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.ui.ValueBoneMarks;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Composes saved marks and text search without replacing the bone tree metadata. */
public final class UIPoseBoneFilter
{
    public final UISearchList<String> search;
    public final UIIcon toggle;

    private final UIPoseBoneStringList list;
    private final ValueBoneMarks savedMarks;
    private final ValueBoneMarks localMarks = new ValueBoneMarks("anonymous");
    private final ValueBoolean onlyMarked;
    private List<String> allBones = List.of();
    private String group = "";

    public UIPoseBoneFilter(UIPoseBoneStringList list, ValueBoneMarks marks, ValueBoolean onlyMarked)
    {
        this.list = list;
        this.savedMarks = marks;
        this.onlyMarked = onlyMarked;
        this.search = new UISearchList<>(list)
        {
            @Override
            public void filter(String text, boolean fill)
            {
                super.filter(text, fill);
                UIPoseBoneFilter.this.keepVisibleSelection();
            }
        };
        this.search.label(UIKeys.GENERAL_SEARCH);
        this.search.h(20 + UIConstants.LIST_ITEM_HEIGHT * 6);
        this.search.search.w(1F, -20);
        this.toggle = new UIIcon(() -> this.onlyMarked.get() ? Icons.VISIBLE : Icons.FILTER, button -> this.toggle());
        this.toggle.active(this.onlyMarked.get());
        this.toggle.tooltip(UIKeys.POSE_BONES_FILTER_MARKED_TOOLTIP);
        this.toggle.relative(this.search).x(1F, -20).y(0).wh(20, 20);
        this.search.add(this.toggle);
        this.list.marking(bone -> this.marks().marked(this.group).contains(bone), this::toggleBone);
        this.list.tooltip(UIKeys.POSE_BONES_MARK_TOOLTIP);
    }

    private ValueBoneMarks marks()
    {
        return this.group.isEmpty() ? this.localMarks : this.savedMarks;
    }

    public void bind(String group)
    {
        this.group = group == null ? "" : group;
        this.allBones = List.copyOf(this.list.getList());
        this.refresh();
    }

    public void toggle()
    {
        this.onlyMarked.set(!this.onlyMarked.get());
        this.refresh();
    }

    public void toggleBone(String bone)
    {
        if (!this.allBones.contains(bone)) return;
        this.marks().toggle(this.group, bone);
        this.refresh();
    }

    public void reveal(String bone)
    {
        if (!this.allBones.contains(bone)) return;
        if (this.onlyMarked.get() && !this.marks().marked(this.group).contains(bone))
        {
            this.onlyMarked.set(false);
            this.refresh();
        }
        if (!this.list.getVisibleList().contains(bone)) this.search.filter("", true);
    }

    private void refresh()
    {
        List<String> selected = new ArrayList<>(this.list.getCurrent());
        double scroll = this.list.scroll.getScroll();
        String query = this.search.search.getText();
        Set<String> marks = this.marks().marked(this.group);
        List<String> visible = this.onlyMarked.get()
            ? this.allBones.stream().filter(marks::contains).toList() : this.allBones;

        this.list.filter("");
        this.list.setList(new ArrayList<>(visible));
        this.list.flat(this.onlyMarked.get());
        this.list.emptyMessage(this.onlyMarked.get() ? UIKeys.POSE_BONES_EMPTY : null);
        this.list.filter(query);
        this.list.setCurrent(selected);
        this.keepVisibleSelection();
        this.list.scroll.setScroll(scroll);
        this.toggle.active(this.onlyMarked.get());
    }

    private void keepVisibleSelection()
    {
        List<String> visible = this.list.getVisibleList();
        List<String> selected = this.list.getCurrent().stream().filter(visible::contains).toList();
        if (selected.isEmpty() && !visible.isEmpty()) selected = List.of(visible.getFirst());
        this.list.setCurrent(selected);
        if (this.list.callback != null) this.list.callback.accept(this.list.getCurrent());
    }
}
