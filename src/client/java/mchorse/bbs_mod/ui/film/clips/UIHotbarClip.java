package mchorse.bbs_mod.ui.film.clips;

import mchorse.bbs_mod.camera.clips.hud.HotbarClip;
import mchorse.bbs_mod.camera.clips.hud.HotbarLayout;
import mchorse.bbs_mod.camera.clips.hud.HotbarProperty;
import mchorse.bbs_mod.client.hud.HotbarClientItems;
import mchorse.bbs_mod.client.hud.HotbarReplaySource;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.UISubtitleRenderer;
import mchorse.bbs_mod.ui.film.clips.widgets.OverlayPropertyBinding;
import mchorse.bbs_mod.ui.film.clips.widgets.UIOverlayTransform;
import mchorse.bbs_mod.ui.film.utils.keyframes.UIFilmKeyframes;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIInventorySlots;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.LinkedHashMap;
import java.util.Map;

/** HUD editor orchestrator. Persistent values, animation and replay sampling stay outside the widgets. */
public final class UIHotbarClip extends UIClip<HotbarClip>
{
    public UIKeyframeEditor keyframes;
    public UIOverlayTransform transform;
    private UIToggle source;
    private UIToggle animateLayout;
    private UIToggle animateContent;
    private UIButton replay;
    private Map<HotbarProperty<?>, UIElement> fields;
    private Map<KeyframeChannel<Double>, UITrackpad> layoutFields;
    private Map<String, UISection> sections;
    private Map<ValueBoolean, UIToggle> toggles;

    public UIHotbarClip(HotbarClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        this.fields = new LinkedHashMap<>();
        this.layoutFields = new LinkedHashMap<>();
        this.sections = new LinkedHashMap<>();
        this.toggles = new LinkedHashMap<>();
        this.source = new UIToggle(UIKeys.HOTBAR.get("replay_source"), button ->
        {
            this.editor.editMultiple(this.clip.source, button.getValue() ? 1 : 0);
            this.fillData();
        });
        this.replay = new UIButton(UIKeys.HOTBAR.get("choose_replay"), button -> this.chooseReplay());
        this.sections.put("source", new UISection(UIKeys.HOTBAR.get("source"), this.source, this.replay,
            this.toggle(this.clip.overrideItems, "override_items"), this.toggle(this.clip.overrideStats, "override_stats")));
        this.animateLayout = this.toggle(this.clip.layout.useKeyframes, "animate_layout");
        this.animateContent = this.toggle(this.clip.animateContent, "animate_content");
        this.keyframes = new UIKeyframeEditor(consumer -> new UIFilmKeyframes(this.editor, consumer));
        this.keyframes.setUndoId("hotbar_keyframes");
        this.keyframes.view.duration(() -> this.clip.duration.get());
        UIButton edit = new UIButton(UIKeys.CAMERA_PANELS_EDIT_KEYFRAMES, button -> this.editor.embedView(this.keyframes));
        this.sections.put("animation", new UISection(UIKeys.CAMERA_PANELS_KEYFRAMES, this.animateLayout, this.animateContent, this.toggle(this.clip.vanillaAnimations, "vanilla_animations"), edit));
        for (KeyframeChannel<Double> channel : this.clip.layout.channels())
        {
            UITrackpad field = new UITrackpad(value -> this.writeLayout(channel, channel == this.clip.layout.opacity ? value / 100D : value));
            if (channel == this.clip.layout.opacity)
            {
                field.limit(0D, 100D);
            }
            if (channel == this.clip.layout.width || channel == this.clip.layout.height)
            {
                field.limit(0.01D, 10000D);
            }
            this.layoutFields.put(channel, field);
            field.tooltip(UIKeys.HOTBAR.get(channel.getId() + "_tooltip"));

        }
        this.transform = new UIOverlayTransform(this.layoutFields.get(this.clip.layout.x), this.layoutFields.get(this.clip.layout.y),
            this.layoutFields.get(this.clip.layout.width), this.layoutFields.get(this.clip.layout.height),
            this.layoutFields.get(this.clip.layout.rotationX), this.layoutFields.get(this.clip.layout.rotationY), this.layoutFields.get(this.clip.layout.rotation),
            this.layoutFields.get(this.clip.layout.anchorX), this.layoutFields.get(this.clip.layout.anchorY),
            this.layoutFields.get(this.clip.layout.windowX), this.layoutFields.get(this.clip.layout.windowY),
            this.toggle(this.clip.layout.uniformSize, "uniform_size"), new UIButton(UIKeys.HOTBAR.get("native_size"), button -> this.nativeSize()));
        this.sections.put("layout", this.transform);
        this.sections.put("opacity", new UISection(UIKeys.CAMERA_PANELS_IMAGE_OPACITY, this.layoutFields.get(this.clip.layout.opacity)));
        UIInventorySlots slots = new UIInventorySlots();
        for (HotbarProperty<?> property : this.clip.content.properties())
        {
            this.sections.computeIfAbsent(property.category, category -> new UISection(UIKeys.HOTBAR.get(category)));
            UIElement field = this.createField(property);
            this.fields.put(property, field);
            field.tooltip(UIKeys.HOTBAR.get(property.getId().equals("heart_type") || property.getId().startsWith("show_")
                || property.category.equals("mount") ? property.getId() + "_tooltip" : property.getId()));
            if (field instanceof UIItemStack)
            {
                slots.add(field);
            }
            else if (field instanceof UIToggle toggle)
            {
                toggle.label = UIKeys.HOTBAR.get(property.getId());
                this.sections.get(property.category).addFields(field);
            }
            else
            {
                this.sections.get(property.category).addFields(UI.label(UIKeys.HOTBAR.get(property.getId())), field);
            }
        }
        this.sections.get("items").addFields(slots);
    }

