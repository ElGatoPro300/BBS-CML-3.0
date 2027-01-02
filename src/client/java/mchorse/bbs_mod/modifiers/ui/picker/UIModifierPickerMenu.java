package mchorse.bbs_mod.modifiers.ui.picker;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.ModifierFamilyUi;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.context.UITabbedContextMenu;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.context.ColorfulContextAction;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Shared Add-modifier menu (camera-style tabs + colorful rows). Used by the form
 * stack panel and the film Modifiers timeline context menu. The "All" tab hangs off
 * the left edge of the panel, so the category tabs span the full panel width and
 * line up with the columns of the "All" view.
 */
public class UIModifierPickerMenu extends UITabbedContextMenu
{
    /** Width of the "All" tab slot to the left of the panel. */
    private static final int ALL_TAB_WIDTH = 20;

    /** Height of the tab row, above the separator line. */
    private static final int TAB_HEIGHT = 20;

    private final Area panelArea = new Area();

    private final boolean compact = BBSSettings.modifiersCompactPicker == null || BBSSettings.modifiersCompactPicker.get();

    private Tab allTab;
    private UITabButton allButton;
    private UIModifierAllCategoriesView allView;
    private ContextAction pending;

    public UIModifierPickerMenu(FormCapabilities capabilities, Consumer<Link> addCallback, Runnable onClose)
    {
        this(capabilities, null, addCallback, onClose);
    }

    public UIModifierPickerMenu(
        FormCapabilities capabilities,
        Predicate<IModifierType> typeFilter,
        Consumer<Link> addCallback,
        Runnable onClose
    )
    {
        this(capabilities, null, null, typeFilter, addCallback, onClose);
    }

    /**
     * @param kind   the kind of stack the menu adds to; the categories that cannot exist in it are not shown ({@code null}: all)
     * @param family the only family it offers ({@code null}: both)
     */
    public UIModifierPickerMenu(
        FormCapabilities capabilities,
        ModifierStackKind kind,
        ModifierFamily family,
        Predicate<IModifierType> typeFilter,
        Consumer<Link> addCallback,
        Runnable onClose
    )
    {
        super(onClose);

        this.buildGroups(
            capabilities == null ? FormCapabilities.EMPTY : capabilities,
            kind,
            family,
            typeFilter,
            addCallback
        );
        this.setupTabs();

        /* The menu element also covers the "All" tab slot, the panel is the rest */
        this.tabRow.xy(ALL_TAB_WIDTH, 0).w(1F, -ALL_TAB_WIDTH).h(TAB_HEIGHT);

        /* Same explicit height as the "All" tab, so no category tab falls short of the separator */
        for (Tab tab : this.tabs)
        {
            tab.button.h(TAB_HEIGHT);
        }

        this.separator.xy(ALL_TAB_WIDTH, 20).w(1F, -ALL_TAB_WIDTH);
        this.actions.xy(ALL_TAB_WIDTH, 21).w(1F, -ALL_TAB_WIDTH).h(1F, -21);
        this.allView.relative(this).xy(ALL_TAB_WIDTH, 21).w(1F, -ALL_TAB_WIDTH).h(1F, -21);
        this.allButton.relative(this).xy(0, 0).wh(ALL_TAB_WIDTH, TAB_HEIGHT);
        this.add(this.allView, this.allButton);

        if (!this.allTab.actions.isEmpty())
        {
            this.setTab(this.allTab);
        }
    }

    private void buildGroups(
        FormCapabilities capabilities,
        ModifierStackKind kind,
        ModifierFamily family,
        Predicate<IModifierType> typeFilter,
        Consumer<Link> addCallback
    )
    {
        Map<ModifierUiCategory, List<IModifierType>> buckets = new EnumMap<>(ModifierUiCategory.class);

        for (IModifierType type : ModifierRegistry.INSTANCE.all())
        {
            if (typeFilter != null && !typeFilter.test(type))
            {
                continue;
            }

            buckets.computeIfAbsent(type.getUiCategory(family), (c) -> new ArrayList<>()).add(type);
        }

        /* The ones that are also of the other family go last */
        buckets.forEach((category, types) -> types.sort(Comparator.comparing((type) -> type.getUiCategory() != category)));

        /* Not part of the tab row: its button is placed outside the panel */
        this.allTab = new Tab(UIKeys.MODIFIER_CATEGORY_ALL, Icons.LIST);
        this.allButton = new UITabButton(IKey.EMPTY, this.allTab.tooltip, this.allTab.icon, (b) -> this.setTab(this.allTab));
        this.allTab.button = this.allButton;

        List<UIModifierAllCategoriesView.Column> columns = new ArrayList<>();

        for (ModifierUiCategory category : ModifierUiCategory.values())
        {
            if (!category.availableIn(kind) || family != null && ModifierFamily.of(category) != family)
            {
                continue;
            }

            List<IModifierType> types = buckets.get(category);
            Tab tab = this.tab(UIKeys.C_MODIFIER_CATEGORY.get(category), this.iconFor(category));

            if (types == null || types.isEmpty())
            {
                this.addEmptyCategoryPlaceholder(tab, ModifierFamily.of(category));
            }
            else
            {
                for (IModifierType type : types)
                {
                    this.addTypeAction(tab, type, capabilities, addCallback);
                }
            }

            columns.add(new UIModifierAllCategoriesView.Column(tab.actions));
            this.allTab.actions.addAll(tab.actions);
        }

        this.allButton.setEnabled(!this.allTab.actions.isEmpty());

        this.allView = new UIModifierAllCategoriesView(
            this.actions.scroll.scrollItemSize,
            columns,
            this.compact,
            getWidest(kind),
            this::pickFromAllView
        );
    }

