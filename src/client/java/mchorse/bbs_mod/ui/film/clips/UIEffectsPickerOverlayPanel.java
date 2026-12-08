package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip.EffectFamily;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.clips.UIEffectsClip.EffectGroup;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * CML 3.0 visual effects picker for {@link UIEffectsClip} with family filters,
 * group cards with drill-down into individual channels, global search, and instant multi-add.
 */
public final class UIEffectsPickerOverlayPanel extends UIWindowOverlayPanel
{
    public enum Tab
    {
        EFFECTS,
        CHANNELS
    }

    private static final int PADDING = 8;
    private static final int GAP = 6;
    private static final int TAB_H = 22;
    private static final int CHIP_H = 20;
    private static final int NAV_H = 22;
    private static final int CARD_H = 38;
    private static final int CHANNEL_CARD_H = 32;
    private static final int HEADER_H = 18;
    private static final int ADDED_COLOR = 0xff3fd477;
    private static final int REMOVE_COLOR = 0xffe85d5d;

    private final Set<String> addedChannels = new HashSet<>();
    private final Consumer<EffectGroup> onAddGroup;
    private final Consumer<EffectGroup> onRemoveGroup;
    private final Consumer<String> onAddChannel;
    private final Consumer<String> onRemoveChannel;
    private final Runnable onOpenClassic;

    private final UITabStrip tabs;
    private final UIElement statsBadge;
    private final UIElement familyBar;
    private final UIElement navBar;
    private final UIIcon backButton;
    private final UILabel breadcrumbLabel;
    private final UITextbox search;
    private final UIScrollView gridScroll;
    private final UILabel emptyLabel;

    private Tab activeTab;
    private EffectFamily selectedFamily;
    private EffectGroup inspectedGroup;

    public UIEffectsPickerOverlayPanel(
        Tab initialTab,
        List<String> existingChannels,
        Consumer<EffectGroup> onAddGroup,
        Consumer<EffectGroup> onRemoveGroup,
        Consumer<String> onAddChannel,
        Consumer<String> onRemoveChannel,
        Runnable onOpenClassic
    )
    {
        super(UIKeys.EFFECTS_PICKER_TITLE);

        this.resizable(540, 360);

        this.activeTab = initialTab == null ? Tab.EFFECTS : initialTab;
        this.onAddGroup = onAddGroup;
        this.onRemoveGroup = onRemoveGroup;
        this.onAddChannel = onAddChannel;
        this.onRemoveChannel = onRemoveChannel;
        this.onOpenClassic = onOpenClassic;

        if (existingChannels != null)
        {
            this.addedChannels.addAll(existingChannels);
        }

        UIIcon classicIcon = new UIIcon(Icons.LIST, (b) ->
        {
            this.close();

            if (this.onOpenClassic != null)
            {
                this.onOpenClassic.run();
            }
        });
        classicIcon.tooltip(UIKeys.CURVE_PICKER_CLASSIC_LIST, Direction.BOTTOM);
        this.icons.addBefore(this.close, classicIcon);
        this.icons.resize();

        /* Row 1: Effects / Channels tab strip + summary pill */
        UIElement topBar = new UIElement();
        topBar.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(TAB_H);

        this.tabs = this.buildTabStrip();
        this.tabs.relative(topBar).xy(0, 0).w(1F, -144).h(TAB_H);

        this.statsBadge = new StatsBadge();
        this.statsBadge.relative(topBar).x(1F, -140).y(0).wh(140, TAB_H);

        topBar.add(this.tabs, this.statsBadge);

        /* Row 2: Family filter chips */
        this.familyBar = this.buildFamilyBar();
        this.familyBar.relative(this.content).xy(PADDING, PADDING + TAB_H + GAP).w(1F, -PADDING * 2).h(CHIP_H);

        /* Row 3: Back + Breadcrumb + Search */
        int navY = PADDING + TAB_H + GAP + CHIP_H + GAP;

        this.navBar = new UIElement();
        this.navBar.relative(this.content).xy(PADDING, navY).w(1F, -PADDING * 2).h(NAV_H);

        this.backButton = new UIIcon(Icons.ARROW_LEFT, (b) -> this.goBack());
        this.backButton.tooltip(UIKeys.TEXTURES_BROWSER_BACK, Direction.BOTTOM);
        this.backButton.relative(this.navBar).xy(0, 1).wh(20, 20);

        this.breadcrumbLabel = UI.label(IKey.EMPTY).labelAnchor(0F, 0.5F).color(Colors.WHITE);
        this.breadcrumbLabel.relative(this.navBar).xy(24, 0).w(1F, -184).h(NAV_H);

        this.search = new UITextbox(100, (t) -> this.rebuildGrid());
        this.search.placeholder(UIKeys.GENERAL_SEARCH);
        this.search.relative(this.navBar).x(1F, -156).y(1).wh(156, 20);

        this.navBar.add(this.backButton, this.breadcrumbLabel, this.search);

        int gridTop = navY + NAV_H + GAP;

        this.gridScroll = new UIScrollView();
        this.gridScroll.column(GAP).vertical().stretch().scroll().padding(6);
        this.gridScroll.scroll.scrollSpeed = CARD_H * 2;
        this.gridScroll.relative(this.content).xy(PADDING, gridTop).w(1F, -PADDING * 2).h(1F, -(gridTop + PADDING));

        this.emptyLabel = UI.label(UIKeys.CURVE_PICKER_EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.gridScroll).xy(10, 0).w(1F, -20).h(1F);

        this.content.add(topBar, this.familyBar, this.navBar, this.gridScroll, this.emptyLabel);

        this.rebuildGrid();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.search);
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        super.renderBackground(context);

