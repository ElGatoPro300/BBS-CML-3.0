package mchorse.bbs_mod.ui.forms.editors.panels.widgets;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.platform.Ids;
import mchorse.bbs_mod.platform.Stacks;
import mchorse.bbs_mod.settings.values.ui.KeyFavorites;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextarea;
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
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import com.mojang.brigadier.StringReader;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Tabbed Item and Block picker overlay with All/Favorites tabs, mod/namespace filter,
 * 2x live preview card, labeled item fields (custom name, count, NBT), block state
 * properties, and player inventory quick-pick grid.
 */
public class UIUnifiedPickOverlayPanel extends UIOverlayPanel
{
    private static final int PADDING = 6;
    private static final int GAP = 6;
    private static final int TAB_BAR_HEIGHT = 22;
    private static final int CONTROL_HEIGHT = 20;
    private static final int HEADER_CARD_HEIGHT = 38;
    private static final int PREVIEW_SLOT_SIZE = 34;
    private static final int STAR_ACTIVE_COLOR = 0xffffc845;

    public enum PickerMode
    {
        ITEM,
        BLOCK
    }

    private enum Tab
    {
        ALL,
        FAVORITES
    }

    private final PickerMode mode;
    private final ValueStringKeys favoritesStore;
    private final Consumer<ItemStack> itemCallback;
    private final Consumer<BlockState> blockCallback;
    private final Map<String, Integer> namespaceCounts;

    private final UITabStrip tabs;
    private final UIElement leftPane;
    private final UIElement rightPane;
    private final UIButton modButton;
    private final UISearchList<String> list;
    private final UILabel emptyLabel;
    private final UILabel selectedTitleLabel;
    private final UILabel selectedIdLabel;
    private final UIIcon favoriteButton;
    private final UIIcon clearButton;
    private final UIPlayerInventoryGrid inventoryGrid;
    private final UITextbox itemName;
    private final UITrackpad itemCount;
    private final UITextarea itemNbt;
    private final UIElement blockProperties;

    private Tab activeTab = Tab.ALL;
    private String selectedNamespace = RegistryNamespaceCatalog.NAMESPACE_ALL;
    private boolean editingItemNbt;
    private ItemStack itemStack = ItemStack.EMPTY;
    private BlockState blockState = Blocks.AIR.defaultBlockState();
    private String selectedId = "";

    public static UIUnifiedPickOverlayPanel forItem(Consumer<ItemStack> callback, ItemStack current)
    {
        return new UIUnifiedPickOverlayPanel(PickerMode.ITEM, callback, null, current == null ? ItemStack.EMPTY : current.copy(), null);
    }

    public static UIUnifiedPickOverlayPanel forBlock(Consumer<BlockState> callback, BlockState current)
    {
        return new UIUnifiedPickOverlayPanel(PickerMode.BLOCK, null, callback, ItemStack.EMPTY, current == null ? Blocks.AIR.defaultBlockState() : current);
    }

