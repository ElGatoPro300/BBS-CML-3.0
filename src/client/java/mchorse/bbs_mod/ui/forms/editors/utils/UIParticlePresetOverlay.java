package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.forms.particles.ParticlePresetCatalog;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.particles.preset.ParticlePreset;
import mchorse.bbs_mod.particles.preset.ParticlePresetEntries;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.context.UISimpleContextMenu;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * The menu of the particle presets, built like the one that picks a particle (a list with the picture of each particle, a search, and an
 * animated preview with the details of what is picked on the right). The picture of a preset is the one of the particle of its first
 * emitter. Picking a row shows it; the button applies it, so a click does not change values by mistake.
 */
public final class UIParticlePresetOverlay extends UIOverlayPanel
{
    private static final int PADDING = 6;
    private static final int GAP = 6;
    private static final int CONTROL_HEIGHT = 20;
    private static final int HEADER_CARD_HEIGHT = 36;
    private static final int DETAIL_LINES = 6;
    private static final int PROBLEMS_LISTED = 5;

    private final Consumer<ParticlePresetCatalog.Entry> callback;
    private final List<ParticlePresetCatalog.Entry> entries;
    private final Map<String, ParticlePresetCatalog.Entry> byId = new LinkedHashMap<>();
    private final PresetList rows;
    private final UISearchList<String> list;
    private final UIButton categoryButton;
    private final UILabel emptyLabel;
    private final UILabel problemsLabel;
    private final UILabel titleLabel;
    private final UILabel idLabel;
    private final UIVanillaParticlePreview preview;
    private final List<UILabel> detailLines = new ArrayList<>();
    private final UIButton apply;

    /** The category that is shown, or {@code null} for all of them. */
    private String category;
    private String selectedId = "";

    /** Opens the menu; {@code callback} gets the preset that is applied. */
    public static void open(UIContext context, Consumer<ParticlePresetCatalog.Entry> callback)
    {
        UIOverlay.addOverlay(context, new UIParticlePresetOverlay(ParticlePresetCatalog.load(), callback), 500, 320);
    }

