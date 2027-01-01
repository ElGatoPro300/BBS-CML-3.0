package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.audio.SoundCatalog;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UISearchList;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.NaturalOrderComparator;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Overlay picker for registered Minecraft / mod {@link SoundEvent} IDs with category filtering
 * and instant in-game sound playback preview.
 */
public final class UISoundEventOverlayPanel extends UIOverlayPanel
{
    private static final int CONTROL_HEIGHT = 20;
    private static final int PLAY_SLOT_WIDTH = 22;

    private record EventEntry(String id, String displayName, String category, ResourceLocation identifier)
    {}

    private final List<EventEntry> allEvents;
    private final Map<String, Integer> categoryCounts;
    private final Consumer<String> callback;
    private final float previewPitch;

    private final UIButton categoryButton;
    private final UISearchList<EventEntry> searchList;
    private final SoundEventList eventList;

    private String selectedCategory = SoundCatalog.CATEGORY_ALL;
    private String selectedId = "";
    private SoundInstance activePreview;

    public static void open(UIContext context, String currentId, float pitch, Consumer<String> callback)
    {
        UISoundEventOverlayPanel panel = new UISoundEventOverlayPanel(currentId, pitch, callback);

        UIOverlay.addOverlay(context, panel, 380, 0.72F);
    }

