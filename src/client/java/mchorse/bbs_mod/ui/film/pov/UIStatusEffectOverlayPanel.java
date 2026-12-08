package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.utils.NaturalOrderComparator;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.texture.Sprite;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Status effect picker displaying real Minecraft effect sprites, potion colors,
 * localized names, and Beneficial / Harmful / Neutral category filters.
 */
public final class UIStatusEffectOverlayPanel extends UIOverlayPanel
{
    private static final int TAB_BAR_HEIGHT = 22;
    private static final int ROW_HEIGHT = 24;

    private enum FilterTab
    {
        ALL(null, UIKeys.OVERLAYS_EFFECTS_CATEGORY_ALL),
        BENEFICIAL(StatusEffectCategory.BENEFICIAL, UIKeys.OVERLAYS_EFFECTS_CATEGORY_BENEFICIAL),
        HARMFUL(StatusEffectCategory.HARMFUL, UIKeys.OVERLAYS_EFFECTS_CATEGORY_HARMFUL),
        NEUTRAL(StatusEffectCategory.NEUTRAL, UIKeys.OVERLAYS_EFFECTS_CATEGORY_NEUTRAL);

        final StatusEffectCategory category;
        final IKey label;

        FilterTab(StatusEffectCategory category, IKey label)
        {
            this.category = category;
            this.label = label;
        }
    }

    private record EffectEntry(
        String id,
        String displayName,
        int color,
        StatusEffectCategory category,
        RegistryEntry<StatusEffect> registryEntry
    )
    {}

    private final List<EffectEntry> allEffects;
    private final Consumer<String> callback;
    private final UITabStrip tabs;
    private final UISearchList<EffectEntry> searchList;
    private final EffectList effectList;

    private FilterTab activeTab = FilterTab.ALL;

    public static void open(UIContext context, IKey title, Consumer<String> callback)
    {
        UIStatusEffectOverlayPanel panel = new UIStatusEffectOverlayPanel(title, callback);

        UIOverlay.addOverlay(context, panel, 360, 0.72F);
    }

    private UIStatusEffectOverlayPanel(IKey title, Consumer<String> callback)
    {
        super(title);

        this.callback = callback;
        this.allEffects = collectEffects();
        this.resizable(320, 220);

        this.tabs = this.buildTabStrip();
        this.tabs.relative(this.content).xy(6, 4).w(1F, -12).h(TAB_BAR_HEIGHT);

        this.effectList = new EffectList((list) ->
        {
            if (!list.isEmpty() && this.callback != null)
            {
                this.callback.accept(list.get(0).id());
                this.close();
            }
        });
        this.effectList.background();

        this.searchList = new UISearchList<>(this.effectList);
        this.searchList.label(UIKeys.GENERAL_SEARCH);
        this.searchList.relative(this.content).xy(6, TAB_BAR_HEIGHT + 8).w(1F, -12).h(1F, -(TAB_BAR_HEIGHT + 14));

        this.content.add(this.tabs, this.searchList);
        this.populateList();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.searchList.search);
    }

    private static List<EffectEntry> collectEffects()
    {
        List<EffectEntry> entries = new ArrayList<>();

        Registries.STATUS_EFFECT.streamEntries().forEach((entry) ->
        {
            StatusEffect effect = entry.value();
            String id = entry.registryKey().getValue().toString();
            String name = effect.getName().getString();
            int color = Colors.A100 | (effect.getColor() & 0xFFFFFF);

            entries.add(new EffectEntry(id, name, color, effect.getCategory(), entry));
        });

        entries.sort((a, b) -> NaturalOrderComparator.compare(true, a.displayName(), b.displayName()));

        return entries;
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.active(() -> this.activeTab.ordinal());
        strip.background(() -> 0xff10151e);
        strip.fixed();
        strip.row(0);

        for (FilterTab tab : FilterTab.values())
        {
            UIButton button = new UIButton(tab.label, (b) ->
            {
                this.activeTab = tab;
                this.populateList();
            })
            {
                @Override
                protected void renderSkin(UIContext context)
                {
                    boolean selected = UIStatusEffectOverlayPanel.this.activeTab == tab;
                    int color = selected || this.hover ? Colors.WHITE : 0xffaab3c2;

                    if (selected || this.hover)
                    {
                        this.area.render(context.batcher, selected
                            ? Colors.setA(BBSSettings.primaryColor.get(), 0.22F)
                            : Colors.A12);
                    }

                    context.batcher.box(this.area.ex() - 1, this.area.y + 4, this.area.ex(), this.area.ey() - 4, Colors.A12);

                    String text = context.batcher.getFont().limitToWidth(this.label.get(), Math.max(0, this.area.w - 8));
                    int textW = context.batcher.getFont().getWidth(text);

                    context.batcher.textShadow(text, this.area.mx() - textW / 2, this.area.my() - context.batcher.getFont().getHeight() / 2, color);
                }
            };

            button.wh(0, TAB_BAR_HEIGHT);
            strip.addTab(button);
        }

        return strip;
    }

    private void populateList()
    {
        List<EffectEntry> filtered = new ArrayList<>();

        for (EffectEntry entry : this.allEffects)
        {
            if (this.activeTab.category == null || this.activeTab.category == entry.category())
            {
                filtered.add(entry);
            }
        }

        this.effectList.clear();
        this.effectList.add(filtered);

        String query = this.searchList.search.getText();

        this.effectList.filter("");

        if (!query.isEmpty())
        {
            this.searchList.filter(query, false);
        }
    }

    private static final class EffectList extends UIList<EffectEntry>
    {
        private EffectList(Consumer<List<EffectEntry>> callback)
        {
            super(callback);

            this.scroll.scrollItemSize = ROW_HEIGHT;
            this.scroll.scrollSpeed *= 2;
        }

        @Override
        protected String elementToString(UIContext context, int i, EffectEntry element)
        {
            return element == null ? "" : element.displayName() + " " + element.id();
        }

        @Override
        protected void renderElementPart(UIContext context, EffectEntry element, int i, int x, int y, boolean hover, boolean selected)
        {
            if (element == null)
            {
                return;
            }

            context.batcher.box(x + 2, y + 3, x + 5, y + ROW_HEIGHT - 3, element.color());

            MinecraftClient client = MinecraftClient.getInstance();
            Sprite sprite = client.getStatusEffectSpriteManager().getSprite(element.registryEntry());

            if (sprite != null)
            {
                context.batcher.getContext().drawSpriteStretched(RenderLayer::getGuiTextured, sprite, x + 9, y + 3, 18, 18);
            }

            FontRenderer font = context.batcher.getFont();
            int textX = x + 32;
            int idW = font.getWidth(element.id());
            int availW = Math.max(0, this.area.w - 40);
            int nameMaxW = Math.max(40, availW - Math.min(idW + 10, availW / 2));
            String name = font.limitToWidth(element.displayName(), nameMaxW);
            int textY = y + (ROW_HEIGHT - font.getHeight()) / 2;

            context.batcher.textShadow(name, textX, textY, hover ? Colors.HIGHLIGHT : Colors.WHITE);

            int remainingW = availW - font.getWidth(name) - 10;

            if (remainingW > 30)
            {
                String idTrimmed = font.limitToWidth(element.id(), remainingW);

                context.batcher.text(idTrimmed, x + this.area.w - font.getWidth(idTrimmed) - 10, textY, Colors.LIGHTEST_GRAY);
            }
        }
    }
}
