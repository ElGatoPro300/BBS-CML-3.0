package mchorse.bbs_mod.film.replays.pov;

import mchorse.bbs_mod.camera.clips.hud.BossBarContent;
import mchorse.bbs_mod.camera.clips.hud.HudLayout;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueList;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.function.Function;

/** Dynamic, replay-owned overlay rows with stable source identities and native Value serialization. */
public final class PovOverlayTracks extends ValueGroup
{
    public static class Row extends PovTrackGroup
    {
        public final ValueString source = new ValueString("source", "");
        public final KeyframeChannel<Boolean> visible = this.channel("visible", KeyframeFactories.BOOLEAN);

        protected Row(String id)
        {
            super(id);
            this.add(this.source);
        }

        public boolean active(float tick)
        {
            return PovTrackSampling.held(this.visible, tick, false);
        }
    }

    public static final class Effect extends Row
    {
        public final KeyframeChannel<Integer> duration = this.channel("duration", KeyframeFactories.INTEGER);
        public final KeyframeChannel<Integer> amplifier = this.channel("amplifier", KeyframeFactories.INTEGER);
        public final KeyframeChannel<Boolean> ambient = this.channel("ambient", KeyframeFactories.BOOLEAN);
        public final KeyframeChannel<Boolean> icon = this.channel("icon", KeyframeFactories.BOOLEAN);

        public Effect(String id)
        {
            super(id);
        }

        public boolean expired(float tick)
        {
            return !this.active(tick) || PovTrackSampling.held(this.duration, tick, 0) >= 0
                && PovTrackSampling.timer(this.duration, tick, true) <= 0F;
        }
    }

    public static final class Boss extends Row
    {
        public final BossBarContent content = new BossBarContent("content");

        public Boss(String id)
        {
            super(id);
            this.add(this.content);
        }
    }

    public static final class Rows<T extends Row> extends ValueList<T>
    {
        private final Function<String, T> factory;

        public Rows(String id, Function<String, T> factory)
        {
            super(id);
            this.factory = factory;
        }

        @Override
        protected T create(String id)
        {
            return this.factory.apply(id);
        }

        public T getOrCreate(String source)
        {
            for (T row : this.getList())
            {
                if (row.source.get().equals(source))
                {
                    return row;
                }
            }
            T row = this.create(Integer.toString(this.getList().size()));
            row.source.set(source);
            this.add(row);
            return row;
        }

        public void merge(Rows<T> take, float start, float end)
        {
            for (T row : take.getList())
            {
                PovRecording.merge(this.getOrCreate(row.source.get()), row, start, end);
            }
        }
    }

    public final Rows<Effect> effects = new Rows<>("effects", Effect::new);
    public final Rows<Boss> bosses = new Rows<>("bosses", Boss::new);
    public final ValueBoolean recordEffects = new ValueBoolean("record_effects", true);
    public final ValueBoolean recordBosses = new ValueBoolean("record_bosses", true);
    public final HudLayout effectSurface = new HudLayout("effect_surface", 250, 130);
    public final HudLayout bossSurface = new HudLayout("boss_surface", 182, 216);

    public PovOverlayTracks(String id)
    {
        super(id);
        this.add(this.effects);
        this.add(this.bosses);
        this.add(this.recordEffects);
        this.add(this.recordBosses);
        this.effectSurface.uniform.anchorX.set(1D);
        this.effectSurface.uniform.windowX.set(1D);
        this.effectSurface.uniform.anchorY.set(0D);
        this.effectSurface.uniform.windowY.set(0D);
        this.effectSurface.uniform.y.set(1D);
        this.bossSurface.uniform.anchorY.set(0D);
        this.bossSurface.uniform.windowY.set(0D);
        this.bossSurface.uniform.y.set(12D);
        this.effectSurface.useKeyframes.set(true);
        this.bossSurface.useKeyframes.set(true);
        this.add(this.effectSurface);
        this.add(this.bossSurface);
    }
}