    public static void playSoundEvent(String id, float pitch, float volume)
    {
        ResourceLocation identifier = ResourceLocation.tryParse(id == null ? "" : id.trim());

        if (identifier == null)
        {
            return;
        }

        SoundEvent event = GameRegistries.value(BuiltInRegistries.SOUND_EVENT, identifier);

        if (event == null)
        {
            event = SoundEvent.createVariableRangeEvent(identifier);
        }

        Minecraft mc = Minecraft.getInstance();

        if (mc != null && mc.getSoundManager() != null)
        {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(event, Math.max(0.1F, pitch), Math.max(0.05F, volume)));
        }
    }

    private UISoundEventOverlayPanel(String currentId, float previewPitch, Consumer<String> callback)
    {
        super(UIKeys.OVERLAYS_SOUND_EVENTS_PICK);

        this.callback = callback;
        this.previewPitch = previewPitch <= 0F ? 1F : previewPitch;
        this.selectedId = currentId == null ? "" : currentId.trim();
        this.allEvents = collectSoundEvents();
        this.categoryCounts = countCategories(this.allEvents);
        this.resizable(320, 240);

        this.categoryButton = new UIButton(IKey.EMPTY, (b) -> this.openCategoryMenu());
        this.categoryButton.relative(this.content).xy(6, 6).w(1F, -12).h(CONTROL_HEIGHT);

        this.eventList = new SoundEventList(this::onSelectEntry, this::playPreview);
        this.eventList.background();

        this.searchList = new UISearchList<>(this.eventList);
        this.searchList.label(UIKeys.GENERAL_SEARCH);
        this.searchList.relative(this.content).xy(6, CONTROL_HEIGHT + 10).w(1F, -12).h(1F, -(CONTROL_HEIGHT + 16));

        this.content.add(this.categoryButton, this.searchList);

        this.updateCategoryLabel();
        this.populateList();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.searchList.search);
    }

    @Override
    public void onClose()
    {
        super.onClose();

        this.stopPreview();
    }

    private static List<EventEntry> collectSoundEvents()
    {
        List<EventEntry> entries = new ArrayList<>();

        for (ResourceLocation id : BuiltInRegistries.SOUND_EVENT.keySet())
        {
            String ns = id.getNamespace();
            String path = id.getPath();
            String category = SoundCatalog.extractCategory(ns, path, "");
            String display = SoundCatalog.MINECRAFT_NAMESPACE.equals(ns) ? path : id.toString();

            entries.add(new EventEntry(id.toString(), display, category, id));
        }

        entries.sort((a, b) -> NaturalOrderComparator.compare(true, a.displayName(), b.displayName()));

        return entries;
    }

    private static Map<String, Integer> countCategories(List<EventEntry> entries)
    {
        Map<String, Integer> unsorted = new LinkedHashMap<>();

        for (EventEntry entry : entries)
        {
            unsorted.put(entry.category(), unsorted.getOrDefault(entry.category(), 0) + 1);
        }

        List<String> keys = new ArrayList<>(unsorted.keySet());

        keys.sort((a, b) ->
        {
            boolean aBuiltIn = SoundCatalog.isBuiltInCategory(a);
            boolean bBuiltIn = SoundCatalog.isBuiltInCategory(b);

            if (aBuiltIn != bBuiltIn)
            {
                return aBuiltIn ? -1 : 1;
            }

            return NaturalOrderComparator.compare(true, a, b);
        });

        Map<String, Integer> sorted = new LinkedHashMap<>();

        for (String key : keys)
        {
            sorted.put(key, unsorted.get(key));
        }

        return sorted;
    }

    private void populateList()
    {
        List<EventEntry> filtered = new ArrayList<>();

        for (EventEntry entry : this.allEvents)
        {
            if (this.selectedCategory.isEmpty() || this.selectedCategory.equals(entry.category()))
            {
                filtered.add(entry);
            }
        }

        this.eventList.clear();
        this.eventList.add(filtered);

        String query = this.searchList.search.getText();

        this.eventList.filter("");

        if (!query.isEmpty())
        {
            this.searchList.filter(query, false);
        }

        this.eventList.selectById(this.selectedId);
    }

    private void updateCategoryLabel()
    {
        String current = this.selectedCategory.isEmpty()
            ? UIKeys.OVERLAYS_SOUNDS_CATEGORY_ALL.get()
            : this.getCategoryDisplayName(this.selectedCategory);

        this.categoryButton.label = UIKeys.OVERLAYS_SOUNDS_CATEGORY_LABEL.format(current);
    }

    private String getCategoryDisplayName(String category)
    {
        if (SoundCatalog.CATEGORY_AMBIENT.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_AMBIENT.get();
        if (SoundCatalog.CATEGORY_BLOCK.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_BLOCK.get();
        if (SoundCatalog.CATEGORY_ENTITY.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_ENTITY.get();
        if (SoundCatalog.CATEGORY_ITEM.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_ITEM.get();
        if (SoundCatalog.CATEGORY_MUSIC.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_MUSIC.get();
        if (SoundCatalog.CATEGORY_RECORD.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_RECORD.get();
        if (SoundCatalog.CATEGORY_UI.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_UI.get();
        if (SoundCatalog.CATEGORY_WEATHER.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_WEATHER.get();
        if (SoundCatalog.CATEGORY_OTHER.equals(category)) return UIKeys.OVERLAYS_SOUNDS_CATEGORY_OTHER.get();

        return category;
    }

    private void openCategoryMenu()
    {
        this.getContext().replaceContextMenu((menu) ->
        {
            IKey allLabel = UIKeys.OVERLAYS_SOUNDS_CATEGORY_COUNT.format(
                UIKeys.OVERLAYS_SOUNDS_CATEGORY_ALL.get(),
                this.allEvents.size()
            );

            menu.action(Icons.FILTER, allLabel, this.selectedCategory.isEmpty(), () -> this.selectCategory(SoundCatalog.CATEGORY_ALL));

            for (Map.Entry<String, Integer> entry : this.categoryCounts.entrySet())
            {
                String cat = entry.getKey();
                IKey label = UIKeys.OVERLAYS_SOUNDS_CATEGORY_COUNT.format(
                    this.getCategoryDisplayName(cat),
                    entry.getValue()
                );

                menu.action(
                    SoundCatalog.isBuiltInCategory(cat) ? Icons.SOUND : Icons.FOLDER,
                    label,
                    cat.equals(this.selectedCategory),
                    () -> this.selectCategory(cat)
                );
            }
        });
    }

    private void selectCategory(String category)
    {
        this.selectedCategory = category == null ? SoundCatalog.CATEGORY_ALL : category;
        this.updateCategoryLabel();
        this.populateList();
    }

    private void onSelectEntry(List<EventEntry> list)
    {
        if (list.isEmpty())
        {
            return;
        }

        EventEntry entry = list.get(0);

        this.selectedId = entry.id();
        this.playPreview(entry);

        if (this.callback != null)
        {
            this.callback.accept(entry.id());
        }
    }

    private void playPreview(EventEntry entry)
    {
        if (entry == null)
        {
            return;
        }

        this.stopPreview();

        Minecraft mc = Minecraft.getInstance();

        if (mc == null || mc.getSoundManager() == null)
        {
            return;
        }

        SoundEvent event = GameRegistries.value(BuiltInRegistries.SOUND_EVENT, entry.identifier());

        if (event != null)
        {
            this.activePreview = SimpleSoundInstance.forUI(event, this.previewPitch, 1F);
            mc.getSoundManager().play(this.activePreview);
        }
    }

    private void stopPreview()
    {
        if (this.activePreview != null)
        {
            Minecraft mc = Minecraft.getInstance();

            if (mc != null && mc.getSoundManager() != null)
            {
                mc.getSoundManager().stop(this.activePreview);
            }

            this.activePreview = null;
        }
    }

    private static final class SoundEventList extends UIList<EventEntry>
    {
        private final Consumer<EventEntry> onPlay;

        private SoundEventList(Consumer<List<EventEntry>> callback, Consumer<EventEntry> onPlay)
        {
            super(callback);

            this.onPlay = onPlay;
            this.scroll.scrollItemSize = UIStringList.DEFAULT_HEIGHT;
            this.scroll.scrollSpeed *= 2;
        }

        private void selectById(String id)
        {
            if (id == null || id.isEmpty())
            {
                this.deselect();

                return;
            }

            for (int i = 0; i < this.list.size(); i++)
            {
                if (id.equals(this.list.get(i).id()))
                {
                    this.setIndex(i);
                    this.scroll.scrollIntoView(i * this.scroll.scrollItemSize, this.scroll.scrollItemSize);

                    return;
                }
            }

            this.deselect();
        }

        @Override
        protected String elementToString(UIContext context, int i, EventEntry element)
        {
            return element == null ? "" : element.id();
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0 && this.isInsidePlayZone(context.mouseX))
            {
                EventEntry clicked = this.getElementAt(this.scroll.getIndex(context.mouseX, context.mouseY));

                if (clicked != null && this.onPlay != null)
                {
                    this.onPlay.accept(clicked);

                    return true;
                }
            }

            return super.subMouseClicked(context);
        }

        @Override
        protected void renderElementPart(UIContext context, EventEntry element, int i, int x, int y, boolean hover, boolean selected)
        {
            if (element == null)
            {
                return;
            }

            int maxW = Math.max(0, this.area.w - PLAY_SLOT_WIDTH - 10);
            String trimmed = context.batcher.getFont().limitToWidth(element.displayName(), maxW);
            int textY = y + (this.scroll.scrollItemSize - context.batcher.getFont().getHeight()) / 2;

            context.batcher.textShadow(trimmed, x + 6, textY, hover ? Colors.HIGHLIGHT : Colors.WHITE);

            if (hover || selected)
            {
                int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
                int iconX = x + this.area.w - scrollbar - PLAY_SLOT_WIDTH / 2;
                int iconY = y + this.scroll.scrollItemSize / 2;
                boolean iconHover = hover && this.isInsidePlayZone(context.mouseX);

                context.batcher.icon(Icons.PLAY, iconHover ? Colors.WHITE : 0x88aab3c2, iconX, iconY, 0.5F, 0.5F);
            }
        }

        private boolean isInsidePlayZone(int mouseX)
        {
            int scrollbar = this.scroll.scrollSize > this.area.h ? 8 : 0;
            int right = this.area.ex() - scrollbar;

            return mouseX >= right - PLAY_SLOT_WIDTH && mouseX < right;
        }
    }
}