    private UIUnifiedPickOverlayPanel(PickerMode mode, Consumer<ItemStack> itemCallback, Consumer<BlockState> blockCallback, ItemStack itemStack, BlockState blockState)
    {
        super(mode == PickerMode.ITEM ? UIKeys.ACTIONS_ITEM_STACK : UIKeys.FORMS_EDITORS_BLOCK_TITLE);

        this.resizable(460, 300);

        this.mode = mode;
        this.favoritesStore = mode == PickerMode.ITEM ? BBSSettings.favoriteItems : BBSSettings.favoriteBlocks;
        this.itemCallback = itemCallback;
        this.blockCallback = blockCallback;
        this.itemStack = itemStack;
        this.blockState = blockState;
        this.namespaceCounts = RegistryNamespaceCatalog.countNamespaces(this.allIds());

        this.tabs = this.buildTabStrip();
        this.tabs.relative(this.content).xy(PADDING, 4).w(1F, -PADDING * 2).h(TAB_BAR_HEIGHT);

        int bodyTop = TAB_BAR_HEIGHT + 8;

        this.leftPane = new UIElement();
        this.leftPane.relative(this.content).xy(PADDING, bodyTop).w(0.47F, -PADDING - GAP / 2).h(1F, -(bodyTop + PADDING));

        this.rightPane = new UIElement();
        this.rightPane.relative(this.content).x(0.47F, GAP / 2).y(bodyTop).w(0.53F, -PADDING - GAP / 2).h(1F, -(bodyTop + PADDING));

        this.modButton = new UIButton(IKey.EMPTY, (b) -> this.openNamespaceMenu());
        this.modButton.relative(this.leftPane).xy(0, 0).w(1F).h(CONTROL_HEIGHT);

        UIRegistryIdList idList = new UIRegistryIdList(
            (values) ->
            {
                if (!values.isEmpty())
                {
                    this.selectId(values.get(0));
                }
            },
            mode,
            this.favoritesStore,
            this::toggleFavorite
        );
        idList.background();

        this.list = new UISearchList<>(idList);
        this.list.label(UIKeys.GENERAL_SEARCH);

        this.emptyLabel = UI.label(IKey.EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.list.list).xy(6, 0).w(1F, -12).h(1F);

        this.leftPane.add(this.modButton, this.list, this.emptyLabel);

        UIElement headerCard = this.buildHeaderCard();

        headerCard.relative(this.rightPane).xy(0, 0).w(1F).h(HEADER_CARD_HEIGHT);

        this.selectedTitleLabel = UI.label(IKey.EMPTY).color(Colors.WHITE);
        this.selectedTitleLabel.relative(headerCard).xy(PREVIEW_SLOT_SIZE + 8, 5).w(1F, -(PREVIEW_SLOT_SIZE + 56)).h(12);

        this.selectedIdLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.selectedIdLabel.relative(headerCard).xy(PREVIEW_SLOT_SIZE + 8, 20).w(1F, -(PREVIEW_SLOT_SIZE + 56)).h(12);

        this.favoriteButton = new UIIcon(Icons.FAVORITE, (b) -> this.toggleFavorite(this.selectedId));
        this.favoriteButton.relative(headerCard).x(1F, -42).y(9).wh(20, 20);

        this.clearButton = new UIIcon(Icons.CLOSE, (b) -> this.clearSelection());
        this.clearButton.tooltip(UIKeys.UNIFIED_PICK_CLEAR, Direction.LEFT);
        this.clearButton.relative(headerCard).x(1F, -20).y(9).wh(20, 20);

        headerCard.add(this.selectedTitleLabel, this.selectedIdLabel, this.favoriteButton, this.clearButton);

        this.inventoryGrid = new UIPlayerInventoryGrid(this::pickFromInventory);
        this.inventoryGrid.relative(this.rightPane).x(0).y(1F, -UIPlayerInventoryGrid.GRID_HEIGHT).w(1F).h(UIPlayerInventoryGrid.GRID_HEIGHT);

        this.itemName = new UITextbox(1000, (value) ->
        {
            if (this.mode != PickerMode.ITEM)
            {
                return;
            }

            Stacks.setName(this.itemStack, value.isEmpty() ? null : Component.literal(value));
            this.acceptItem(this.itemStack.copy());
            this.updateItemNbt();
            this.updateSelectionHeader();
        });
        this.itemCount = new UITrackpad((v) ->
        {
            if (this.mode != PickerMode.ITEM)
            {
                return;
            }

            this.itemStack.setCount(v.intValue());
            this.acceptItem(this.itemStack.copy());
            this.updateItemNbt();
        })
        {
            @Override
            public boolean isSlider()
            {
                return false;
            }
        };
        this.itemCount.integer().limit(1, 64, true);

        this.itemNbt = new UITextarea<>((v) ->
        {
            if (this.mode != PickerMode.ITEM)
            {
                return;
            }

            this.editingItemNbt = true;

            try
            {
                CompoundTag nbt = new TagParser(new StringReader(v.toString())).readStruct();
                ItemStack parsed = KeyframeFactories.ITEM_STACK.fromData(DataStorageUtils.fromNbt(nbt));

                this.acceptItem(parsed);
                this.selectId(BuiltInRegistries.ITEM.getKey(parsed.getItem()).toString());
            }
            catch (Exception e)
            {}
            finally
            {
                this.editingItemNbt = false;
            }
        }).background();
        this.itemNbt.wrap();

        this.blockProperties = UI.scrollView(4, 0);

        this.rightPane.add(headerCard);

        int detailTop = HEADER_CARD_HEIGHT + GAP;

        if (mode == PickerMode.ITEM)
        {
            UILabel nameLabel = UI.label(UIKeys.UNIFIED_PICK_ITEM_NAME, 12, Colors.LIGHTEST_GRAY);
            UILabel countLabel = UI.label(UIKeys.UNIFIED_PICK_ITEM_COUNT, 12, Colors.LIGHTEST_GRAY);

            nameLabel.relative(this.rightPane).xy(0, detailTop).w(0.66F, -3).h(12);
            countLabel.relative(this.rightPane).x(0.66F, 3).y(detailTop).w(0.34F, -3).h(12);

            this.itemName.relative(this.rightPane).xy(0, detailTop + 14).w(0.66F, -3).h(CONTROL_HEIGHT);
            this.itemCount.relative(this.rightPane).x(0.66F, 3).y(detailTop + 14).w(0.34F, -3).h(CONTROL_HEIGHT);

            int nbtTop = detailTop + 38;
            int nbtBoxTop = nbtTop + 14;
            UILabel nbtLabel = UI.label(UIKeys.UNIFIED_PICK_ITEM_NBT, 12, Colors.LIGHTEST_GRAY);

            nbtLabel.relative(this.rightPane).xy(0, nbtTop).w(1F).h(12);
            this.itemNbt.relative(this.rightPane).xy(0, nbtBoxTop).w(1F).h(1F, -(nbtBoxTop + UIPlayerInventoryGrid.GRID_HEIGHT + GAP));

            this.rightPane.add(nameLabel, countLabel, this.itemName, this.itemCount, nbtLabel, this.itemNbt, this.inventoryGrid);
        }
        else
        {
            int propsBoxTop = detailTop + 16;
            UILabel propsLabel = UI.label(UIKeys.FORMS_EDITORS_BLOCK_PROPERTIES, 14, Colors.LIGHTEST_GRAY);

            propsLabel.relative(this.rightPane).xy(0, detailTop).w(1F).h(14);
            this.blockProperties.relative(this.rightPane).xy(0, propsBoxTop).w(1F).h(1F, -(propsBoxTop + UIPlayerInventoryGrid.GRID_HEIGHT + GAP));

            this.rightPane.add(propsLabel, this.blockProperties, this.inventoryGrid);
        }

        this.content.add(this.tabs, this.leftPane, this.rightPane);

        if (mode == PickerMode.ITEM)
        {
            this.selectedId = BuiltInRegistries.ITEM.getKey(this.itemStack.getItem()).toString();
            this.itemCount.limit(1, Math.max(1, this.itemStack.getMaxStackSize()), true).setValue(Math.max(1, this.itemStack.getCount()));
            this.itemName.setText(this.itemStack.isEmpty() ? "" : this.itemStack.getHoverName().getString());
            this.updateItemNbt();
        }
        else
        {
            this.selectedId = BuiltInRegistries.BLOCK.getKey(this.blockState.getBlock()).toString();
            this.fillBlockProperties(this.blockState);
        }

        this.switchTab(Tab.ALL);
        this.updateSelectionHeader();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.list.search);
    }

    private UIElement buildHeaderCard()
    {
        return new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                this.area.render(context.batcher, 0x33000000);
                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);

                int slotX = this.area.x + 2;
                int slotY = this.area.y + 2;

                context.batcher.box(slotX, slotY, slotX + PREVIEW_SLOT_SIZE, slotY + PREVIEW_SLOT_SIZE, 0x55000000);
                context.batcher.outline(slotX, slotY, slotX + PREVIEW_SLOT_SIZE, slotY + PREVIEW_SLOT_SIZE, Colors.A25);

                ItemStack preview = UIUnifiedPickOverlayPanel.this.getPreviewStack();

                if (!preview.isEmpty())
                {
                    GuiGraphics graphics = context.batcher.getContext();
                    CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();

                    GuiMatrices.push(graphics);
                    GuiMatrices.translate(graphics, slotX + 1, slotY + 1);
                    GuiMatrices.scale(graphics, 2F, 2F);
                    consumers.setUI(true);
                    context.batcher.getContext().renderItem(preview, 0, 0);
                    consumers.setUI(false);
                    GuiMatrices.pop(graphics);
                }

                super.render(context);
            }
        };
    }

    private ItemStack getPreviewStack()
    {
        if (this.mode == PickerMode.ITEM)
        {
            return this.itemStack;
        }

        Item item = this.blockState == null ? Items.AIR : this.blockState.getBlock().asItem();

        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.active(() -> this.activeTab.ordinal());
        strip.background(() -> 0xff10151e);
        strip.fixed();
        strip.row(0);

        strip.addTab(this.createTabButton(Tab.ALL, Icons.BLOCK, UIKeys.UNIFIED_PICK_TAB_ALL));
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
                boolean selected = UIUnifiedPickOverlayPanel.this.activeTab == tab;
                int color = selected || this.hover ? Colors.WHITE : 0xffaab3c2;

                if (selected || this.hover)
                {
                    this.area.render(context.batcher, selected
                        ? Colors.setA(BBSSettings.primaryColor.get(), 0.22F)
                        : Colors.A12);
                }

                context.batcher.box(this.area.ex() - 1, this.area.y + 4, this.area.ex(), this.area.ey() - 4, Colors.A12);

                String rawText = this.label.get();
                int iconSize = 14;
                int gap = 4;
                int maxTextW = Math.max(0, this.area.w - iconSize - gap - 8);
                String text = context.batcher.getFont().limitToWidth(rawText, maxTextW);
                int textW = context.batcher.getFont().getWidth(text);
                int totalW = iconSize + gap + textW;
                int startX = this.area.mx() - totalW / 2;

                context.batcher.icon(icon, color, startX + iconSize / 2, this.area.my(), 0.5F, 0.5F);
                context.batcher.textShadow(text, startX + iconSize + gap, this.area.my() - context.batcher.getFont().getHeight() / 2, color);
            }
        };

        button.wh(0, TAB_BAR_HEIGHT);

        return button;
    }

    private List<String> allIds()
    {
        return this.mode == PickerMode.ITEM ? UIRegistryIdList.ITEM_IDS : UIRegistryIdList.BLOCK_IDS;
    }

    private void switchTab(Tab tab)
    {
        this.activeTab = tab;

        boolean showMods = tab == Tab.ALL && this.namespaceCounts.size() > 1;

        this.modButton.setVisible(showMods);

        if (showMods)
        {
            this.list.relative(this.leftPane).xy(0, CONTROL_HEIGHT + 4).w(1F).h(1F, -(CONTROL_HEIGHT + 4));
        }
        else
        {
            this.list.relative(this.leftPane).xy(0, 0).w(1F).h(1F);
        }

        this.leftPane.resize();
        this.updateNamespaceLabel();
        this.refreshEntries();
    }

    private void updateNamespaceLabel()
    {
        String current = this.selectedNamespace.isEmpty()
            ? UIKeys.UNIFIED_PICK_MOD_ALL.get()
            : this.selectedNamespace;

        this.modButton.label = UIKeys.UNIFIED_PICK_MOD_LABEL.format(current);
    }

    private void openNamespaceMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            IKey allLabel = UIKeys.OVERLAYS_MODELS_FOLDER_COUNT.format(
                UIKeys.UNIFIED_PICK_MOD_ALL.get(),
                this.allIds().size()
            );

            menu.action(Icons.FILTER, allLabel, this.selectedNamespace.isEmpty(), () -> this.selectNamespace(RegistryNamespaceCatalog.NAMESPACE_ALL));

            for (Map.Entry<String, Integer> entry : this.namespaceCounts.entrySet())
            {
                String ns = entry.getKey();
                IKey label = UIKeys.OVERLAYS_MODELS_FOLDER_COUNT.format(ns, entry.getValue());

                menu.action(Icons.BLOCK, label, ns.equals(this.selectedNamespace), () -> this.selectNamespace(ns));
            }
        });
    }

    private void selectNamespace(String namespace)
    {
        this.selectedNamespace = namespace == null ? RegistryNamespaceCatalog.NAMESPACE_ALL : namespace;
        this.updateNamespaceLabel();
        this.refreshEntries();
    }

    private void refreshEntries()
    {
        List<String> source = this.activeTab == Tab.FAVORITES
            ? KeyFavorites.getSorted(this.favoritesStore)
            : RegistryNamespaceCatalog.filterByNamespace(this.allIds(), this.selectedNamespace);

        this.list.list.clear();
        this.list.list.add(source);

        String query = this.list.search.getText();

        this.list.list.filter("");

        if (!query.isEmpty())
        {
            this.list.filter(query, false);
        }

        if (!this.selectedId.isEmpty() && source.contains(this.selectedId))
        {
            this.list.list.setCurrentScroll(this.selectedId);
        }

        this.emptyLabel.setVisible(source.isEmpty());
        this.emptyLabel.label = this.activeTab == Tab.FAVORITES
            ? UIKeys.UNIFIED_PICK_EMPTY_FAVORITES
            : UIKeys.UNIFIED_PICK_EMPTY_ALL;
    }

    private void toggleFavorite(String id)
    {
        if (id == null || id.isEmpty())
        {
            return;
        }

        KeyFavorites.toggle(this.favoritesStore, id);
        this.updateFavoriteButton();

        if (this.activeTab == Tab.FAVORITES)
        {
            this.refreshEntries();
        }
    }

    private void clearSelection()
    {
        if (this.mode == PickerMode.ITEM)
        {
            this.selectedId = BuiltInRegistries.ITEM.getKey(Items.AIR).toString();
            this.acceptItem(ItemStack.EMPTY);
            this.itemCount.limit(1, 64, true).setValue(1);
            this.itemName.setText("");
            this.updateItemNbt();
        }
        else
        {
            this.selectedId = BuiltInRegistries.BLOCK.getKey(Blocks.AIR).toString();
            this.acceptBlock(Blocks.AIR.defaultBlockState());
            this.fillBlockProperties(this.blockState);
        }

        this.updateSelectionHeader();
    }

    private void updateSelectionHeader()
    {
        String title = this.mode == PickerMode.ITEM && !this.itemStack.isEmpty()
            ? this.itemStack.getHoverName().getString()
            : UIRegistryIdList.labelFor(this.mode, this.selectedId);

        this.selectedTitleLabel.label = IKey.constant(title == null ? "" : title);
        this.selectedIdLabel.label = IKey.constant(this.selectedId == null ? "" : this.selectedId);
        this.updateFavoriteButton();
    }

    private void updateFavoriteButton()
    {
        boolean hasSelection = this.selectedId != null && !this.selectedId.isEmpty();

        this.favoriteButton.setEnabled(hasSelection);

        if (!hasSelection)
        {
            this.favoriteButton.iconColor(Colors.GRAY);
            this.favoriteButton.tooltip(UIKeys.OVERLAYS_MODELS_FAVORITE_ADD, Direction.LEFT);

            return;
        }

        boolean favorite = KeyFavorites.isFavorite(this.favoritesStore, this.selectedId);

        this.favoriteButton.iconColor(favorite ? STAR_ACTIVE_COLOR : Colors.WHITE);
        this.favoriteButton.tooltip(
            favorite ? UIKeys.OVERLAYS_MODELS_FAVORITE_REMOVE : UIKeys.OVERLAYS_MODELS_FAVORITE_ADD,
            Direction.LEFT
        );
    }

    private void selectId(String id)
    {
        if (id == null || id.isEmpty())
        {
            return;
        }

        this.selectedId = id;

        if (this.mode == PickerMode.ITEM)
        {
            Item item = GameRegistries.value(BuiltInRegistries.ITEM, Ids.parse(id));
            ItemStack selected;

            if (!this.itemStack.isEmpty() && this.itemStack.getItem() == item)
            {
                selected = this.itemStack.copy();
            }
            else
            {
                selected = new ItemStack(item);
                selected.setCount(Math.max(1, this.itemStack.getCount()));

                if (Stacks.hasName(this.itemStack))
                {
                    Stacks.copyName(this.itemStack, selected);
                }
            }

            this.acceptItem(selected);
            this.itemCount.limit(1, Math.max(1, selected.getMaxStackSize()), true).setValue(Math.max(1, selected.getCount()));
            this.itemName.setText(selected.isEmpty() ? "" : selected.getHoverName().getString());
            this.updateItemNbt();
        }
        else
        {
            Block block = GameRegistries.value(BuiltInRegistries.BLOCK, Ids.parse(id));
            BlockState selectedState = block.defaultBlockState();

            if (this.blockState != null && this.blockState.getBlock() == block)
            {
                selectedState = this.blockState;
            }

            this.acceptBlock(selectedState);
            this.fillBlockProperties(this.blockState);
        }

        this.updateSelectionHeader();
    }

    private void acceptItem(ItemStack stack)
    {
        this.itemStack = stack.copy();

        if (this.itemCallback != null)
        {
            this.itemCallback.accept(this.itemStack.copy());
        }
    }

    private void acceptBlock(BlockState state)
    {
        this.blockState = state;

        if (this.blockCallback != null)
        {
            this.blockCallback.accept(this.blockState);
        }
    }

    private void updateItemNbt()
    {
        if (this.editingItemNbt)
        {
            return;
        }

        this.itemNbt.setText(DataStorageUtils.toNbt(KeyframeFactories.ITEM_STACK.toData(this.itemStack)).getAsString());
    }

    private void fillBlockProperties(BlockState state)
    {
        this.blockProperties.removeAll();

        if (state.getProperties().isEmpty())
        {
            this.blockProperties.add(UI.label(IKey.constant("-")));
        }
        else
        {
            for (Property<?> property : state.getProperties())
            {
                final UIButton[] buttonRef = new UIButton[1];
                buttonRef[0] = new UIButton(this.propertyLabel(state, property), (b) -> this.openPropertyContextMenu(buttonRef[0], property));
                UIButton button = buttonRef[0];

                button.tooltip(IKey.constant(property.getName()));
                this.blockProperties.add(button);
            }
        }

        if (this.getRoot() != null)
        {
            this.getRoot().resize();
        }
    }

    private void openPropertyContextMenu(UIButton button, Property<?> property)
    {
        UISimpleContextMenu menu = new UISimpleContextMenu()
        {
            @Override
            public void setMouse(UIContext context)
            {
                int w = 100;

                for (ContextAction action : this.actions.getList())
                {
                    w = Math.max(action.getWidth(context.batcher.getFont()), w);
                }

                int x = button.area.ex() + 2;
                int y = button.area.y;

                this.set(x, y, w, 0)
                    .h(this.actions.scroll.scrollSize)
                    .maxH(context.menu.height - 10)
                    .bounds(context.menu.overlay, 5);
            }
        };

        for (Object value : property.getPossibleValues())
        {
            IKey key = IKey.constant(value.toString());

            menu.actions.add(new ContextAction(Icons.BLOCK, key, () ->
            {
                BlockState nextState = this.blockState.setValue((Property) property, (Comparable) value);

                this.acceptBlock(nextState);
                this.fillBlockProperties(nextState);
            }));
        }

        this.getContext().replaceContextMenu(menu);
    }

    private IKey propertyLabel(BlockState state, Property<?> property)
    {
        return IKey.constant(property.getName() + ": " + state.getValue(property));
    }

    private void pickFromInventory(ItemStack stack)
    {
        if (this.mode == PickerMode.ITEM)
        {
            String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();

            this.acceptItem(stack);
            this.selectId(id);
            this.list.list.setCurrentScroll(id);
        }
        else if (stack.getItem() instanceof BlockItem blockItem)
        {
            BlockState state = blockItem.getBlock().defaultBlockState();
            String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();

            this.acceptBlock(state);
            this.selectId(id);
            this.list.list.setCurrentScroll(id);
        }
    }
}
