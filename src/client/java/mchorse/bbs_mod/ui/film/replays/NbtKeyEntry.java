package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.NbtPathOverlay;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.capture.MobNbtAliases;
import mchorse.bbs_mod.film.capture.nbt.FlatNbt;
import mchorse.bbs_mod.film.capture.nbt.NbtKeyRules;
import mchorse.bbs_mod.film.capture.nbt.NbtPaste;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackId;
import mchorse.bbs_mod.film.capture.nbt.NbtTrackValue;
import mchorse.bbs_mod.film.capture.nbt.NbtValueKind;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.replays.MobNbtKeys;
import mchorse.bbs_mod.film.replays.MobNbtSnapshot;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.MobFormRenderer;
import mchorse.bbs_mod.forms.renderers.mob.MobDataEntries;
import mchorse.bbs_mod.forms.renderers.mob.MobExtraNbt;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.capture.UIAddNbtKeyOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.StringNbtReader;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The ways of writing NBT keys into a mob replay by hand: add one key (or one entry of the data tracker), turn the NBT of
 * the clipboard into keyframes, and turn the base NBT into keyframes. Each writes at the playhead.
 */
final class NbtKeyEntry
{
    private final UIReplaysEditor editor;
    private final UIFilmPanel filmPanel;
    private final Replay replay;
    private final MobForm form;

    NbtKeyEntry(UIReplaysEditor editor, UIFilmPanel filmPanel, Replay replay, MobForm form)
    {
        this.editor = editor;
        this.filmPanel = filmPanel;
        this.replay = replay;
        this.form = form;
    }

    void openAddKey()
    {
        Entity entity = this.freshEntity();
        Map<String, BaseType> written = new LinkedHashMap<>(this.current(this.tick()));
        Map<String, NbtValueKind> keys = new TreeMap<>();
        Map<String, String> entries = new TreeMap<>();

        if (entity != null)
        {
            try
            {
                flat(MobExtraNbt.writeNbt(entity)).forEach(written::putIfAbsent);
            }
            catch (RuntimeException exception)
            {}

            for (MobDataEntries.Entry entry : MobDataEntries.of(entity))
            {
                entries.put(entry.name(), entry.kind().name());
            }
        }

        written.forEach((key, value) ->
        {
            if (!NbtKeyRules.isHard(key))
            {
                keys.put(key, NbtValueKind.of(value));
            }
        });

        UIAddNbtKeyOverlayPanel panel = new UIAddNbtKeyOverlayPanel(keys, entries, (data, name, kind) ->
        {
            if (data)
            {
                this.addData(entity, name);
            }
            else
            {
                this.addKey(name, kind);
            }
        });

        UIOverlay.addOverlay(this.editor.getContext(), panel, 260, 280);
    }

    void pasteClipboard()
    {
        NbtCompound compound = null;

        try
        {
            compound = StringNbtReader.readCompound(Window.getClipboard());
        }
        catch (Exception exception)
        {}

        if (compound == null || compound.isEmpty())
        {
            this.editor.getContext().notifyError(UIKeys.FILM_MOB_CAPTURE_PASTE_INVALID);

            return;
        }

        this.paste(flat(compound), false);
    }

    /** Every key of the base NBT gets a keyframe at the playhead: the single listing of a film turned into tracks. */
    void baseToKeyframes()
    {
        this.paste(flat(NbtPathOverlay.of(this.form.mobNBT.getOriginalValue(), null, null)), true);
    }

    private float tick()
    {
        return this.replay.getTick(this.filmPanel.getCursor());
    }

    /** An entity of the mob of the form with its base NBT, to know what its NBT and its data tracker hold. */
    private Entity freshEntity()
    {
        MobForm probe = new MobForm();

        probe.mobID.set(this.form.mobID.get());
        probe.mobNBT.set(this.form.mobNBT.getOriginalValue());

        return MobFormRenderer.createEntity(probe);
    }

    /** An entity of the mob of the form with the NBT the replay gives it at the tick. */
    private Entity entityAt(float tick)
    {
        NbtCompound compound = MobNbtSnapshot.of(this.replay, tick);

        if (compound == null)
        {
            return null;
        }

        MobForm probe = new MobForm();

        probe.mobID.set(this.form.mobID.get());
        probe.mobNBT.set(compound.toString());

        return MobFormRenderer.createEntity(probe);
    }

    /** The flat NBT the mob has at the tick, as the playback builds it. */
    private Map<String, BaseType> current(float tick)
    {
        return flat(MobNbtSnapshot.of(this.replay, tick));
    }