    /** The menu of the modifiers in a stack of the same kind. */
    private static UIModifierAllCategoriesView.Widest getWidest(ModifierStackKind kind)
    {
        int columns = 0;
        List<IKey> names = new ArrayList<>();

        for (ModifierUiCategory category : ModifierUiCategory.values())
        {
            columns += category.availableIn(kind) && ModifierFamily.of(category) == ModifierFamily.MODIFIER ? 1 : 0;
        }

        for (IModifierType type : ModifierRegistry.INSTANCE.all())
        {
            if (ModifierFamily.of(type) == ModifierFamily.MODIFIER && (kind == null || type.supportsStack(kind)))
            {
                names.add(getName(type));
            }
        }

        return new UIModifierAllCategoriesView.Widest(columns, names);
    }

    private static IKey getName(IModifierType type)
    {
        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(type.getId());

        return descriptor != null ? descriptor.getDisplayName() : UIKeys.C_MODIFIER_TYPE.get(type.getId());
    }

    @Override
    public void setTab(Tab targetTab)
    {
        super.setTab(targetTab);

        boolean all = targetTab == this.allTab;

        this.actions.setVisible(!all);
        this.allView.setVisible(all);
        this.allButton.setActive(all);
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        this.panelArea.set(this.area.x + ALL_TAB_WIDTH, this.area.y, this.area.w - ALL_TAB_WIDTH, this.area.h);

        /* Shadows first, so one does not darken the other's surface */
        this.renderShadow(context, this.panelArea);
        this.renderShadow(context, this.allButton.area);
        this.renderSurface(context, this.panelArea);
        this.renderSurface(context, this.allButton.area);
    }

    @Override
    protected int calculateWidth(UIContext context)
    {
        this.allView.measure(context.batcher.getFont());

        if (this.activeTab == this.allTab)
        {
            this.allView.layout();
        }

        if (this.activeTab == this.allTab || this.compact || this.allView.isSingle())
        {
            return ALL_TAB_WIDTH + this.allView.getContentWidth();
        }

        return ALL_TAB_WIDTH + super.calculateWidth(context);
    }

    @Override
    protected int calculateHeight()
    {
        if (this.activeTab == this.allTab)
        {
            return 21 + this.allView.getContentHeight();
        }

        return super.calculateHeight();
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        if (this.pending != null)
        {
            ContextAction action = this.pending;

            this.pending = null;

            if (action.isEnabled() && action.runnable != null)
            {
                action.runnable.run();

                if (action.closesMenu())
                {
                    this.removeFromParent();
                }
            }

            return true;
        }

        return super.subMouseReleased(context);
    }

    @Override
    public void render(UIContext context)
    {
        super.render(context);

        if (this.activeTab == this.allTab)
        {
            this.allView.renderOverflow(context);
        }
    }

    private void pickFromAllView(List<ContextAction> selected)
    {
        if (!selected.isEmpty())
        {
            this.pending = selected.get(0);
        }
    }

    private void addEmptyCategoryPlaceholder(Tab tab, ModifierFamily family)
    {
        ColorfulContextAction placeholder = new ColorfulContextAction(
            Icons.MORE,
            ModifierFamilyUi.emptyCategory(family),
            () -> {},
            Colors.GRAY & Colors.RGB
        );

        placeholder.enabled(false);
        placeholder.ellipsize();
        tab.action(placeholder);
    }

    private void addTypeAction(Tab tab, IModifierType type, FormCapabilities capabilities, Consumer<Link> addCallback)
    {
        IModifierClientDescriptor descriptor = ModifierClientDescriptors.INSTANCE.get(type.getId());
        IKey label = getName(type);
        Icon icon = descriptor != null ? descriptor.getIcon() : Icons.MORE;
        int color = descriptor != null ? descriptor.getMenuAccentColor() : Colors.GRAY & Colors.RGB;
        ModifierCompatibility compatibility = type.evaluateCompatibility(capabilities);
        boolean ok = compatibility.isOk();
        Runnable runnable = () ->
        {
            if (addCallback != null && ok)
            {
                addCallback.accept(type.getId());
            }
        };
        ColorfulContextAction action = new ColorfulContextAction(icon, label, runnable, color);

        action.enabled(ok);
        action.ellipsize();

        if (!ok)
        {
            IKey tip = descriptor != null ? descriptor.getIncompatibilityTooltip(compatibility) : null;

            if (tip == null)
            {
                tip = UIKeys.FORMS_EDITORS_MODIFIERS_INCOMPATIBLE;
            }

            action.tooltip(tip, Colors.RED);
        }

        tab.action(action);
    }

    private Icon iconFor(ModifierUiCategory category)
    {
        switch (category)
        {
            case TRANSFORM:
                return Icons.POSE;
            case DEFORM:
                return Icons.WRENCH;
            case APPEARANCE:
                return Icons.BRUSH;
            case TIMING:
                return Icons.REFRESH;
            case GENERATE:
                return Icons.ADD;
            case SHADERS:
                return Icons.PARTICLE;
            case OVERLAY:
                return Icons.DUPE;
            case CONSTRAINT:
                return ModifierFamilyUi.icon(ModifierFamily.CONSTRAINT);
            default:
                return Icons.MORE;
        }
    }
}