    private UIParticlePresetOverlay(ParticlePresetCatalog.Catalog catalog, Consumer<ParticlePresetCatalog.Entry> callback)
    {
        super(UIKeys.GENERAL_PRESETS);

        this.resizable(460, 290);

        this.callback = callback;
        this.entries = catalog.entries();

        for (ParticlePresetCatalog.Entry entry : this.entries)
        {
            this.byId.put(entry.id(), entry);
        }

        int bodyTop = 8;
        UIElement leftPane = new UIElement();
        UIElement rightPane = new UIElement();

        leftPane.relative(this.content).xy(PADDING, bodyTop).w(0.49F, -PADDING - GAP / 2).h(1F, -(bodyTop + PADDING));
        rightPane.relative(this.content).x(0.49F, GAP / 2).y(bodyTop).w(0.51F, -PADDING - GAP / 2).h(1F, -(bodyTop + PADDING));

        this.categoryButton = new UIButton(IKey.EMPTY, (b) -> this.openCategoryMenu());
        this.categoryButton.relative(leftPane).xy(0, 0).w(1F).h(CONTROL_HEIGHT);

        this.rows = new PresetList(this::picked);
        this.rows.background();

        for (ParticlePresetCatalog.Entry entry : this.entries)
        {
            this.rows.icons.put(entry.id(), new VanillaParticleIcon(settingsOf(entry.preset().emitters().get(0))));
            this.rows.entries.put(entry.id(), entry);
        }

        this.list = new UISearchList<>(this.rows);
        this.list.label(UIKeys.GENERAL_SEARCH);
        this.list.relative(leftPane).xy(0, CONTROL_HEIGHT + 4).w(1F).h(1F, -(CONTROL_HEIGHT + 4 + (catalog.problems().isEmpty() ? 0 : 16)));

        this.emptyLabel = UI.label(UIKeys.PARTICLE_PRESETS_EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.emptyLabel.relative(this.list.list).xy(6, 0).w(1F, -12).h(1F);

        this.problemsLabel = UI.label(catalog.problems().isEmpty() ? IKey.EMPTY : UIKeys.PARTICLE_PRESETS_PROBLEMS.format(catalog.problems().size())).color(Colors.RED);
        this.problemsLabel.relative(leftPane).x(0).y(1F, -14).w(1F).h(12);

        if (!catalog.problems().isEmpty())
        {
            this.problemsLabel.tooltip(IKey.constant(String.join("\n", catalog.problems().subList(0, Math.min(PROBLEMS_LISTED, catalog.problems().size())))));
        }

        leftPane.add(this.categoryButton, this.list, this.emptyLabel, this.problemsLabel);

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

        headerCard.relative(rightPane).xy(0, 0).w(1F).h(HEADER_CARD_HEIGHT);

        this.titleLabel = UI.label(IKey.EMPTY).color(Colors.WHITE);
        this.titleLabel.relative(headerCard).xy(8, 6).w(1F, -16).h(12);
        this.idLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);
        this.idLabel.relative(headerCard).xy(8, 19).w(1F, -16).h(12);
        headerCard.add(this.titleLabel, this.idLabel);

        int detailsH = DETAIL_LINES * 12 + 4;
        int applyH = CONTROL_HEIGHT;

        this.preview = new UIVanillaParticlePreview();
        this.preview.relative(rightPane).xy(0, HEADER_CARD_HEIGHT + 6).w(1F).h(1F, -(HEADER_CARD_HEIGHT + detailsH + applyH + 18));

        UIElement details = UI.column(0);

        details.relative(rightPane).x(0).y(1F, -(detailsH + applyH + 6)).w(1F).h(detailsH);

        for (int i = 0; i < DETAIL_LINES; i++)
        {
            UILabel line = UI.label(IKey.EMPTY).color(Colors.LIGHTEST_GRAY);

            line.h(12);
            this.detailLines.add(line);
            details.add(line);
        }

        this.apply = new UIButton(UIKeys.GENERAL_OK, (b) -> this.apply());
        this.apply.relative(rightPane).x(0).y(1F, -applyH).w(1F).h(applyH);

        rightPane.add(headerCard, this.preview, details, this.apply);
        this.content.add(leftPane, rightPane);

        this.updateCategoryLabel();
        this.rebuildList();
        this.updateDetails();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.list.search);
    }

    /** The particle of an emitter as the settings the particle picture and preview read. */
    private static ParticleSettings settingsOf(ParticlePreset.Emitter emitter)
    {
        ParticleSettings settings = new ParticleSettings();
        settings.particle = ResourceLocation.tryParse(ParticlePresetEntries.particleId(emitter.particle()));
        settings.arguments = emitter.arguments();

        return settings;
    }

    /** The name a preset is shown with: the one it says, else the translation it names, else the end of its id. */
    static String displayName(ParticlePresetCatalog.Entry entry)
    {
        ParticlePreset preset = entry.preset();

        if (!preset.name().isBlank())
        {
            return preset.name();
        }

        if (!preset.translation().isBlank())
        {
            String translated = L10n.lang(preset.translation()).get();

            if (!translated.equals(preset.translation()))
            {
                return translated;
            }
        }

        return entry.id().substring(entry.id().lastIndexOf('/') + 1);
    }

    /** The name of a category: the one the language gives it (the categories of the presets that ship with the mod), else as it is written. */
    static String categoryName(String category)
    {
        if (category.isEmpty())
        {
            return UIKeys.PARTICLE_PRESETS_OTHER.get();
        }

        String key = "bbs.ui.particle_presets.categories." + category;
        String translated = L10n.lang(key).get();

        return translated.equals(key) ? category : translated;
    }

    private static String categoryOf(ParticlePresetCatalog.Entry entry)
    {
        return entry.preset().category().isBlank() ? "" : entry.preset().category();
    }

    private void openCategoryMenu()
    {
        UISimpleContextMenu menu = new UISimpleContextMenu();
        Map<String, Integer> counts = new LinkedHashMap<>();

        for (ParticlePresetCatalog.Entry entry : this.entries)
        {
            counts.merge(categoryOf(entry), 1, Integer::sum);
        }

        menu.actions.add(new ContextAction(Icons.GLOBE, UIKeys.PARTICLE_PRESETS_CATEGORY_ALL, () -> this.setCategory(null)));

        for (Map.Entry<String, Integer> count : new TreeMap<>(counts).entrySet())
        {
            String name = count.getKey();
            IKey label = IKey.constant(categoryName(name) + " (" + count.getValue() + ")");

            menu.actions.add(new ContextAction(Icons.FOLDER, label, () -> this.setCategory(name)));
        }

        this.getContext().replaceContextMenu(menu);
    }

    private void setCategory(String category)
    {
        this.category = category;
        this.updateCategoryLabel();
        this.rebuildList();
    }

    private void updateCategoryLabel()
    {
        String current = this.category == null ? UIKeys.PARTICLE_PRESETS_CATEGORY_ALL.get() : categoryName(this.category);

        this.categoryButton.label = UIKeys.PARTICLE_PRESETS_CATEGORY.format(current);
    }

    private void rebuildList()
    {
        List<String> shown = new ArrayList<>();

        for (ParticlePresetCatalog.Entry entry : this.entries)
        {
            if (this.category == null || this.category.equals(categoryOf(entry)))
            {
                shown.add(entry.id());
            }
        }

        this.list.list.clear();
        this.list.list.add(shown);
        this.list.filter(this.list.search.getText(), true);
        this.emptyLabel.setVisible(shown.isEmpty());
    }

    private void picked(List<String> values)
    {
        if (values != null && !values.isEmpty())
        {
            this.selectedId = values.get(0);
            this.updateDetails();
        }
    }

    private void updateDetails()
    {
        ParticlePresetCatalog.Entry entry = this.byId.get(this.selectedId);

        this.apply.setEnabled(entry != null);

        for (UILabel line : this.detailLines)
        {
            line.label = IKey.EMPTY;
        }

        if (entry == null)
        {
            this.titleLabel.label = UIKeys.GENERAL_PRESETS;
            this.idLabel.label = IKey.EMPTY;
            this.preview.setParticle(null, "");

            return;
        }

        List<ParticlePreset.Emitter> emitters = entry.preset().emitters();
        ParticleSettings first = settingsOf(emitters.get(0));

        this.titleLabel.label = IKey.constant(displayName(entry));
        this.idLabel.label = IKey.constant(entry.id());
        this.preview.setParticle(first.particle, first.arguments);

        for (int i = 0; i < Math.min(DETAIL_LINES, emitters.size()); i++)
        {
            ParticlePreset.Emitter emitter = emitters.get(i);
            boolean more = i == DETAIL_LINES - 1 && emitters.size() > DETAIL_LINES;

            this.detailLines.get(i).label = more
                ? UIKeys.FORMS_EDITORS_PARTICLE_STREAM_MORE_KINDS.format(emitters.size() - i)
                : IKey.constant(emitter.particle() + " ×" + emitter.count());
        }
    }

    private void apply()
    {
        ParticlePresetCatalog.Entry entry = this.byId.get(this.selectedId);

        if (entry != null)
        {
            this.close();
            this.callback.accept(entry);
        }
    }

    /** The list of the presets: the picture of the particle, the name, and the category with how many emitters the preset has. */
    private static final class PresetList extends UIStringList
    {
        private final Map<String, VanillaParticleIcon> icons = new HashMap<>();
        private final Map<String, ParticlePresetCatalog.Entry> entries = new HashMap<>();

        private PresetList(Consumer<List<String>> callback)
        {
            super(callback);

            this.scroll.scrollItemSize = 30;
        }

        /** What the search looks at: the name, the id and the category. */
        @Override
        protected String elementToString(UIContext context, int i, String element)
        {
            ParticlePresetCatalog.Entry entry = this.entries.get(element);

            return entry == null ? element : (displayName(entry) + " " + element + " " + categoryName(categoryOf(entry))).toLowerCase(Locale.ROOT);
        }

        @Override
        protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
        {
            ParticlePresetCatalog.Entry entry = this.entries.get(element);
            FontRenderer font = context.batcher.getFont();
            int iconX = x + 4;
            int iconY = y + (this.scroll.scrollItemSize - 20) / 2;

            context.batcher.box(iconX, iconY, iconX + 20, iconY + 20, Colors.A25);

            VanillaParticleIcon icon = this.icons.get(element);

            if (icon != null)
            {
                icon.draw(context, iconX + 1, iconY + 1, 18, 18, Colors.WHITE);
            }

            if (entry == null)
            {
                return;
            }

            int textX = iconX + 24;
            int maxW = Math.max(20, this.area.w - (textX - this.area.x) - 8);
            String category = categoryName(categoryOf(entry));
            String sub = category + " · " + UIKeys.PARTICLE_PRESETS_EMITTERS.format(entry.preset().emitters().size()).get() + (entry.user() ? " · " + UIKeys.PARTICLE_PRESETS_YOURS.get() : "");

            context.batcher.textShadow(font.limitToWidth(displayName(entry), maxW), textX, y + 4, hover || selected ? Colors.HIGHLIGHT : Colors.WHITE);
            context.batcher.textShadow(font.limitToWidth(sub, maxW), textX, y + 16, Colors.LIGHTEST_GRAY);
        }
    }
}
