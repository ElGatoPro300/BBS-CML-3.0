package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.VanillaParticleEffects;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.KeyFavorites;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.RegistryNamespaceCatalog;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Tabbed Vanilla Particle picker overlay with All/Favorites tabs, mod/namespace filter,
 * live animated sprite/item preview, and live argument editing. As a {@link #picker} it stays open to add types to a list
 * or take them off it, in place of the arguments.
 */
public final class UIParticleListOverlay extends UIOverlayPanel
{
    private static final int PADDING = 6;
    private static final int GAP = 6;
    private static final int TAB_BAR_HEIGHT = 22;
    private static final int CONTROL_HEIGHT = 20;
    private static final int HEADER_CARD_HEIGHT = 36;
    private static final long DOUBLE_CLICK = 300L;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;
    private static final int STAR_INACTIVE_COLOR = 0x88aab3c2;

    private enum Tab
    {
        ALL,
        FAVORITES
    }

    private final List<String> allIds = new ArrayList<>();
    private final Map<String, Integer> namespaceCounts;
    private final Consumer<ResourceLocation> callback;
    private final Consumer<String> argumentsCallback;
    /** Whether a type is in the list this picks for; {@code null} when it picks one type. */
    private final Predicate<String> chosen;
    private final Consumer<String> toggle;

    private final UITabStrip tabs;
    private final UIElement leftPane;
    private final UIElement rightPane;
    private final UIButton modButton;
    private final ParticleList rows;
    private final UISearchList<String> list;
    private final UILabel emptyLabel;

    private final UILabel selectedTitleLabel;
    private final UILabel selectedIdLabel;
    private final UIIcon favoriteButton;
    private final UIIcon copyButton;
    private final UIVanillaParticlePreview preview;
    private final UITextbox argumentsField;
    private final UIButton exampleButton;
    private final UIButton pickButton;

    private Tab activeTab = Tab.ALL;
    private String selectedNamespace = RegistryNamespaceCatalog.NAMESPACE_ALL;
    private String selectedId = "";
    private String currentArguments = "";
    private long lastClick;

    /**
     * Picks the types of a list, any number of them.
     *
     * @param chosen whether a type is in the list
     * @param toggle puts a type in the list, or takes it off when it is there
     */
    public static UIParticleListOverlay picker(Predicate<String> chosen, Consumer<String> toggle)
    {
        return new UIParticleListOverlay(null, null, null, chosen, toggle);
    }

    public UIParticleListOverlay(ParticleSettings selected, Consumer<ResourceLocation> callback)
    {
        this(selected, callback, null);
    }

    public UIParticleListOverlay(ParticleSettings selected, Consumer<ResourceLocation> callback, Consumer<String> argumentsCallback)
    {
        this(selected, callback, argumentsCallback, null, null);
    }

    private UIParticleListOverlay(ParticleSettings selected, Consumer<ResourceLocation> callback, Consumer<String> argumentsCallback, Predicate<String> chosen, Consumer<String> toggle)
    {
        super(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_EDITOR_TITLE);

        this.resizable(460, 290);

        this.callback = callback;
        this.argumentsCallback = argumentsCallback;
        this.chosen = chosen;
        this.toggle = toggle;

        for (ResourceLocation id : BuiltInRegistries.PARTICLE_TYPE.keySet())
        {
            this.allIds.add(id.toString());
        }

        this.allIds.sort(String::compareToIgnoreCase);
        this.namespaceCounts = RegistryNamespaceCatalog.countNamespaces(this.allIds);

        this.selectedId = selected != null && selected.particle != null ? selected.particle.toString() : "";
        this.currentArguments = selected != null && selected.arguments != null ? selected.arguments : "";

        this.tabs = this.buildTabStrip();
        this.tabs.relative(this.content).xy(PADDING, 4).w(1F, -PADDING * 2).h(TAB_BAR_HEIGHT);

        int bodyTop = TAB_BAR_HEIGHT + 8;

        this.leftPane = new UIElement();
        this.leftPane.relative(this.content).xy(PADDING, bodyTop).w(0.49F, -PADDING - GAP / 2).h(1F, -(bodyTop + PADDING));

        this.rightPane = new UIElement();
        this.rightPane.relative(this.content).x(0.49F, GAP / 2).y(bodyTop).w(0.51F, -PADDING - GAP / 2).h(1F, -(bodyTop + PADDING));

        this.modButton = new UIButton(IKey.EMPTY, (b) -> this.openNamespaceMenu());
        this.modButton.relative(this.leftPane).xy(0, 0).w(1F).h(CONTROL_HEIGHT);

        this.rows = new ParticleList(this::onRowSelected, this::toggleFavorite, chosen);

        this.list = new UISearchList<>(this.rows);
        this.list.label(UIKeys.GENERAL_SEARCH);
        this.list.relative(this.leftPane).xy(0, CONTROL_HEIGHT + 4).w(1F).h(1F, -(CONTROL_HEIGHT + 4));

        this.emptyLabel = UI.label(IKey.EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.list.list).xy(6, 0).w(1F, -12).h(1F);

        this.leftPane.add(this.modButton, this.list, this.emptyLabel);

        /* Right pane: selected header card, animated preview, and arguments editor */
        UIElement headerCard = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0x55000000);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);
                super.render(context);
            }
        };
        headerCard.relative(this.rightPane).xy(0, 0).w(1F).h(HEADER_CARD_HEIGHT);

        this.favoriteButton = new UIIcon(Icons.FAVORITE, (b) ->
        {
            if (!this.selectedId.isEmpty())
            {
                this.toggleFavorite(this.selectedId);
            }
        });
        this.favoriteButton.tooltip(UIKeys.OVERLAYS_MODELS_FAVORITE_ADD, Direction.LEFT);
        this.favoriteButton.relative(headerCard).x(1F, -44).y(8).wh(20, 20);

        this.copyButton = new UIIcon(Icons.COPY, (b) ->
        {
            if (!this.selectedId.isEmpty())
            {
                Window.setClipboard(this.selectedId);
            }
        });
        this.copyButton.tooltip(UIKeys.TEXTURES_COPY, Direction.LEFT);
        this.copyButton.relative(headerCard).x(1F, -22).y(8).wh(20, 20);

        this.selectedTitleLabel = UI.label(IKey.EMPTY).color(Colors.WHITE);
        this.selectedTitleLabel.relative(headerCard).xy(8, 6).w(1F, -54).h(12);

        this.selectedIdLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.selectedIdLabel.relative(headerCard).xy(8, 19).w(1F, -54).h(12);

        headerCard.add(this.selectedTitleLabel, this.selectedIdLabel, this.favoriteButton, this.copyButton);

        int argsAreaH = chosen == null ? 44 : CONTROL_HEIGHT;

        this.preview = new UIVanillaParticlePreview();
        this.preview.relative(this.rightPane).xy(0, HEADER_CARD_HEIGHT + 6).w(1F).h(1F, -(HEADER_CARD_HEIGHT + argsAreaH + 12));

        UIElement argsContainer = new UIElement();
        argsContainer.relative(this.rightPane).x(0).y(1F, -argsAreaH).w(1F).h(argsAreaH);

        UILabel argsLabel = UI.label(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_ARGUMENTS).color(Colors.LIGHTEST_GRAY);
        argsLabel.relative(argsContainer).xy(0, 2).w(1F, -96).h(12);

        this.exampleButton = new UIButton(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_ARGUMENTS_EXAMPLE, (b) -> this.insertArgumentExample());
        this.exampleButton.relative(argsContainer).x(1F, -92).y(0).wh(92, 16);

        this.argumentsField = new UITextbox(1000, this::onArgumentsEdited);
        this.argumentsField.setText(this.currentArguments);
        this.argumentsField.relative(argsContainer).xy(0, 20).w(1F).h(22);

        argsContainer.add(argsLabel, this.exampleButton, this.argumentsField);

        this.pickButton = new UIButton(UIKeys.GENERAL_ADD, (b) -> this.togglePicked());
        this.pickButton.relative(this.rightPane).x(0).y(1F, -argsAreaH).w(1F).h(argsAreaH);

        this.rightPane.add(headerCard, this.preview, chosen == null ? argsContainer : this.pickButton);
        this.content.add(this.tabs, this.leftPane, this.rightPane);

        this.updateNamespaceButtonLabel();
        this.rebuildList();
        this.updateSelectionDetails();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.list.search);
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.addTab(this.createTabButton(Tab.ALL, Icons.PARTICLE, UIKeys.UNIFIED_PICK_TAB_ALL));
        strip.addTab(this.createTabButton(Tab.FAVORITES, Icons.FAVORITE, UIKeys.OVERLAYS_MODELS_TAB_FAVORITES));

        return strip;
    }

    private UIButton createTabButton(Tab tab, Icon icon, IKey label)
    {
        UIButton button = new UIButton(label, (b) -> this.switchTab(tab))
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean active = UIParticleListOverlay.this.activeTab == tab;
                boolean hover = this.area.isInside(context);
                int bg = active ? Colors.setA(BBSSettings.primaryColor.get(), 0.35F)
                    : (hover ? 0x33ffffff : 0x22000000);

                this.area.render(context.batcher, bg);

                if (active)
                {
                    int accent = Colors.A100 | BBSSettings.primaryColor.get();

                    context.batcher.box(this.area.x, this.area.ey() - 2, this.area.ex(), this.area.ey(), accent);
                }

                String text = this.label.get();
                int textW = context.batcher.getFont().getWidth(text);
                int totalW = 16 + 4 + textW;
                int startX = this.area.mx() - totalW / 2;
                int iconColor = active ? Colors.WHITE : Colors.LIGHTEST_GRAY;

                context.batcher.icon(icon, iconColor, startX, this.area.my() - 8);
                context.batcher.textShadow(text, startX + 20, this.area.my() - context.batcher.getFont().getHeight() / 2, active ? Colors.WHITE : Colors.LIGHTER_GRAY);
            }
        };

        button.h(TAB_BAR_HEIGHT);

        return button;
    }

    private void switchTab(Tab tab)
    {
        if (this.activeTab == tab)
        {
            return;
        }

        this.activeTab = tab;
        this.rebuildList();
    }

    private void openNamespaceMenu()
    {
        UISimpleContextMenu menu = new UISimpleContextMenu();
        IKey allLabel = UIKeys.OVERLAYS_MODELS_FOLDER_COUNT.format(
            UIKeys.UNIFIED_PICK_MOD_ALL.get(),
            this.allIds.size()
        );

        menu.actions.add(new ContextAction(Icons.GLOBE, allLabel, () ->
        {
            this.selectedNamespace = RegistryNamespaceCatalog.NAMESPACE_ALL;
            this.updateNamespaceButtonLabel();
            this.rebuildList();
        }));

        for (Map.Entry<String, Integer> entry : this.namespaceCounts.entrySet())
        {
            String ns = entry.getKey();
            IKey label = UIKeys.OVERLAYS_MODELS_FOLDER_COUNT.format(ns, entry.getValue());

            menu.actions.add(new ContextAction(Icons.FOLDER, label, () ->
            {
                this.selectedNamespace = ns;
                this.updateNamespaceButtonLabel();
                this.rebuildList();
            }));
        }

        this.getContext().replaceContextMenu(menu);
    }

    private void updateNamespaceButtonLabel()
    {
        String current = this.selectedNamespace.isEmpty()
            ? UIKeys.UNIFIED_PICK_MOD_ALL.get()
            : this.selectedNamespace;

        this.modButton.label = UIKeys.UNIFIED_PICK_MOD_LABEL.format(current);
    }

    private void rebuildList()
    {
        List<String> source = RegistryNamespaceCatalog.filterByNamespace(this.allIds, this.selectedNamespace);
        List<String> filtered = new ArrayList<>();

        for (String id : source)
        {
            if (this.activeTab == Tab.ALL || KeyFavorites.isFavorite(BBSSettings.favoriteParticles, id))
            {
                filtered.add(id);
            }
        }

        this.list.list.clear();
        this.list.list.add(filtered);
        this.list.filter(this.list.search.getText(), true);

        if (!this.selectedId.isEmpty() && filtered.contains(this.selectedId))
        {
            this.list.list.setCurrentScroll(this.selectedId);
        }

        boolean empty = filtered.isEmpty();

        this.emptyLabel.setVisible(empty);
        this.emptyLabel.label = this.activeTab == Tab.FAVORITES
            ? UIKeys.UNIFIED_PICK_EMPTY_FAVORITES
            : UIKeys.UNIFIED_PICK_EMPTY_ALL;
    }

    private void onRowSelected(List<String> values)
    {
        if (values == null || values.isEmpty())
        {
            return;
        }

        String id = values.get(0);
        long now = System.currentTimeMillis();
        boolean twice = id.equals(this.selectedId) && now - this.lastClick < DOUBLE_CLICK;

        this.selectedId = id;
        this.lastClick = twice ? 0L : now;

        ResourceLocation rid = ResourceLocation.tryParse(id);

        if (rid != null && this.callback != null)
        {
            this.callback.accept(rid);
        }

        this.updateSelectionDetails();

        if (twice)
        {
            this.togglePicked();
        }
    }

    private void togglePicked()
    {
        if (this.toggle != null && !this.selectedId.isEmpty())
        {
            this.toggle.accept(this.selectedId);
            this.updatePickButton();
        }
    }

    private void updatePickButton()
    {
        this.pickButton.setEnabled(!this.selectedId.isEmpty());
        this.pickButton.label = this.chosen != null && this.chosen.test(this.selectedId) ? UIKeys.GENERAL_REMOVE : UIKeys.GENERAL_ADD;
    }

    private void onArgumentsEdited(String args)
    {
        this.currentArguments = args == null ? "" : args;

        if (this.argumentsCallback != null)
        {
            this.argumentsCallback.accept(this.currentArguments);
        }

        this.refreshSelectedPreview();
    }

    private void insertArgumentExample()
    {
        ResourceLocation rid = ResourceLocation.tryParse(this.selectedId);
        String example = VanillaParticleEffects.argumentExample(rid);

        if (!example.isEmpty())
        {
            this.argumentsField.setText(example);
            this.onArgumentsEdited(example);
        }
    }

    private void toggleFavorite(String id)
    {
        KeyFavorites.toggle(BBSSettings.favoriteParticles, id);

        if (this.activeTab == Tab.FAVORITES)
        {
            this.rebuildList();
        }

        this.updateFavoriteButton();
    }

    private void updateSelectionDetails()
    {
        if (this.selectedId.isEmpty())
        {
            this.selectedTitleLabel.label = UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_EDITOR_PICK;
            this.selectedIdLabel.label = IKey.EMPTY;
            this.exampleButton.setVisible(false);
        }
        else
        {
            int colon = this.selectedId.indexOf(':');
            String path = colon >= 0 ? this.selectedId.substring(colon + 1) : this.selectedId;

            this.selectedTitleLabel.label = IKey.constant(path);
            this.selectedIdLabel.label = IKey.constant(this.selectedId);

            ResourceLocation rid = ResourceLocation.tryParse(this.selectedId);
            String example = VanillaParticleEffects.argumentExample(rid);

            this.exampleButton.setVisible(!example.isEmpty());
        }

        this.updateFavoriteButton();
        this.updatePickButton();
        this.refreshSelectedPreview();
    }

    private void refreshSelectedPreview()
    {
        ResourceLocation rid = ResourceLocation.tryParse(this.selectedId);

        this.preview.setParticle(rid, this.currentArguments);

        if (rid != null)
        {
            ParticleSettings iconSettings = new ParticleSettings();

            iconSettings.particle = rid;
            iconSettings.arguments = this.currentArguments;
            this.rows.setIcon(this.selectedId, iconSettings);
        }
    }

    private void updateFavoriteButton()
    {
        boolean favorite = !this.selectedId.isEmpty() && KeyFavorites.isFavorite(BBSSettings.favoriteParticles, this.selectedId);

        this.favoriteButton.iconColor(favorite ? STAR_ACTIVE_COLOR : Colors.LIGHTER_GRAY);
        this.favoriteButton.tooltip(
            favorite ? UIKeys.OVERLAYS_MODELS_FAVORITE_REMOVE : UIKeys.OVERLAYS_MODELS_FAVORITE_ADD,
            Direction.LEFT
        );
    }

    /** Every type, with a star for the favorites at the end of the row and a bar at the start for the ones that are in the list this picks for. */
    private static final class ParticleList extends UIParticleIdList
    {
        private final Consumer<String> onToggleFavorite;
        private final Predicate<String> chosen;

        private ParticleList(Consumer<List<String>> callback, Consumer<String> onToggleFavorite, Predicate<String> chosen)
        {
            super(callback);

            this.onToggleFavorite = onToggleFavorite;
            this.chosen = chosen;
        }

        @Override
        protected void clickAction(String id)
        {
            this.onToggleFavorite.accept(id);
        }

        @Override
        protected void renderElementPart(UIContext context, String id, int i, int x, int y, boolean hover, boolean selected)
        {
            super.renderElementPart(context, id, i, x, y, hover, selected);

            if (this.chosen != null && this.chosen.test(id))
            {
                context.batcher.box(x, y, x + 2, y + this.scroll.scrollItemSize, Colors.A100 | BBSSettings.primaryColor.get());
            }
        }

        @Override
        protected void renderAction(UIContext context, String id, int x, int y, boolean hover)
        {
            boolean favorite = KeyFavorites.isFavorite(BBSSettings.favoriteParticles, id);

            if (favorite || hover)
            {
                context.batcher.icon(Icons.FAVORITE, favorite ? STAR_ACTIVE_COLOR : STAR_INACTIVE_COLOR, x, y);
            }
        }
    }
}