    private UIToggle toggle(ValueBoolean property, String key)
    {
        UIToggle toggle = new UIToggle(UIKeys.HOTBAR.get(key), button ->
        {
            if (property == this.clip.layout.useKeyframes)
            {
                OverlayPropertyBinding.animate(this.editor, property, button.getValue());
            }
            else
            {
                this.editor.editMultiple(property, value -> value.set(button.getValue()));
            }
            this.fillData();
        });
        this.toggles.put(property, toggle);
        return toggle;
    }

    private void chooseReplay()
    {
        this.getContext().replaceContextMenu(menu ->
        {
            if (this.editor.getFilm() != null)
            {
                for (Replay entry : this.editor.getFilm().replays.getList())
                {
                    menu.action(Icons.PLAYER, IKey.constant(entry.getName()), () ->
                    {
                        this.editor.editMultiple(this.clip.replayId, value -> value.set(entry.getId()));
                        this.fillData();
                    });
                }
            }
        });
    }

    @SuppressWarnings("unchecked")
    private UIElement createField(HotbarProperty<?> property)
    {
        if (property.value.get() instanceof Double)
        {
            UITrackpad field = new UITrackpad(value -> this.write((HotbarProperty<Double>) property, value));
            field.limit(0D, property.maximum, property.integer);
            return field;
        }
        if (property.value.get() instanceof Boolean)
        {
            return new UIToggle(UIKeys.CAMERA_PANELS_ENABLED, button -> this.write((HotbarProperty<Boolean>) property, button.getValue()));
        }
        return new UIItemStack(stack -> this.write((HotbarProperty<String>) property, HotbarClientItems.encode(stack))).inventorySlot();
    }

    private <T> void write(HotbarProperty<T> property, T value)
    {
        if (this.clip.animateContent.get())
        {
            this.editor.editMultiple(property.track, track ->
            {
                if (track.isEmpty() && this.localTick() > 0F)
                {
                    track.insert(0F, property.value.get());
                }
                track.insert(this.localTick(), value);
            });
        }
        else
        {
            this.editor.editMultiple(property.value, uniform -> uniform.set(value));
        }
        this.fillData();
    }

    private float localTick()
    {
        return this.editor.getCursor() - this.clip.tick.get();
    }

    private void writeLayout(KeyframeChannel<Double> channel, double value)
    {
        double previous = this.clip.layout.value(channel, this.localTick());
        this.writeLayoutValue(channel, value);
        if (this.clip.layout.uniformSize.get() && previous > 0D)
        {
            if (channel == this.clip.layout.width)
            {
                this.writeLayoutValue(this.clip.layout.height, this.clip.layout.value(this.clip.layout.height, this.localTick()) * value / previous);
            }
            else if (channel == this.clip.layout.height)
            {
                this.writeLayoutValue(this.clip.layout.width, this.clip.layout.value(this.clip.layout.width, this.localTick()) * value / previous);
            }
        }
        this.fillData();
    }