        this.renderPane(context, this.gridScroll.area.x, this.gridScroll.area.y, this.gridScroll.area.ex(), this.gridScroll.area.ey());
        this.renderField(context, this.search.area, this.search.isFocused());
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.addTab(this.createTabButton(Tab.EFFECTS, Icons.LIGHT, UIKeys.EFFECTS_PICKER_TAB_EFFECTS));
        strip.addTab(this.createTabButton(Tab.CHANNELS, Icons.GRAPH, UIKeys.EFFECTS_PICKER_TAB_CHANNELS));

        return strip;
    }

    private UIButton createTabButton(Tab tab, Icon icon, IKey label)
    {
        UIButton button = new UIButton(label, (b) ->
        {
            if (this.activeTab != tab)
            {
                this.activeTab = tab;
                this.inspectedGroup = null;
                this.rebuildGrid();
            }
        })
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean active = UIEffectsPickerOverlayPanel.this.activeTab == tab;
                boolean hover = this.area.isInside(context);
                int primary = Colors.A100 | BBSSettings.primaryColor.get();
                int bg = active ? Colors.setA(primary, 0.34F) : (hover ? 0x2cffffff : 0x1c000000);

                this.area.render(context.batcher, bg);

                if (active)
                {
                    context.batcher.box(this.area.x, this.area.ey() - 2, this.area.ex(), this.area.ey(), primary);
                }

                FontRenderer font = context.batcher.getFont();
                String text = this.label.get();
                int totalW = 16 + 4 + font.getWidth(text);
                int startX = this.area.mx() - totalW / 2;

                context.batcher.icon(icon, active ? Colors.WHITE : Colors.LIGHTEST_GRAY, startX, this.area.my() - 8);
                context.batcher.textShadow(text, startX + 20, this.area.my() - font.getHeight() / 2, active ? Colors.WHITE : Colors.LIGHTER_GRAY);
            }
        };

        button.h(TAB_H);

        return button;
    }

    private UIElement buildFamilyBar()
    {
        UIElement row = new UIElement();

        row.row(4).height(CHIP_H);
        row.add(this.createFamilyChip(null, UIKeys.EFFECTS_PICKER_FAMILY_ALL, Colors.A100 | BBSSettings.primaryColor.get()));

        for (EffectFamily family : EffectFamily.values())
        {
            row.add(this.createFamilyChip(family, EffectsClipTrackCatalog.getFamilyTitle(family), Colors.A100 | family.color));
        }

        return row;
    }

    private UIButton createFamilyChip(EffectFamily family, IKey label, int accentColor)
    {
        UIButton chip = new UIButton(label, (b) ->
        {
            this.selectedFamily = family;
            this.inspectedGroup = null;
            this.rebuildGrid();
        })
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean active = UIEffectsPickerOverlayPanel.this.selectedFamily == family;
                boolean hover = this.area.isInside(context);
                int accent = family == null ? (Colors.A100 | BBSSettings.primaryColor.get()) : accentColor;
                int bg = active ? Colors.setA(accent, 0.30F) : (hover ? 0x28ffffff : 0x18000000);
                int border = active ? Colors.setA(accent, 0.85F) : 0x26ffffff;

                this.area.render(context.batcher, bg);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);

                if (active)
                {
                    context.batcher.box(this.area.x, this.area.ey() - 2, this.area.ex(), this.area.ey(), accent);
                }

                FontRenderer font = context.batcher.getFont();
                String text = font.limitToWidth(this.label.get(), Math.max(12, this.area.w - 8));

                context.batcher.textShadow(text, this.area.mx() - font.getWidth(text) / 2, this.area.my() - font.getHeight() / 2, active ? Colors.WHITE : Colors.LIGHTER_GRAY);
            }
        };

        chip.h(CHIP_H);

        return chip;
    }

    private void goBack()
    {
        if (this.inspectedGroup != null)
        {
            this.inspectedGroup = null;
            this.rebuildGrid();
        }
    }

    private void updateBreadcrumb()
    {
        this.backButton.setEnabled(this.inspectedGroup != null);

        List<String> parts = new ArrayList<>();

        parts.add(this.activeTab == Tab.EFFECTS ? UIKeys.EFFECTS_PICKER_TAB_EFFECTS.get() : UIKeys.EFFECTS_PICKER_TAB_CHANNELS.get());

        if (this.inspectedGroup != null)
        {
            parts.add(this.inspectedGroup.title.get());
        }
        else if (this.selectedFamily != null)
        {
            parts.add(EffectsClipTrackCatalog.getFamilyTitle(this.selectedFamily).get());
        }

        this.breadcrumbLabel.label = IKey.constant(String.join("  ›  ", parts));
    }

    private void rebuildGrid()
    {
        this.gridScroll.removeAll();
        this.gridScroll.scroll.setScroll(0D);
        this.updateBreadcrumb();

        String rawQuery = this.search.getText();
        String needle = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
        int count;

        if (this.inspectedGroup != null)
        {
            count = this.populateGroupChannels(this.inspectedGroup, needle);
        }
        else if (this.activeTab == Tab.CHANNELS)
        {
            count = this.populateAllChannels(needle);
        }
        else
        {
            count = this.populateEffectGroups(needle);
        }

        this.emptyLabel.setVisible(count == 0);
        this.gridScroll.resize();
    }

    private int populateEffectGroups(String needle)
    {
        List<UIElement> cards = new ArrayList<>();

        for (EffectGroup group : UIEffectsClip.EFFECT_GROUPS)
        {
            if (group.channels.isEmpty())
            {
                continue;
            }

            String category = EffectsClip.getChannelCategory(group.channels.get(0));
            EffectFamily family = EffectsClip.getCategoryFamily(category);

            if (this.selectedFamily != null && this.selectedFamily != family)
            {
                continue;
            }

            if (!needle.isEmpty() && !this.matchesGroup(group, family, needle))
            {
                continue;
            }

            cards.add(new EffectGroupCard(group, family));
        }

        this.flushTwoColumn(cards, CARD_H);

        return cards.size();
    }

    private int populateGroupChannels(EffectGroup group, String needle)
    {
        int total = 0;

        /* Quick card to add or remove every channel in this effect group at once */
        if (needle.isEmpty())
        {
            String category = EffectsClip.getChannelCategory(group.channels.get(0));

            this.gridScroll.add(new EffectGroupCard(group, EffectsClip.getCategoryFamily(category), true));
        }

        Map<String, List<String>> bySub = new LinkedHashMap<>();

        for (String channelId : group.channels)
        {
            if (!needle.isEmpty() && !this.matchesChannel(channelId, group, needle))
            {
                continue;
            }

            String sub = EffectsClip.getChannelSubcategory(channelId);
            String key = sub == null ? "" : sub;

            bySub.computeIfAbsent(key, (k) -> new ArrayList<>()).add(channelId);
        }

        for (Map.Entry<String, List<String>> entry : bySub.entrySet())
        {
            if (!entry.getKey().isEmpty())
            {
                String subTitle = L10n.lang("bbs.ui.camera.panels.effects.subgroup." + entry.getKey()).get();

                this.gridScroll.add(new SectionHeader(subTitle, group.icon, group.color, entry.getValue().size()));
            }

            List<UIElement> cards = new ArrayList<>();

            for (String channelId : entry.getValue())
            {
                cards.add(new ChannelCard(channelId, group));
                total += 1;
            }

            this.flushTwoColumn(cards, CHANNEL_CARD_H);
        }

        return total;
    }

    private int populateAllChannels(String needle)
    {
        int total = 0;

        for (EffectGroup group : UIEffectsClip.EFFECT_GROUPS)
        {
            if (group.channels.isEmpty())
            {
                continue;
            }

            String category = EffectsClip.getChannelCategory(group.channels.get(0));
            EffectFamily family = EffectsClip.getCategoryFamily(category);

            if (this.selectedFamily != null && this.selectedFamily != family)
            {
                continue;
            }

            List<UIElement> cards = new ArrayList<>();

            for (String channelId : group.channels)
            {
                if (!needle.isEmpty() && !this.matchesChannel(channelId, group, needle))
                {
                    continue;
                }

                cards.add(new ChannelCard(channelId, group));
                total += 1;
            }

            if (!cards.isEmpty())
            {
                this.gridScroll.add(new SectionHeader(group.title.get(), group.icon, group.color, cards.size()));
                this.flushTwoColumn(cards, CHANNEL_CARD_H);
            }
        }

        return total;
    }

    private boolean matchesGroup(EffectGroup group, EffectFamily family, String needle)
    {
        if (group.title.get().toLowerCase(Locale.ROOT).contains(needle)
            || EffectsClipTrackCatalog.getFamilyTitle(family).get().toLowerCase(Locale.ROOT).contains(needle))
        {
            return true;
        }

        for (String channelId : group.channels)
        {
            if (channelId.toLowerCase(Locale.ROOT).contains(needle)
                || EffectsClipTrackCatalog.getTrackTitle(channelId).get().toLowerCase(Locale.ROOT).contains(needle))
            {
                return true;
            }
        }

        return false;
    }

    private boolean matchesChannel(String channelId, EffectGroup group, String needle)
    {
        if (channelId.toLowerCase(Locale.ROOT).contains(needle)
            || EffectsClipTrackCatalog.getTrackTitle(channelId).get().toLowerCase(Locale.ROOT).contains(needle)
            || group.title.get().toLowerCase(Locale.ROOT).contains(needle))
        {
            return true;
        }

        String sub = EffectsClip.getChannelSubcategory(channelId);

        return sub != null && L10n.lang("bbs.ui.camera.panels.effects.subgroup." + sub).get().toLowerCase(Locale.ROOT).contains(needle);
    }

    private void flushTwoColumn(List<UIElement> cards, int height)
    {
        List<UIElement> pending = new ArrayList<>(2);

        for (UIElement card : cards)
        {
            pending.add(card);

            if (pending.size() == 2)
            {
                this.addGridRow(pending, height);
                pending = new ArrayList<>(2);
            }
        }

        if (!pending.isEmpty())
        {
            this.addGridRow(pending, height);
        }
    }

    private void addGridRow(List<UIElement> items, int height)
    {
        UIElement row = new UIElement();

        row.row(GAP).height(height);

        for (UIElement item : items)
        {
            row.add(item);
        }

        while (items.size() < 2)
        {
            UIElement spacer = new UIElement();

            spacer.h(height);
            row.add(spacer);
            items.add(spacer);
        }

        this.gridScroll.add(row);
    }

    private int countAddedInGroup(EffectGroup group)
    {
        int count = 0;

        for (String id : group.channels)
        {
            if (this.addedChannels.contains(id))
            {
                count += 1;
            }
        }

        return count;
    }

    private int countAddedGroups()
    {
        int count = 0;

        for (EffectGroup group : UIEffectsClip.EFFECT_GROUPS)
        {
            if (this.countAddedInGroup(group) > 0)
            {
                count += 1;
            }
        }

        return count;
    }

    private void toggleGroup(EffectGroup group)
    {
        if (this.countAddedInGroup(group) == group.channels.size())
        {
            if (this.onRemoveGroup == null)
            {
                return;
            }

            this.addedChannels.removeAll(group.channels);
            UIUtils.playClick();
            this.onRemoveGroup.accept(group);

            return;
        }

        this.addedChannels.addAll(group.channels);
        UIUtils.playClick();

        if (this.onAddGroup != null)
        {
            this.onAddGroup.accept(group);
        }
    }

    private void toggleChannel(String channelId)
    {
        if (this.addedChannels.contains(channelId))
        {
            if (this.onRemoveChannel == null)
            {
                return;
            }

            this.addedChannels.remove(channelId);
            UIUtils.playClick();
            this.onRemoveChannel.accept(channelId);

            return;
        }

        this.addedChannels.add(channelId);
        UIUtils.playClick();

        if (this.onAddChannel != null)
        {
            this.onAddChannel.accept(channelId);
        }
    }

    private final class StatsBadge extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            String text = UIKeys.EFFECTS_PICKER_ADDED_COUNT.format(
                UIEffectsPickerOverlayPanel.this.countAddedGroups(),
                UIEffectsClip.EFFECT_GROUPS.size()
            ).get();
            int pillW = font.getWidth(text) + 12;
            int x = this.area.ex() - pillW;
            int y = this.area.my() - 7;

            context.batcher.box(x, y, x + pillW, y + 14, Colors.setA(ADDED_COLOR, 0.22F));
            context.batcher.outline(x, y, x + pillW, y + 14, Colors.setA(ADDED_COLOR, 0.65F));
            context.batcher.textShadow(text, x + 6, y + (14 - font.getHeight()) / 2, Colors.WHITE);
        }
    }

    private static final class SectionHeader extends UIElement
    {
        private final String title;
        private final Icon icon;
        private final int color;
        private final int count;

        private SectionHeader(String title, Icon icon, int color, int count)
        {
            this.title = title;
            this.icon = icon;
            this.color = Colors.A100 | color;
            this.count = count;
            this.h(HEADER_H);
        }

        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();

            context.batcher.box(this.area.x, this.area.y + 2, this.area.x + 2, this.area.ey() - 2, this.color);
            context.batcher.icon(this.icon, this.color, this.area.x + 6, this.area.my() - 8);
            context.batcher.textShadow(this.title, this.area.x + 26, this.area.my() - font.getHeight() / 2, Colors.WHITE);

            String countStr = String.valueOf(this.count);
            int w = font.getWidth(countStr);

            context.batcher.text(countStr, this.area.ex() - w - 4, this.area.my() - font.getHeight() / 2, Colors.LIGHTEST_GRAY);
            context.batcher.box(this.area.x, this.area.ey() - 1, this.area.ex(), this.area.ey(), 0x20ffffff);
        }
    }

    private final class EffectGroupCard extends UIElement
    {
        private final EffectGroup group;
        private final EffectFamily family;
        private final boolean headerCard;
        private final boolean showInspect;

        private EffectGroupCard(EffectGroup group, EffectFamily family)
        {
            this(group, family, false);
        }

        private EffectGroupCard(EffectGroup group, EffectFamily family, boolean headerCard)
        {
            this.group = group;
            this.family = family;
            this.headerCard = headerCard;
            this.showInspect = !headerCard && group.channels.size() > 1;
            this.h(CARD_H);
        }

        private boolean isHoveringInspect(UIContext context)
        {
            return this.showInspect && this.area.isInside(context) && context.mouseX >= this.area.ex() - 24;
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                if (this.isHoveringInspect(context))
                {
                    UIUtils.playClick();
                    UIEffectsPickerOverlayPanel.this.inspectedGroup = this.group;
                    UIEffectsPickerOverlayPanel.this.rebuildGrid();

                    return true;
                }

                UIEffectsPickerOverlayPanel.this.toggleGroup(this.group);

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            int added = UIEffectsPickerOverlayPanel.this.countAddedInGroup(this.group);
            int total = this.group.channels.size();
            boolean full = added == total;
            boolean partial = added > 0 && !full;
            boolean hover = this.area.isInside(context);
            boolean hoverInspect = this.isHoveringInspect(context);
            boolean hoverRemove = full && hover && !hoverInspect && UIEffectsPickerOverlayPanel.this.onRemoveGroup != null;
            int accent = hoverRemove ? REMOVE_COLOR : (full ? ADDED_COLOR : (Colors.A100 | this.group.color));
            int bg = hoverRemove
                ? Colors.setA(REMOVE_COLOR, 0.24F)
                : (full
                    ? Colors.setA(ADDED_COLOR, hover ? 0.24F : 0.16F)
                    : (hover ? Colors.setA(accent, 0.22F) : 0x24000000));
            int border = hoverRemove
                ? Colors.setA(REMOVE_COLOR, 0.90F)
                : (full
                    ? Colors.setA(ADDED_COLOR, 0.85F)
                    : (hover ? Colors.setA(accent, 0.85F) : 0x35ffffff));

            this.area.render(context.batcher, bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);
            context.batcher.box(this.area.x, this.area.y, this.area.x + 3, this.area.ey(), accent);

            FontRenderer font = context.batcher.getFont();
            Icon leadIcon = hoverRemove ? Icons.REMOVE : (full ? Icons.CHECKMARK : this.group.icon);

            context.batcher.icon(leadIcon, accent, this.area.x + 8, this.area.my() - 8);

            int rightLimit = this.area.ex() - 6;

            if (this.showInspect)
            {
                int inspectX = this.area.ex() - 24;

                if (hoverInspect)
                {
                    context.batcher.box(inspectX, this.area.y + 1, this.area.ex() - 1, this.area.ey() - 1, 0x30ffffff);
                }

                context.batcher.box(inspectX, this.area.y + 6, inspectX + 1, this.area.ey() - 6, 0x28ffffff);
                context.batcher.textShadow("›", inspectX + 10, this.area.my() - font.getHeight() / 2, hoverInspect ? Colors.WHITE : Colors.LIGHTER_GRAY);
                rightLimit = inspectX - 6;
            }

            String badge = partial ? (added + "/" + total) : String.valueOf(total);
            int badgeW = font.getWidth(badge) + 8;
            int badgeX = rightLimit - badgeW;
            int textX = this.area.x + 28;
            int maxW = Math.max(20, badgeX - textX - 6);

            String title = this.headerCard
                ? UIKeys.EFFECTS_PICKER_ADD_ALL.format(this.group.title.get()).get()
                : this.group.title.get();
            String sub = EffectsClipTrackCatalog.getFamilyTitle(this.family).get()
                + " · " + UIKeys.EFFECTS_PICKER_CHANNELS_COUNT.format(total).get();

            context.batcher.textShadow(font.limitToWidth(title, maxW), textX, this.area.y + 7, Colors.WHITE);
            context.batcher.text(font.limitToWidth(sub, maxW), textX, this.area.y + 21, Colors.LIGHTEST_GRAY);

            int badgeColor = hoverRemove ? REMOVE_COLOR : ((full || partial) ? ADDED_COLOR : accent);
            int badgeBg = Colors.setA(badgeColor, 0.24F);

            context.batcher.box(badgeX, this.area.my() - 6, badgeX + badgeW, this.area.my() + 7, badgeBg);
            context.batcher.textShadow(badge, badgeX + 4, this.area.my() - font.getHeight() / 2, (full || partial || hoverRemove) ? badgeColor : Colors.WHITE);
        }
    }

    private final class ChannelCard extends UIElement
    {
        private final String channelId;
        private final EffectGroup group;
        private final String title;

        private ChannelCard(String channelId, EffectGroup group)
        {
            this.channelId = channelId;
            this.group = group;
            this.title = EffectsClipTrackCatalog.getTrackTitle(channelId).get();
            this.h(CHANNEL_CARD_H);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                UIEffectsPickerOverlayPanel.this.toggleChannel(this.channelId);

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            boolean added = UIEffectsPickerOverlayPanel.this.addedChannels.contains(this.channelId);
            boolean hover = this.area.isInside(context);
            boolean hoverRemove = added && hover && UIEffectsPickerOverlayPanel.this.onRemoveChannel != null;
            int accent = hoverRemove ? REMOVE_COLOR : (added ? ADDED_COLOR : (Colors.A100 | this.group.color));
            int bg = hoverRemove
                ? Colors.setA(REMOVE_COLOR, 0.24F)
                : (added
                    ? Colors.setA(ADDED_COLOR, hover ? 0.24F : 0.16F)
                    : (hover ? Colors.setA(accent, 0.20F) : 0x22000000));
            int border = hoverRemove
                ? Colors.setA(REMOVE_COLOR, 0.90F)
                : (added
                    ? Colors.setA(ADDED_COLOR, 0.85F)
                    : (hover ? Colors.setA(accent, 0.85F) : 0x30ffffff));

            this.area.render(context.batcher, bg);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);
            context.batcher.box(this.area.x, this.area.y, this.area.x + 3, this.area.ey(), accent);

            FontRenderer font = context.batcher.getFont();
            int textX = this.area.x + 26;
            int maxW = Math.max(20, this.area.ex() - textX - 8);
            Icon leadIcon = hoverRemove ? Icons.REMOVE : (added ? Icons.CHECKMARK : this.group.icon);

            context.batcher.icon(leadIcon, accent, this.area.x + 7, this.area.my() - 8);
            context.batcher.textShadow(font.limitToWidth(this.title, maxW), textX, this.area.y + 6, Colors.WHITE);
            context.batcher.text(font.limitToWidth(this.channelId, maxW), textX, this.area.y + 18, Colors.LIGHTEST_GRAY);
        }
    }
}