    private static Map<String, BaseType> flat(NbtCompound compound)
    {
        return compound != null && DataStorageUtils.fromNbt(compound) instanceof MapType map ? FlatNbt.flatten(map) : new LinkedHashMap<>();
    }

    /** A track for an NBT key with its first keyframe at the playhead, holding what the mob has there. */
    private void addKey(String key, NbtValueKind kind)
    {
        float tick = this.tick();
        BaseType existing = this.current(tick).get(key);
        NbtTrackValue value = existing != null && NbtValueKind.of(existing) == kind ? NbtTrackValue.of(existing) : new NbtTrackValue(true, kind, null);
        NbtTrackValue before = existing != null ? NbtTrackValue.of(existing) : value.with(false);

        BaseValue.edit(this.replay.properties, (properties) -> MobNbtKeys.write(properties, key, value, tick, before));

        /* Adding a key by hand takes it off the excluded list: that is what was asked */
        this.include(key);
        this.refresh();
    }

    /**
     * A data track starts with what the mob shows at that tick: what the track says there when it exists, else the value
     * of an entity made from the NBT of that tick.
     */
    private void addData(Entity entity, String name)
    {
        if (entity == null)
        {
            return;
        }

        float tick = this.tick();
        String id = NbtTrackId.ofData(name);
        KeyframeChannel<?> existing = this.replay.properties.properties.get(id);
        Entity shown = this.entityAt(tick);

        for (MobDataEntries.Entry entry : MobDataEntries.of(entity))
        {
            if (!entry.name().equals(name))
            {
                continue;
            }

            Object value = existing != null && !existing.isEmpty() ? existing.interpolate(tick) : entry.read((shown == null ? entity : shown).getDataTracker());

            if (value != null)
            {
                BaseValue.edit(this.replay.properties, (properties) ->
                {
                    KeyframeChannel<Object> channel = properties.registerChannel(id, entry.factory());

                    insertState(channel, tick, value);
                });
                this.include(id);
            }
        }

        this.refresh();
    }

    private void paste(Map<String, BaseType> source, boolean everyKey)
    {
        float tick = this.tick();
        Map<String, BaseType> now = this.current(tick);
        NbtPaste plan = NbtPaste.plan(this.form.mobID.get(), now, source, this.replay.excludedNbtKeys.get(), everyKey);
        Entity entity = this.freshEntity();
        int freezeTicks = entity == null ? 140 : entity.getMinFreezeDamageTicks();
        int[] created = {0};

        BaseValue.edit(this.replay.properties, (properties) ->
        {
            for (Map.Entry<String, BaseType> entry : plan.tracks().entrySet())
            {
                NbtTrackValue value = NbtTrackValue.of(entry.getValue());
                BaseType previous = now.get(entry.getKey());
                /* A keyframe before is only worth it when what was there is another value */
                NbtTrackValue before = previous == null ? value.with(false) : previous.equals(entry.getValue()) ? null : NbtTrackValue.of(previous);

                if (MobNbtKeys.write(properties, entry.getKey(), value, tick, before))
                {
                    created[0] += 1;
                }
            }

            for (Map.Entry<String, String> entry : plan.properties().entrySet())
            {
                this.writeProperty(properties, entry.getValue(), source.get(entry.getKey()), freezeTicks, tick);
            }
        });

        this.editor.getContext().notifySuccess(UIKeys.FILM_MOB_CAPTURE_PASTE_RESULT.format(plan.tracks().size() + plan.properties().size(), created[0]));
        this.refresh();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void writeProperty(FormProperties properties, String property, BaseType value, int freezeTicks, float tick)
    {
        Object converted = MobNbtAliases.value(property, value, freezeTicks);
        KeyframeChannel channel = converted == null ? null : properties.getOrCreate(this.replay.form.get(), property);

        if (channel != null)
        {
            insertState(channel, tick, converted);
        }
    }

    private static void insertState(KeyframeChannel<Object> channel, float tick, Object value)
    {
        int index = channel.insert(tick, value);

        channel.getKeyframes().get(index).getInterpolation().setInterp(Interpolations.CONST);
    }

    private void include(String key)
    {
        Set<String> excluded = new HashSet<>(this.replay.excludedNbtKeys.get());

        if (excluded.remove(key))
        {
            this.replay.excludedNbtKeys.set(excluded);
        }
    }

    private void refresh()
    {
        this.editor.updateChannelsList();
        this.filmPanel.getController().createEntities();
    }
}