    private void writeLayoutValue(KeyframeChannel<Double> channel, double value)
    {
        OverlayPropertyBinding.writeDouble(this.editor, channel,
            (ValueDouble) this.clip.layout.uniform.get(channel.getId()), value);
    }

    private void nativeSize()
    {
        this.writeLayoutValue(this.clip.layout.width, HotbarLayout.WIDTH * 100D / Math.max(1, UISubtitleRenderer.getCanvasWidth()));
        this.writeLayoutValue(this.clip.layout.height, HotbarLayout.HEIGHT * 100D / Math.max(1, UISubtitleRenderer.getCanvasHeight()));
        this.editor.markLastUndoNoMerging();
        this.fillData();
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        for (UISection section : this.sections.values())
        {
            this.panels.add(section);
        }
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.source.setValue(this.clip.source.get() == 1);
        this.replay.setEnabled(this.clip.source.get() == 1);
        Replay selected = this.editor.getFilm() == null ? null : this.editor.getFilm().replays.getList().stream()
            .filter(entry -> entry.getId().equals(this.clip.replayId.get())).findFirst().orElse(null);
        this.replay.label = selected == null ? UIKeys.HOTBAR.get("choose_replay") : IKey.constant(selected.getName());
        this.toggles.forEach((value, toggle) -> toggle.setValue(value.get()));
        this.layoutFields.forEach((channel, field) -> field.setValue(this.clip.layout.value(channel, this.localTick())
            * (channel == this.clip.layout.opacity ? 100D : 1D)));
        MapType sampled = HotbarReplaySource.resolve(
            new HotbarClip.Frame(this.clip, this.localTick(), this.editor.getCursor(), 0), this.editor.getFilm());
        for (Map.Entry<HotbarProperty<?>, UIElement> entry : this.fields.entrySet())
        {
            HotbarProperty<?> property = entry.getKey();
            Object value = property.value.get() instanceof Double ? sampled.getDouble(property.getId())
                : property.value.get() instanceof Boolean ? sampled.getBool(property.getId()) : sampled.getString(property.getId());
            boolean override = property.category.equals("items") ? this.clip.overrideItems.get() : this.clip.overrideStats.get();
            entry.getValue().setEnabled(this.clip.source.get() != 1 || override || this.clip.animateContent.get() || property.category.equals("visibility"));
            if (entry.getValue() instanceof UITrackpad number)
            {
                number.setValue((Double) value);
            }
            else if (entry.getValue() instanceof UIToggle toggle)
            {
                toggle.setValue((Boolean) value);
            }
            else if (entry.getValue() instanceof UIItemStack item)
            {
                item.setStack(HotbarClientItems.decode((String) value));
                item.setSelected(property.getId().equals("slot_" + (int) sampled.getDouble("selected_slot")));
            }
        }
        if (this.keyframes.view.getGraph().getSheets().isEmpty())
        {
            for (KeyframeChannel<Double> channel : this.clip.layout.channels())
            {
                this.keyframes.view.addSheet(new UIKeyframeSheet("hud/layout/" + channel.getId(), UIKeys.HOTBAR.get(channel.getId()), 0x55CCAA, false, channel, null));
            }
            for (HotbarProperty<?> property : this.clip.content.properties())
            {
                this.keyframes.view.addSheet(new UIKeyframeSheet("hud/content/" + property.getId(), UIKeys.HOTBAR.get(property.getId()), color(property.category), false, property.track, null));
            }
            this.keyframes.view.organizeTracks();
        }
    }

    private static int color(String category)
    {
        return switch (category)
        {
            case "items" -> 0xFFAA33;
            case "health" -> 0xEE5577;
            case "survival" -> 0x55CCFF;
            case "experience" -> 0x88EE44;
            case "mount" -> 0xBB88FF;
            default -> 0xFFFFFF;
        };
    }

    @Override
    public void applyUndoData(MapType data)
    {
        super.applyUndoData(data);
        if (data.getString("embed").equals("hotbar_keyframes"))
        {
            this.editor.embedView(this.keyframes);
        }
    }

    @Override
    public void collectUndoData(MapType data)
    {
        super.collectUndoData(data);
        if (this.keyframes.hasParent())
        {
            data.putString("embed", "hotbar_keyframes");
        }
    }
}
