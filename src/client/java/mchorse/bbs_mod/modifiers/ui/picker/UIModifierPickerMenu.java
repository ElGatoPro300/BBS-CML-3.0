package mchorse.bbs_mod.modifiers.ui.picker;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.FormCapabilities;
import mchorse.bbs_mod.modifiers.model.ModifierCompatibility;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.ui.client.IModifierClientDescriptor;
import mchorse.bbs_mod.modifiers.ui.client.ModifierClientDescriptors;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.context.UITabbedContextMenu;
import mchorse.bbs_mod.ui.utils.context.ColorfulContextAction;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Shared Add-modifier menu (camera-style tabs + colorful rows). Used by the form
 * stack panel and the film Modifiers timeline context menu.
 */
public class UIModifierPickerMenu extends UITabbedContextMenu
{
    private Tab allTab;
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
        super(onClose);

        this.buildGroups(
            capabilities == null ? FormCapabilities.EMPTY : capabilities,
            typeFilter,
            addCallback
        );
        this.setupTabs();

        this.allView.relative(this).xy(0, 21).w(1F).h(1F, -21);
        this.add(this.allView);
    }

    private void buildGroups(
        FormCapabilities capabilities,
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

            buckets.computeIfAbsent(type.getUiCategory(), (c) -> new ArrayList<>()).add(type);
        }

        this.allTab = this.tab(UIKeys.MODIFIER_CATEGORY_ALL, Icons.LIST);

        List<UIModifierAllCategoriesView.Column> columns = new ArrayList<>();

        for (ModifierUiCategory category : ModifierUiCategory.values())
        {
            List<IModifierType> types = buckets.get(category);
            Tab tab = this.tab(UIKeys.C_MODIFIER_CATEGORY.get(category), this.iconFor(category));

            if (types == null || types.isEmpty())
            {
                this.addEmptyCategoryPlaceholder(tab);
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

        int available = 0;

        for (List<IModifierType> types : buckets.values())
        {
            available += types.size();
        }

        this.allView = new UIModifierAllCategoriesView(
            this.actions.scroll.scrollItemSize,
            columns,
            available,
            this::pickFromAllView
        );
    }

    @Override
    public void setTab(Tab targetTab)
    {
        super.setTab(targetTab);

        boolean all = targetTab == this.allTab;

        this.actions.setVisible(!all);
        this.allView.setVisible(all);
    }

    @Override
    protected int calculateWidth(UIContext context)
    {
        if (this.activeTab == this.allTab)
        {
            this.allView.layout();

            return this.allView.getContentWidth();
        }

        return super.calculateWidth(context);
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

    private void addEmptyCategoryPlaceholder(Tab tab)
    {
        ColorfulContextAction placeholder = new ColorfulContextAction(
            Icons.MORE,
            UIKeys.FORMS_EDITORS_MODIFIERS_EMPTY_CATEGORY,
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
        IKey label = descriptor != null
            ? descriptor.getDisplayName()
            : UIKeys.C_MODIFIER_TYPE.get(type.getId());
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
            default:
                return Icons.MORE;
        }
    }
}
