import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.capture.BurstArea;
import mchorse.bbs_mod.film.capture.EmitterClusters;
import mchorse.bbs_mod.film.capture.EmitterPool;
import mchorse.bbs_mod.film.capture.PacketEmitterMerger;
import mchorse.bbs_mod.film.capture.PacketEmitterWriter;
import mchorse.bbs_mod.film.capture.PacketParticleEvent;
import mchorse.bbs_mod.film.capture.PacketParticleSorter;
import mchorse.bbs_mod.film.capture.PacketPathThinner;
import mchorse.bbs_mod.film.capture.ParticleEffectsCaptureWriter;
import mchorse.bbs_mod.film.capture.ParticleGroupStreams;
import mchorse.bbs_mod.film.capture.ParticleStream;
import mchorse.bbs_mod.film.capture.ParticleStreamBridge;
import mchorse.bbs_mod.film.capture.ParticleStreamMerge;
import mchorse.bbs_mod.film.capture.ParticleStreamParts;
import mchorse.bbs_mod.film.capture.ParticleTypeFilter;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.forms.ParticleGroupForm;
import mchorse.bbs_mod.forms.forms.VanillaParticleForm;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleEmitterEntry;
import mchorse.bbs_mod.forms.forms.particlegroup.ParticleGroupSettings;
import mchorse.bbs_mod.forms.forms.utils.ValueMaterials;
import mchorse.bbs_mod.math.IExpression;
import mchorse.bbs_mod.modifiers.instances.InstanceContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.math.ModifierMathBuilder;
import mchorse.bbs_mod.modifiers.particleeffects.AgeGradient;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsModifier;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsModifierType;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsSettings;
import mchorse.bbs_mod.modifiers.particleeffects.ParticleEffectsSpecs;
import mchorse.bbs_mod.modifiers.rope.LeashModifierType;
import mchorse.bbs_mod.particles.emission.ParticleBudget;
import mchorse.bbs_mod.particles.emission.ParticleEmission;
import mchorse.bbs_mod.particles.emission.ParticleEmission.Spawn;
import mchorse.bbs_mod.particles.emission.ParticleEmitterSpec;
import mchorse.bbs_mod.particles.emission.ParticleSeeds;
import mchorse.bbs_mod.particles.emission.ParticleTimeline;
import mchorse.bbs_mod.particles.emission.ParticleTimeline.Mode;
import mchorse.bbs_mod.particles.emission.ParticleTimeline.Plan;
import mchorse.bbs_mod.particles.preset.ParticlePreset;
import mchorse.bbs_mod.particles.preset.ParticlePresetEntries;
import mchorse.bbs_mod.particles.preset.ParticlePresetFiles;
import mchorse.bbs_mod.particles.preset.ParticlePresetRecorder;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.utils.interps.Lerps;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;

/** Checks the pure side of the shared particle engine and the dynamic track containers of the forms. */
public final class ParticleEmissionCheck
{
    private static int failures;

    public static void main(String[] args)
    {
        timeline();
        seeds();
        budget();
        emission();
        containers();
        effects();
        actorGate();
        freeze();
        capture();
        bursts();
        age();
        gradient();
        emitter();
        group();
        packets();

        if (failures > 0)
        {
            throw new IllegalStateException(failures + " check(s) failed");
        }

        System.out.println("ParticleEmissionCheck passed");
    }

    private static void timeline()
    {
        Plan fresh = ParticleTimeline.plan(Mode.REBUILD, ParticleTimeline.NONE, 250, 100);

        expect("new particles are made from the history", fresh.reset() && fresh.first() == 150 && fresh.last() == 250);
        expect("history does not go before tick 0", ParticleTimeline.plan(Mode.REBUILD, ParticleTimeline.NONE, 30, 100).first() == 0);

        Plan next = ParticleTimeline.plan(Mode.REBUILD, 250, 251, 100);

        expect("the next tick is one step", !next.reset() && next.first() == 251 && next.last() == 251);
        expect("the same tick makes nothing", ParticleTimeline.plan(Mode.REBUILD, 250, 250, 100).isEmpty());
        expect("a jump back makes them again", ParticleTimeline.plan(Mode.REBUILD, 250, 100, 100).reset());
        expect("a jump forward makes them again", ParticleTimeline.plan(Mode.REBUILD, 250, 400, 100).reset());
        expect("a negative target is tick 0", ParticleTimeline.plan(Mode.REBUILD, ParticleTimeline.NONE, -5, 100).last() == 0);

        Plan back = ParticleTimeline.plan(Mode.FOLLOW, 250, 100, 100);

        expect("a preview going back is one step, nothing made again", !back.reset() && back.first() == 100 && back.last() == 100);
        expect("a preview going on is one step", ParticleTimeline.plan(Mode.FOLLOW, 250, 400, 100).first() == 400);
        expect("a new preview is one step", !ParticleTimeline.plan(Mode.FOLLOW, ParticleTimeline.NONE, 7, 100).reset());
        expect("a preview that stays makes nothing", ParticleTimeline.plan(Mode.FOLLOW, 7, 7, 100).isEmpty());
    }

    private static void seeds()
    {
        expect("a seed is the same every time", ParticleSeeds.tick(5L, 10) == ParticleSeeds.tick(5L, 10));
        expect("two ticks have two seeds", ParticleSeeds.tick(5L, 10) != ParticleSeeds.tick(5L, 11));
        expect("two emitters have two seeds", ParticleSeeds.tick(5L, 10) != ParticleSeeds.tick(6L, 10));

        int same = 0;

        for (int tick = 0; tick < 200; tick++)
        {
            float a = new Random(ParticleSeeds.tick(1L, tick)).nextFloat();
            float b = new Random(ParticleSeeds.tick(1L, tick + 1)).nextFloat();

            if (Math.abs(a - b) < 0.0001F)
            {
                same += 1;
            }
        }

        expect("the first number of two close ticks is not alike", same == 0);
    }

    private static void budget()
    {
        ParticleBudget budget = new ParticleBudget(3);

        expect("it holds up to the limit", budget.allows(0) && budget.allows(2) && budget.getRefused() == 0);
        expect("no warning before a refusal", !budget.takeWarning());
        expect("the one that does not fit is refused", !budget.allows(3) && !budget.allows(9) && budget.getRefused() == 2);
        expect("the warning comes once", budget.takeWarning() && !budget.takeWarning());

        budget.reset();

        expect("a reset starts again", budget.getRefused() == 0 && !budget.takeWarning());
        expect("the limit is at least one", new ParticleBudget(0).getLimit() == 1);
    }

    private static void emission()
    {
        ParticleEmitterSpec burst = spec(true, 5, 1, 1F, 10);

        expect("a burst gives its count at the start tick", ParticleEmission.spawns(burst, 10).size() == 5);
        expect("a burst gives nothing before or after", ParticleEmission.spawns(burst, 9).isEmpty() && ParticleEmission.spawns(burst, 11).isEmpty());

        ParticleEmitterSpec steady = spec(false, 2, 4, 1F, 10);

        expect("a continuous emitter follows its frequency", ParticleEmission.spawns(steady, 10).size() == 2
            && ParticleEmission.spawns(steady, 12).isEmpty() && ParticleEmission.spawns(steady, 14).size() == 2);
        expect("a continuous emitter waits for its start", ParticleEmission.spawns(steady, 6).isEmpty());
        expect("no count gives nothing", ParticleEmission.spawns(spec(true, 0, 1, 1F, 0), 0).isEmpty());
        expect("a chance of zero never gives", ParticleEmission.spawns(spec(false, 3, 1, 0F, 0), 4).isEmpty());

        List<Spawn> first = ParticleEmission.spawns(steady, 14);
        List<Spawn> again = ParticleEmission.spawns(steady, 14);

        expect("the same tick gives the same particles", first.equals(again));
        expect("another tick gives other ones", !first.equals(ParticleEmission.spawns(steady, 18)));

        int outside = 0;
        int chanceHits = 0;
        ParticleEmitterSpec half = spec(false, 1, 1, 0.5F, 0);

        for (int tick = 0; tick < 400; tick++)
        {
            for (Spawn spawn : ParticleEmission.spawns(spec(true, 20, 1, 1F, tick), tick))
            {
                if (Math.abs(spawn.x()) > 1F || Math.abs(spawn.y()) > 0.5F || Math.abs(spawn.z()) > 2F
                    || Math.abs(spawn.vy() - 0.1F) > 0.05F + 1.0E-5F || spawn.vx() != 0F)
                {
                    outside += 1;
                }
            }

            chanceHits += ParticleEmission.spawns(half, tick).size();
        }

        expect("a box and the scatter stay in their limits", outside == 0);
        expect("a chance of one half gives about half the ticks", chanceHits > 140 && chanceHits < 260);
    }

    private static void containers()
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "particle-emission-check.json")));

        ModelForm form = new ModelForm();
        String key = ValueMaterials.key("minecraft:body/skin");

        form.materials.ensure("minecraft:body/skin");

        List<String> paths = FormUtils.collectPropertyPaths(form);

        expect("a material channel is a track of the form", paths.contains("materials/" + key + "/texture"));
        expect("a material has its own channels only once", paths.stream().filter((path) -> path.equals("materials/" + key + "/texture")).count() == 1);
        expect("the track is found by its path", FormUtils.getProperty(form, "materials/" + key + "/texture") == form.materials.material("minecraft:body/skin").texture);
        expect("an entry that is not there is made", FormUtils.getProperty(form, "materials/" + ValueMaterials.key("other") + "/texture") != null
            && form.materials.material("other") != null);
        expect("a channel that does not exist is not found", FormUtils.getProperty(form, "materials/" + key + "/nothing") == null);
        expect("a key that is not an entry is not found", FormUtils.getProperty(form, "materials/%%%/texture") == null);
        expect("a form with no entries has no tracks of the container", FormUtils.collectPropertyPaths(new ModelForm()).stream().noneMatch((path) -> path.startsWith("materials")));
    }

    private static void effects()
    {
        ParticleEffectsSettings steady = settings(false, 1, false, 0F);
        ParticleEffectsSpecs.Emitter auto = ParticleEffectsSpecs.of(steady, "a", 0.6F, 1.8F, 5, false);

        expect("the hitbox is a box of half its size", auto.spec().shape() == VanillaParticleForm.SHAPE_BOX
            && auto.spec().areaX() == 0.3F && auto.spec().areaY() == 0.9F && auto.spec().areaZ() == 0.3F);
        expect("the hitbox area is centred over the feet", auto.y() == 0.9F && auto.x() == 0F);
        expect("a continuous emitter counts from tick 0", auto.spec().startTick() == 0 && !auto.spec().burst());

        ParticleEffectsSpecs.Emitter own = ParticleEffectsSpecs.of(settings(true, 1, true, 0.25F), "a", 0.6F, 1.8F, 5, false);

        expect("the own area keeps its shape, size and offset", own.spec().shape() == VanillaParticleForm.SHAPE_SPHERE
            && own.spec().radius() == 2F && own.spec().areaX() == 3F && own.y() == 0.25F);
        expect("a burst starts at the tick it was asked at", own.spec().burst() && own.spec().startTick() == 5);
        expect("two modifiers have two seeds", ParticleEffectsSpecs.of(steady, "a", 1F, 1F, 0, false).spec().seed()
            != ParticleEffectsSpecs.of(steady, "b", 1F, 1F, 0, false).spec().seed());
        expect("the same modifier has the same seed", ParticleEffectsSpecs.of(steady, "a", 1F, 1F, 0, false).spec().seed()
            == ParticleEffectsSpecs.of(steady, "a", 9F, 9F, 7, false).spec().seed());

        ParticleEffectsSpecs.Emitter bone = ParticleEffectsSpecs.of(steady, "a", 0.6F, 1.8F, 5, true);

        expect("at a bone the area is a cube of the width of the hitbox around the point", bone.spec().areaX() == 0.3F && bone.spec().areaY() == 0.3F
            && bone.spec().areaZ() == 0.3F && bone.y() == 0F);
        expect("two places of one emitter can have two seeds", auto.spec().withSeed(1L).seed() != auto.spec().withSeed(2L).seed()
            && auto.spec().withSeed(7L).count() == auto.spec().count() && auto.spec().withSeed(7L).particle().equals(auto.spec().particle()));

        ParticleEffectsSpecs.Emitter phased = ParticleEffectsSpecs.of(steady, "a", 1F, 1F, 0, 3, false);

        expect("a continuous emitter counts its frequency from its phase", ParticleEmission.spawns(phased.spec(), 4).isEmpty()
            && !ParticleEmission.spawns(phased.spec(), 3).isEmpty() && !ParticleEmission.spawns(phased.spec(), 7).isEmpty() && ParticleEmission.spawns(phased.spec(), 5).isEmpty());
        expect("one that follows the clock counts from tick 0", !ParticleEmission.spawns(auto.spec(), 4).isEmpty() && ParticleEmission.spawns(auto.spec(), 3).isEmpty());

        ParticleEffectsSettings burst = settings(true, 3, false, 0F);
        ParticleEffectsSettings off = settings(true, 0, false, 0F);

        expect("a burst starts when the count goes above 0", ParticleEffectsSpecs.burstStarts(burst, off) && ParticleEffectsSpecs.burstStarts(burst, null));
        expect("a burst does not start while the count stays", !ParticleEffectsSpecs.burstStarts(burst, burst));
        expect("a burst does not start with no count or with no burst", !ParticleEffectsSpecs.burstStarts(off, null) && !ParticleEffectsSpecs.burstStarts(steady, null));
        expect("a burst starts again after the count fell to 0", ParticleEffectsSpecs.burstStarts(burst, off) && !ParticleEffectsSpecs.burstStarts(off, burst));

        ParticlePresetFiles.Loaded shipped = ParticlePresetFiles.readFolder(Path.of("src/main/resources/assets/bbs/particle_presets"));

        expect("the presets that ship with the mod are all read", shipped.problems().isEmpty() && shipped.presets().size() >= 20);

        Map<String, String> language = new Gson().fromJson(readText("src/client/resources/assets/bbs/assets/strings/en_us.json"), new TypeToken<Map<String, String>>() {}.getType());

        for (Map.Entry<String, ParticlePreset> preset : shipped.presets().entrySet())
        {
            ParticlePreset value = preset.getValue();

            expect("the preset " + preset.getKey() + " has a name in the language files", language.containsKey(value.translation()));
            expect("the preset " + preset.getKey() + " has a category that is named", value.category().isEmpty() || language.containsKey("bbs.ui.particle_presets.categories." + value.category()));

            for (ParticlePreset.Emitter emitter : value.emitters())
            {
                expect("an emitter of " + preset.getKey() + " gives some particles off", emitter.count() > 0 && emitter.frequency() >= 1 && emitter.chance() > 0F);
            }
        }
    }

    private static String readText(String path)
    {
        try
        {
            return Files.readString(Path.of(path));
        }
        catch (IOException exception)
        {
            throw new IllegalStateException(exception);
        }
    }

    private static void capture()
    {
        expect("the game makes a swirl in one tick of four", ParticleEffectsCaptureWriter.swirlChance(false, false, 1, 1) == 0.25F);
        expect("an ambient swirl is five times rarer", ParticleEffectsCaptureWriter.swirlChance(false, true, 1, 1) == 0.05F);
        expect("an invisible one waits fifteen ticks", Math.abs(ParticleEffectsCaptureWriter.swirlChance(true, false, 1, 1) - 1F / 15F) < 1.0E-6F);
        expect("invisible and ambient multiply", Math.abs(ParticleEffectsCaptureWriter.swirlChance(true, true, 1, 1) - 1F / 75F) < 1.0E-6F);
        expect("two effects share the chance", ParticleEffectsCaptureWriter.swirlChance(false, false, 2, 1) == 0.125F);
        expect("an effect that is twice in the list weighs double", ParticleEffectsCaptureWriter.swirlChance(false, false, 3, 2) == 2F / 12F);
        expect("no effects, no chance", ParticleEffectsCaptureWriter.swirlChance(false, false, 0, 0) == 0F);

        Form form = new ModelForm();
        ParticleEffectsModifier made = ParticleEffectsCaptureWriter.add(form, "minecraft:entity_effect", "{\"color\":[1,0,0,1]}", 0.25F, true);

        expect("a captured swirl is found again by its effect", ParticleEffectsCaptureWriter.find(form, "minecraft:entity_effect", "{\"color\":[1,0,0,1]}") == made);
        expect("another effect is not it", ParticleEffectsCaptureWriter.find(form, "minecraft:entity_effect", "{}") == null
            && ParticleEffectsCaptureWriter.find(form, "minecraft:flame", "") == null);
        expect("it gives a swirl a tick with the chance, from the hitbox", made.frequency.get() == 1F && made.count.get() == 1F
            && made.chance.get() == 0.25F && made.areaMode.get() == 0F && made.mode.get() == 0F);
        expect("on an actor the swirl is switched off", made.disableOnActors.get());

        ParticleEffectsModifier byHand = new ParticleEffectsModifier();

        byHand.particle.set("minecraft:flame");
        form.modifiers.addModifier(byHand);

        expect("a modifier made by hand is left alone", ParticleEffectsCaptureWriter.find(form, "minecraft:flame", "") == null);
    }

    private static void bursts()
    {
        BurstArea few = BurstArea.estimate(2, -0.2, 0.5, -0.1, 0.4, 1.1, 0.3);

        expect("with a couple of particles the area is the range seen", Math.abs(few.centerX() - 0.1F) < 1.0E-5F && Math.abs(few.halfX() - 0.3F) < 1.0E-5F);

        BurstArea many = BurstArea.estimate(5, -0.5, 0, -0.5, 0.5, 1, 0.5);

        expect("with more the extents grow, as the range of a few is less than the area", Math.abs(many.halfX() - 0.75F) < 1.0E-5F
            && Math.abs(many.halfY() - 0.75F) < 1.0E-5F && Math.abs(many.centerY() - 0.5F) < 1.0E-5F);
        expect("one particle is a point", BurstArea.estimate(1, 1, 2, 3, 1, 2, 3).halfX() == 0F);

        Form form = new ModelForm();
        ParticleEffectsModifier burst = ParticleEffectsCaptureWriter.addBurst(form, "minecraft:heart", "{}", false);

        expect("a burst modifier gives nothing until a count is keyed", burst.mode.get() == 1F && burst.count.get() == 0F && burst.areaMode.get() == 1F);
        expect("it is found again by its effect, apart from the swirls", ParticleEffectsCaptureWriter.findBurst(form, "minecraft:heart", "{}") == burst
            && ParticleEffectsCaptureWriter.find(form, "minecraft:heart", "{}") == null);

        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("modifier_keyframes");

        ParticleEffectsCaptureWriter.keyBurst(maps, burst, 4F, 3);
        ParticleEffectsCaptureWriter.keyBurst(maps, burst, 20F, 5);

        @SuppressWarnings("unchecked")
        KeyframeChannel<Float> count = (KeyframeChannel<Float>) maps.get(
            ModifierKeyframePaths.path(burst.instanceId.get(), "count"));

        expect("a burst is its count for one tick", count.interpolate(4F) == 3F && count.interpolate(3F) == 0F && count.interpolate(5F) == 0F);
        expect("nothing between two bursts", count.interpolate(12F) == 0F && count.interpolate(19F) == 0F);
        expect("the second burst starts from nothing", count.interpolate(20F) == 5F && count.interpolate(21F) == 0F);

        ParticleEffectsCaptureWriter.applyBursts(burst, many, 0.1F, 0.2F, 0.3F);

        expect("the area and the push seen are written", burst.areaX.get() == many.halfX() && burst.offsetY.get() == many.centerY() && burst.velocityZ.get() == 0.3F);
    }

    private static void group()
    {
        ParticleGroupForm form = new ParticleGroupForm();

        expect("a new group has no emitters", form.emitters.entries().isEmpty() && FormUtils.collectPropertyPaths(form).stream().noneMatch((path) -> path.startsWith("emitters")));

        ParticleEmitterEntry first = form.emitters.addEntry();
        ParticleEmitterEntry second = form.emitters.addEntry();

        expect("emitters get the first free id, in order", first.getId().equals("e1") && second.getId().equals("e2") && form.emitters.entries().size() == 2);

        form.emitters.removeEntry(first);

        expect("a removed id is made again for the next", form.emitters.addEntry().getId().equals("e1") && form.emitters.entries().get(1).getId().equals("e1"));

        second.count.set(9);
        second.burst.set(true);

        ParticleEmitterEntry copy = form.emitters.duplicate(second);

        expect("a copy has the values of the original and its own id", copy.count.get() == 9 && copy.burst.get() && !copy.getId().equals(second.getId()));

        List<String> paths = FormUtils.collectPropertyPaths(form);

        expect("every value of every emitter is a track of the form", paths.contains("emitters/e2/count") && paths.contains("emitters/" + copy.getId() + "/start")
            && paths.contains("emitters/e1/particle") && paths.contains("emitters/e2/velocity_y"));
        expect("the track is found by its path", FormUtils.getProperty(form, "emitters/e2/count") == second.count);
        expect("an emitter that is not there is not made", FormUtils.getProperty(form, "emitters/e99/count") == null && form.emitters.get("e99") == null);
        expect("a value that does not exist is not found", FormUtils.getProperty(form, "emitters/e2/nothing") == null);

        ParticleGroupForm loaded = new ParticleGroupForm();

        loaded.emitters.fromData(form.emitters.toData());

        expect("a group is read back with its emitters", loaded.emitters.entries().size() == form.emitters.entries().size()
            && ((ParticleEmitterEntry) loaded.emitters.get("e2")).count.get() == 9 && ((ParticleEmitterEntry) loaded.emitters.get("e2")).burst.get());

        ParticleGroupForm cloned = new ParticleGroupForm();

        cloned.emitters.copy(form.emitters);

        expect("a group is copied with its emitters", cloned.emitters.entries().size() == form.emitters.entries().size());

        ParticleEmitterEntry run = new ParticleEmitterEntry("x");

        run.start.set(10);

        expect("an emitter waits for its start", !ParticleGroupSettings.runsAt(ParticleGroupSettings.resolve(run, null), 9, 0)
            && ParticleGroupSettings.runsAt(ParticleGroupSettings.resolve(run, null), 10, 0));

        run.burst.set(true);

        ParticleGroupSettings.Resolved burst = ParticleGroupSettings.resolve(run, null);

        expect("a burst is only at its start", ParticleGroupSettings.runsAt(burst, 10, 0) && !ParticleGroupSettings.runsAt(burst, 11, 0));
        expect("a burst shown again repeats from its start", ParticleGroupSettings.runsAt(burst, 50, 40) && !ParticleGroupSettings.runsAt(burst, 51, 40));

        run.enabled.set(false);

        expect("an emitter that is off gives nothing", !ParticleGroupSettings.runsAt(ParticleGroupSettings.resolve(run, null), 10, 0));
        expect("the settings of an emitter have an own area", ParticleGroupSettings.resolve(run, null).settings().ownArea()
            && ParticleGroupSettings.resolve(run, null).settings().burst());

        /* The values the keys give at a tick win over the stored ones */
        ParticleEmitterEntry keyed = new ParticleEmitterEntry("k");

        keyed.count.set(3);

        Map<String, Object> keys = new HashMap<>();

        keys.put("count", 7F);
        keys.put("enabled", false);
        keys.put("chance", 5F);
        keys.put("particle", "minecraft:heart");
        keys.put("start", 12.4F);
        keys.put("shape", 2F);
        keys.put("frequency", "not a number");

        ParticleGroupSettings.Resolved at = ParticleGroupSettings.resolve(keyed, keys::get);

        expect("a keyed number wins over the stored one", at.settings().count() == 7 && at.settings().shape() == 2 && at.start() == 12);
        expect("a keyed switch and text win too", !at.enabled() && at.settings().particle().equals("minecraft:heart"));
        expect("a keyed number is kept in the limits of the value", at.settings().chance() == 1F);
        expect("a key of another type is left out, and an unkeyed value is the stored one", at.settings().frequency() == 4 && at.settings().arguments().isEmpty());
        expect("with no keys at all the stored values are used", ParticleGroupSettings.resolve(keyed, null).settings().count() == 3);
    }

    private static void emitter()
    {
        expect("the sphere of an emitter is a quarter of a block for a one block entity", ParticleEffectsCaptureWriter.emitterRadius(1F) == 0.25F);
        expect("and grows with the height as the game's does, by half", Math.abs(ParticleEffectsCaptureWriter.emitterRadius(1.8F) - 0.35F) < 1.0E-5F);
        expect("a height under zero is none", ParticleEffectsCaptureWriter.emitterRadius(-3F) == 0.125F);

        Form form = new ModelForm();
        ParticleEffectsModifier totem = ParticleEffectsCaptureWriter.addEmitter(form, "minecraft:totem_of_undying", "{}", 1.8F, false);

        expect("an emitter makes about eight particles a tick from a sphere", totem.mode.get() == 0F && totem.count.get() == 8F && totem.frequency.get() == 1F
            && totem.chance.get() == 1F && totem.areaMode.get() == 1F && totem.shape.get() == 2F);
        expect("around the middle of the entity, pushed up", totem.offsetY.get() == 0.9F && totem.velocityY.get() == 0.2F && totem.scatter.get() == 0.6F);
        expect("it is found again among the emitters only", ParticleEffectsCaptureWriter.findEmitter(form, "minecraft:totem_of_undying", "{}") == totem
            && ParticleEffectsCaptureWriter.find(form, "minecraft:totem_of_undying", "{}") == null
            && ParticleEffectsCaptureWriter.findBurst(form, "minecraft:totem_of_undying", "{}") == null);
        expect("its id tells it was made by a take", totem.instanceId.get().startsWith(ParticleEffectsCaptureWriter.EMITTER_PREFIX));
    }

    private static void gradient()
    {
        float[] out = new float[4];
        AgeGradient fade = AgeGradient.parse(AgeGradient.DEFAULT);

        fade.colorAt(0F, out);
        expect("the default gradient starts white and opaque", out[0] == 1F && out[1] == 1F && out[2] == 1F && out[3] == 1F);
        fade.colorAt(1F, out);
        expect("and ends white and clear", out[0] == 1F && out[3] == 0F);
        fade.colorAt(0.5F, out);
        expect("it blends in between", Math.abs(out[3] - 0.5F) < 0.01F && out[0] == 1F);
        fade.colorAt(7F, out);
        expect("a life past the end is the end", out[3] == 0F);
        fade.colorAt(-1F, out);
        expect("and before the start is the start", out[3] == 1F);

        AgeGradient three = AgeGradient.parse("1:FF0000FF;0:FFFF0000;0.5:FF00FF00");

        three.colorAt(0.5F, out);
        expect("stops given out of order are used by position", out[1] == 1F && out[0] == 0F && out[2] == 0F);
        three.colorAt(0.25F, out);
        expect("a colour between two stops is their blend", Math.abs(out[0] - 0.5F) < 0.01F && Math.abs(out[1] - 0.5F) < 0.01F);

        AgeGradient nonsense = AgeGradient.parse("nonsense");

        nonsense.colorAt(0.5F, out);
        expect("a text that is not a gradient gives the default", AgeGradient.parseStops("nonsense").isEmpty() && Math.abs(out[3] - 0.5F) < 0.01F);

        AgeGradient one = AgeGradient.parse("0.5:FF112233");

        one.colorAt(0F, out);
        expect("with one stop only the default is used", out[3] == 1F && out[0] == 1F);

        String text = AgeGradient.format(AgeGradient.parseStops("0:FF010203;0.75:80FFFFFF"));

        expect("a gradient is written back as it was read", text.equals("0.0:FF010203;0.75:80FFFFFF"));
        expect("it never holds more stops than the maximum", AgeGradient.parseStops("0:FF000000;0.1:FF000000;0.2:FF000000;0.3:FF000000;0.4:FF000000;0.5:FF000000;"
            + "0.6:FF000000;0.7:FF000000;0.8:FF000000;0.9:FF000000").size() == AgeGradient.MAX_STOPS);

        ParticleEffectsModifier modifier = new ParticleEffectsModifier();

        expect("the gradient is off by default", !modifier.ageGradient.get() && modifier.ageGradientStops.get().equals(AgeGradient.DEFAULT));
        expect("the gradient is not animatable", !new ParticleEffectsModifierType().getAnimatableParams().contains("age_gradient")
            && !new ParticleEffectsModifierType().getAnimatableParams().contains("age_gradient_stops"));

        modifier.ageGradient.set(true);
        modifier.ageGradientStops.set("0:FFFF0000;1:FF0000FF");

        ParticleEffectsModifier copy = new ParticleEffectsModifier();

        copy.fromData(modifier.toData());
        expect("the gradient is read back", copy.ageGradient.get() && copy.ageGradientStops.get().equals("0:FFFF0000;1:FF0000FF"));
    }

    private static void age()
    {
        ModifierMathBuilder builder = new ModifierMathBuilder();

        try
        {
            IExpression age = builder.parse("var.particle.age * 2");
            IExpression life = builder.parse("var.copy.life * 2");

            builder.setInstance(InstanceContext.builder(InstanceContext.ROOT, 0, 1).life(7D).build(), 50D);

            expect("the age of a particle is read by the rules", age.get().doubleValue() == 14D);
            expect("it is the same number as the life of a copy", age.get().doubleValue() == life.get().doubleValue());

            builder.setInstance(InstanceContext.ROOT, 50D);

            expect("the root has age 0", age.get().doubleValue() == 0D);
        }
        catch (Exception exception)
        {
            expect("the age formula could be parsed: " + exception, false);
        }

        expect("the name is reserved among the built-ins", ModifierMathBuilder.BUILT_INS.contains(ModifierMathBuilder.PARTICLE_AGE));
    }

    private static void freeze()
    {
        ParticleEffectsModifier modifier = new ParticleEffectsModifier();

        expect("the freeze at birth is on by default", modifier.freezeAtBirth.get());

        modifier.freezeAtBirth.set(false);

        ParticleEffectsModifier copy = new ParticleEffectsModifier();

        copy.fromData(modifier.toData());

        expect("the freeze that was switched off is read back off", !copy.freezeAtBirth.get());
        expect("the freeze is not animatable", !new ParticleEffectsModifierType().getAnimatableParams().contains("freeze_at_birth"));
    }

    private static void actorGate()
    {
        ParticleEffectsModifier modifier = new ParticleEffectsModifier();

        expect("the actor gate is off by default", !modifier.disableOnActors.get());
        expect("the gate that is off is not stored", !modifier.toData().asMap().has("disable_on_actors"));

        modifier.disableOnActors.set(true);

        ParticleEffectsModifier copy = new ParticleEffectsModifier();

        copy.fromData(modifier.toData());

        expect("the gate that is on is stored and read back", modifier.toData().asMap().has("disable_on_actors") && copy.disableOnActors.get());
        expect("the gate is not animatable", !new ParticleEffectsModifierType().getAnimatableParams().contains("disable_on_actors"));
        expect("the particle type declares the gate", new ParticleEffectsModifierType().supportsActorGate());
        expect("another type does not", !new LeashModifierType().supportsActorGate());
    }

    private static PacketParticleEvent packet(String particle, double x, int count, float speed)
    {
        return new PacketParticleEvent(particle, "", x, 64D, 10D, 0.5F, 0.25F, 0F, speed, count);
    }

    private static void packets()
    {
        expect("an empty filter takes every type", ParticleTypeFilter.accepts(ParticleTypeFilter.parse(""), "minecraft:flame"));
        expect("a type with no namespace is a vanilla one", ParticleTypeFilter.parse("Flame, heart;minecraft:smoke  mod:spark")
            .equals(Set.of("minecraft:flame", "minecraft:heart", "minecraft:smoke", "mod:spark")));
        expect("a type that is not listed is left out", !ParticleTypeFilter.accepts(ParticleTypeFilter.parse("flame"), "minecraft:heart"));

        expect("Exclude takes every type but the listed ones", !ParticleTypeFilter.accepts(ParticleTypeFilter.parse("flame"), true, "minecraft:flame")
            && ParticleTypeFilter.accepts(ParticleTypeFilter.parse("flame"), true, "minecraft:heart") && ParticleTypeFilter.accepts(ParticleTypeFilter.parse(""), true, "minecraft:flame"));

        PacketParticleEvent one = packet("minecraft:flame", 5.5D, 0, 0.1F);
        PacketEmitterMerger merger = new PacketEmitterMerger(16);

        merger.add(10, one);
        merger.add(10, packet("minecraft:flame", 7.5D, 4, 0.2F));

        List<PacketEmitterMerger.Emitter> emitters = merger.finish();

        expect("two packets of one tick are two emitters when they differ", emitters.size() == 2 && !emitters.get(0).continuous());

        /* Identical packets of one tick are the draws of all of them, in one emitter */
        merger = new PacketEmitterMerger(16);
        merger.add(3, one);
        merger.add(3, one);
        merger.add(3, one);
        emitters = merger.finish();
        expect("identical packets of a tick are one emitter with their particles", emitters.size() == 1 && emitters.get(0).copies() == 3 && emitters.get(0).particles() == 3);

        /* A looped command: the same packet every 5 ticks is one continuous emitter, its last tick known */
        merger = new PacketEmitterMerger(16);

        for (int tick = 20; tick <= 35; tick += 5)
        {
            merger.add(tick, one);
        }

        emitters = merger.finish();
        expect("a looped packet is one continuous emitter", emitters.size() == 1 && emitters.get(0).continuous() && emitters.get(0).frequency() == 5
            && emitters.get(0).occurrences() == 4 && emitters.get(0).start() == 20 && emitters.get(0).last() == 35);

        /* A break in the distance, a change of count or of a value starts another one: nothing is merged on a doubt */
        merger = new PacketEmitterMerger(16);
        merger.add(0, one);
        merger.add(5, one);
        merger.add(10, one);
        merger.add(18, one);
        merger.add(23, one);
        emitters = merger.finish();
        expect("a break in the distance makes a new emitter", emitters.size() == 2 && emitters.get(0).occurrences() == 3 && emitters.get(1).start() == 18 && emitters.get(1).occurrences() == 2);

        merger = new PacketEmitterMerger(16);
        merger.add(0, one);
        merger.add(5, one);
        merger.add(5, one);
        merger.add(10, one);
        emitters = merger.finish();
        expect("a tick with another number of copies breaks the run", emitters.size() == 3);

        merger = new PacketEmitterMerger(16);
        merger.add(0, one);
        merger.add(5, packet("minecraft:flame", 5.5D, 0, 0.2F));
        expect("a packet with another speed is not merged", merger.finish().size() == 2);

        merger = new PacketEmitterMerger(16);
        merger.add(0, one);
        merger.add(ParticleEmitterEntry.MAX_FREQUENCY + 1, one);
        expect("packets further apart than a frequency can say are not merged", merger.finish().size() == 2);

        merger = new PacketEmitterMerger(16);
        merger.add(5, one);
        merger.add(2, one);
        expect("a tick that goes back is not merged", merger.finish().size() == 2);

        /* Never fewer particles than the packets say */
        merger = new PacketEmitterMerger(64);

        long said = 0L;
        Random random = new Random(7L);

        for (int tick = 0; tick < 200; tick++)
        {
            int packets = random.nextInt(4);

            for (int i = 0; i < packets; i++)
            {
                PacketParticleEvent event = packet("minecraft:flame", random.nextInt(3), random.nextInt(3) * 40, 0.1F);

                if (merger.add(tick, event))
                {
                    said += event.particles();
                }
            }
        }

        long made = 0L;

        for (PacketEmitterMerger.Emitter emitter : merger.finish())
        {
            made += (long) emitter.particles() * emitter.occurrences();
        }

        expect("the emitters give as many particles as the packets kept", made == said && said > 0L);

        /* A full take refuses what needs an emitter of its own, counts it and says it once; what repeats still goes in */
        merger = new PacketEmitterMerger(2);
        merger.add(0, packet("minecraft:flame", 1D, 0, 0F));
        merger.add(0, packet("minecraft:flame", 2D, 0, 0F));
        expect("a take that is full refuses a new packet", !merger.add(0, packet("minecraft:flame", 3D, 0, 0F)));
        expect("and counts it", merger.getRefused() == 1);
        expect("and says it once", merger.takeWarning() && !merger.takeWarning());
        expect("a packet that repeats one is kept", merger.add(1, packet("minecraft:flame", 1D, 0, 0F)));

        /* Written as the entries of a Particle group */
        merger = new PacketEmitterMerger(16);
        merger.add(4, packet("minecraft:flame", 5.5D, 0, 0.1F));
        merger.add(4, new PacketParticleEvent("minecraft:dust", "{}", 9.5D, 66.25D, 12.5D, 1F, 2F, 0F, 0.5F, 100));
        emitters = merger.finish();

        double[] anchor = PacketEmitterWriter.anchor(emitters);
        ParticleGroupForm form = new ParticleGroupForm();
        List<PacketEmitterWriter.Written> written = PacketEmitterWriter.write(form.emitters, emitters, anchor);
        List<ParticleEmitterEntry> entries = form.emitters.entries();

        expect("the anchor is the block of the first packet", anchor[0] == 5D && anchor[1] == 64D && anchor[2] == 10D);
        expect("each emitter is an entry", entries.size() == 2 && written.size() == 2 && written.get(0).id().equals(entries.get(0).getId()));

        ParticleEmitterEntry single = entries.get(0);

        expect("a packet with no count is a burst of one particle at its place", single.burst.get() && single.count.get() == 1 && single.start.get() == 4
            && single.offsetX.get() == 0.5F && single.areaX.get() == 0F && single.scatter.get() == 0F && single.shape.get() == VanillaParticleForm.SHAPE_POINT);
        expect("and goes at the speed times the offsets", single.velocityX.get() == 0.05F && single.velocityY.get() == 0.025F);

        ParticleEmitterEntry spread = entries.get(1);

        expect("a packet with a count is that many around its place, spread by its offsets", spread.count.get() == 100 && spread.arguments.get().equals("{}")
            && Math.abs(spread.areaX.get() - 1.7320508F) < 1E-4F && Math.abs(spread.areaY.get() - 3.4641016F) < 1E-4F && spread.areaZ.get() == 0F);
        expect("with the speed as the scatter and no push", Math.abs(spread.scatter.get() - 0.8660254F) < 1E-4F && spread.velocityX.get() == 0F);
        expect("a spread that does not fit the values is held at their limit", writtenArea(new PacketParticleEvent("minecraft:flame", "", 0D, 0D, 0D, 500F, 0F, 0F, 9F, 5)) == ParticleEmitterEntry.MAX_SIZE);

        /* A looped packet is a continuous entry, and a crowd of particles is split in entries of the most one can hold */
        merger = new PacketEmitterMerger(16);
        merger.add(0, packet("minecraft:flame", 1D, 300, 0F));
        merger.add(0, packet("minecraft:flame", 1D, 300, 0F));
        merger.add(0, packet("minecraft:flame", 1D, 300, 0F));
        merger.add(8, packet("minecraft:flame", 1D, 300, 0F));
        merger.add(8, packet("minecraft:flame", 1D, 300, 0F));
        merger.add(8, packet("minecraft:flame", 1D, 300, 0F));
        form = new ParticleGroupForm();
        written = PacketEmitterWriter.write(form.emitters, merger.finish(), new double[3]);
        entries = form.emitters.entries();

        int total = 0;

        for (ParticleEmitterEntry entry : entries)
        {
            total += entry.count.get();
        }

        expect("900 particles are two entries that keep them all", entries.size() == 2 && total == 900 && entries.get(0).count.get() <= ParticleEmitterEntry.MAX_COUNT);
        expect("a looped packet is continuous with its frequency and its end", !entries.get(0).burst.get() && entries.get(0).frequency.get() == 8
            && written.get(0).continuous() && written.get(0).start() == 0 && written.get(0).last() == 8);
        expect("every entry has its own seed", entries.get(0).seed.get() != entries.get(1).seed.get());

        movingSources();
        jitter();
        severalSources();
        clusters();
        groupStreams();
        streamMerge();
        curves();
        streams();
        presets();
    }

    /** A packet that comes a tick off the rhythm is still the same emitter, and no particle is lost or made up. */
    private static void jitter()
    {
        PacketParticleEvent smoke = new PacketParticleEvent("minecraft:campfire_cosy_smoke", "", 10.5D, 64D, 3.5D, 0F, 0F, 0F, 1F, 0);
        Random random = new Random(7L);

        for (int interval : new int[] {1, 2, 5})
        {
            for (double late : new double[] {0.05D, 0.2D})
            {
                /* The packet due at a tick comes a tick late or early: ticks may then hold two packets, or none */
                List<Integer> arrivals = new ArrayList<>();
                int total = 300;

                for (int i = 0; i < total; i++)
                {
                    arrivals.add(i * interval + (random.nextDouble() < late ? (random.nextBoolean() ? 1 : -1) : 0));
                }

                arrivals.set(0, Math.max(0, arrivals.get(0)));
                Collections.sort(arrivals);

                PacketParticleSorter sorter = new PacketParticleSorter(16);

                for (int tick : arrivals)
                {
                    sorter.add(tick, smoke);
                }

                List<PacketEmitterMerger.Emitter> emitters = sorter.finish();
                int particles = 0;

                for (PacketEmitterMerger.Emitter emitter : emitters)
                {
                    particles += emitter.occurrences() * emitter.particles();
                }

                expect("a rhythm of " + interval + " with " + (int) (late * 100) + "% off by a tick is one emitter, not a stream", emitters.size() <= 2 && !sorter.hasStream());
                expect("and the particles are the same (" + interval + ", " + (int) (late * 100) + "%)", particles == total);
            }
        }

        /* What is not jitter is still told apart: a gap of several ticks, another colour, another delta */
        PacketEmitterMerger merger = new PacketEmitterMerger(16);

        for (int tick : new int[] {0, 1, 2, 3, 4, 8, 9, 10, 11})
        {
            merger.add(tick, smoke);
        }

        expect("a gap of several ticks starts another emitter", merger.finish().size() == 2);

        merger = new PacketEmitterMerger(16);

        for (int tick = 0; tick < 20; tick++)
        {
            merger.add(tick, tick % 2 == 0 ? smoke : new PacketParticleEvent("minecraft:campfire_cosy_smoke", "", 10.5D, 64D, 3.5D, 0F, 0.1F, 0F, 1F, 0));
        }

        expect("another delta is another emitter", merger.finish().size() == 2);

        /* A moving source with jitter keeps its places: one emitter, a place for each packet */
        merger = new PacketEmitterMerger(16);

        for (int i = 0; i < 100; i++)
        {
            merger.add(i + (i % 7 == 3 ? 1 : 0), packet("minecraft:smoke", 10D + i * 0.2D, 0, 0F));
        }

        List<PacketEmitterMerger.Emitter> moving = merger.finish();

        expect("a moving source with jitter is one emitter with all its places", moving.size() == 1 && moving.get(0).occurrences() == 100 && moving.get(0).path().size() == 100);
    }

    private static void movingSources()
    {
        /* A looped packet on something that moves in a line: one emitter, a path of two keys */
        PacketEmitterMerger merger = new PacketEmitterMerger(16);

        for (int tick = 0; tick < 100; tick++)
        {
            merger.add(tick, packet("minecraft:smoke", 10D + tick * 0.2D, 0, 0F));
        }

        List<PacketEmitterMerger.Emitter> emitters = merger.finish();

        expect("a packet that moves a step at a time is one emitter", emitters.size() == 1 && emitters.get(0).moving() && emitters.get(0).occurrences() == 100
            && emitters.get(0).frequency() == 1 && emitters.get(0).path().size() == 100);

        ParticleGroupForm form = new ParticleGroupForm();
        double[] anchor = PacketEmitterWriter.anchor(emitters);
        List<PacketEmitterWriter.Written> written = PacketEmitterWriter.write(form.emitters, emitters, anchor);

        expect("a straight path is two keys, relative to the anchor", written.get(0).path().size() == 2 && written.get(0).path().get(0).tick() == 0
            && written.get(0).path().get(1).tick() == 99 && Math.abs(written.get(0).path().get(1).x() - (10D + 99 * 0.2D - anchor[0])) < 1E-9);

        /* A curve keeps the keys it needs: every place is put back within the tolerance */
        merger = new PacketEmitterMerger(16);

        for (int tick = 0; tick < 60; tick++)
        {
            merger.add(tick * 2, new PacketParticleEvent("minecraft:smoke", "", 10D + 3D * Math.cos(tick * 0.05D), 64D, 10D + 3D * Math.sin(tick * 0.05D), 0F, 0F, 0F, 0F, 0));
        }

        emitters = merger.finish();
        expect("a curve at two ticks apart is one emitter with that frequency", emitters.size() == 1 && emitters.get(0).frequency() == 2);

        List<PacketPathThinner.Key> keys = PacketPathThinner.thin(emitters.get(0).path(), emitters.get(0).start(), emitters.get(0).frequency(), PacketPathThinner.TOLERANCE);
        double worst = 0D;

        for (int i = 0; i < emitters.get(0).path().size(); i++)
        {
            int tick = emitters.get(0).start() + i * emitters.get(0).frequency();
            PacketPathThinner.Key before = keys.get(0);
            PacketPathThinner.Key after = keys.get(keys.size() - 1);

            for (PacketPathThinner.Key key : keys)
            {
                if (key.tick() <= tick)
                {
                    before = key;
                }

                if (key.tick() >= tick)
                {
                    after = key;

                    break;
                }
            }

            double t = after.tick() == before.tick() ? 0D : (double) (tick - before.tick()) / (after.tick() - before.tick());
            double[] place = emitters.get(0).path().get(i);
            double dx = place[0] - (before.x() + (after.x() - before.x()) * t);
            double dz = place[2] - (before.z() + (after.z() - before.z()) * t);

            worst = Math.max(worst, Math.sqrt(dx * dx + dz * dz));
        }

        expect("a curve keeps more than its ends, and puts every place back within the tolerance", keys.size() > 2 && keys.size() < 60 && worst <= PacketPathThinner.TOLERANCE + 1E-9);

        /* Two packets of one kind in a tick are two sources: they do not make a path */
        merger = new PacketEmitterMerger(16);

        for (int tick = 0; tick < 10; tick++)
        {
            merger.add(tick, packet("minecraft:smoke", 1D + tick * 0.1D, 0, 0F));
            merger.add(tick, packet("minecraft:smoke", 30D, 0, 0F));
        }

        emitters = merger.finish();
        expect("two sources of one kind in a tick are not one path", emitters.size() >= 2 && emitters.stream().filter(PacketEmitterMerger.Emitter::continuous).count() >= 1);

        /* A jump past a step is another emitter, and nothing is lost on the way */
        merger = new PacketEmitterMerger(16);
        merger.add(0, packet("minecraft:smoke", 0D, 0, 0F));
        merger.add(1, packet("minecraft:smoke", 0.5D, 0, 0F));
        merger.add(2, packet("minecraft:smoke", 50D, 0, 0F));
        merger.add(3, packet("minecraft:smoke", 50.5D, 0, 0F));
        emitters = merger.finish();

        long made = 0L;

        for (PacketEmitterMerger.Emitter emitter : emitters)
        {
            made += (long) emitter.particles() * emitter.occurrences();
        }

        expect("a jump starts another emitter and keeps every particle", emitters.size() == 2 && made == 4L);

        /* A still looped packet has no path */
        merger = new PacketEmitterMerger(16);
        merger.add(0, packet("minecraft:smoke", 3D, 0, 0F));
        merger.add(4, packet("minecraft:smoke", 3D, 0, 0F));
        emitters = merger.finish();
        form = new ParticleGroupForm();
        written = PacketEmitterWriter.write(form.emitters, emitters, new double[3]);
        expect("a still emitter has no path", !emitters.get(0).moving() && written.get(0).path().isEmpty());
    }

    private static PacketParticleEvent at(double x, double y, double z)
    {
        return new PacketParticleEvent("minecraft:flame", "", x, y, z, 0.5F, 0.25F, 0F, 0F, 0);
    }

    private static int packetsOf(List<PacketEmitterMerger.Emitter> emitters)
    {
        int total = 0;

        for (PacketEmitterMerger.Emitter emitter : emitters)
        {
            total += emitter.copies() * emitter.occurrences();
        }

        return total;
    }

    private static void severalSources()
    {
        /* A tornado of 20 points that turn: each point is one emitter with a path, and not one emitter for each packet */
        PacketEmitterMerger merger = new PacketEmitterMerger(1024);

        for (int tick = 0; tick < 100; tick++)
        {
            for (int point = 0; point < 20; point++)
            {
                double angle = point * Math.PI * 2D / 20D + tick * 0.1D;

                merger.add(tick, at(10D + Math.cos(angle) * 3D, 64D, 10D + Math.sin(angle) * 3D));
            }
        }

        List<PacketEmitterMerger.Emitter> emitters = merger.finish();
        boolean paths = emitters.stream().allMatch((emitter) -> emitter.moving() && emitter.occurrences() == 100);

        expect("20 points that turn are 20 emitters with a path each", emitters.size() == 20 && paths && merger.slotsOf(emitters.get(0).event().kindKey()) == 20);

        PacketParticleSorter sorter = new PacketParticleSorter(1024);

        for (int tick = 0; tick < 100; tick++)
        {
            for (int point = 0; point < 20; point++)
            {
                double angle = point * Math.PI * 2D / 20D + tick * 0.1D;

                sorter.add(tick, at(10D + Math.cos(angle) * 3D, 64D, 10D + Math.sin(angle) * 3D));
            }
        }

        expect("a tornado that is 20 sources stays editable", !sorter.hasStream() && sorter.finish().size() == 20);

        /* Two sources that cross: whatever is merged, no packet is lost */
        merger = new PacketEmitterMerger(1024);

        for (int tick = 0; tick < 40; tick++)
        {
            merger.add(tick, at(10D + tick * 0.25D, 64D, 10D));
            merger.add(tick, at(20D - tick * 0.25D, 64D, 10D));
        }

        emitters = merger.finish();
        expect("two sources that cross lose no packet", packetsOf(emitters) == 80);

        /* A cloud of random points: no path to follow, so the one-shots share slots, and no particle is lost */
        Random random = new Random(7L);
        merger = new PacketEmitterMerger(1024);

        for (int tick = 0; tick < 200; tick++)
        {
            for (int point = 0; point < 10; point++)
            {
                merger.add(tick, at(random.nextDouble() * 40D, 64D + random.nextDouble() * 10D, random.nextDouble() * 40D));
            }
        }

        emitters = merger.finish();

        ParticleGroupForm form = new ParticleGroupForm();
        List<PacketEmitterWriter.Written> written = PacketEmitterWriter.write(form.emitters, emitters, PacketEmitterWriter.anchor(emitters));
        int firesTotal = 0;
        boolean ordered = true;

        for (PacketEmitterWriter.Written one : written)
        {
            firesTotal += one.fires().size();

            for (int i = 1; i < one.fires().size(); i++)
            {
                ordered &= one.fires().get(i) > one.fires().get(i - 1);
            }

            ordered &= one.fires().isEmpty() || one.fires().size() == one.path().size();
        }

        expect("a random cloud loses no packet", packetsOf(emitters) == 2000);
        expect("a random cloud of 10 a tick needs about 10 emitters, not 2000", form.emitters.entries().size() <= 20 && emitters.size() > 100);
        expect("the pool counts what the writer wrote", EmitterPool.count(emitters) == form.emitters.entries().size());
        expect("a pooled slot fires at growing ticks, one place each", ordered && firesTotal > 1500);

        /* A pooled slot is a continuous emitter that fires every tick it is on */
        ParticleEmitterEntry slot = form.emitters.entries().get(0);

        expect("a slot goes off every tick it is on", !slot.burst.get() && slot.frequency.get() == 1);

        /* The limits of the take: a cloud of 30 a tick is 30 slots; 100 sources in one tick are a heavy effect; a huge cloud too */
        sorter = new PacketParticleSorter(1024);
        random = new Random(11L);

        for (int tick = 0; tick < 50; tick++)
        {
            for (int point = 0; point < 30; point++)
            {
                sorter.add(tick, at(random.nextDouble() * 40D, 64D, random.nextDouble() * 40D));
            }
        }

        expect("a cloud of 30 a tick stays editable", !sorter.hasStream());

        sorter = new PacketParticleSorter(1024);

        for (int point = 0; point < 100; point++)
        {
            sorter.add(0, at(point * 2D, 64D, 10D));
        }

        sorter.add(1, at(500D, 64D, 10D));

        expect("100 sources at once are a heavy effect", sorter.hasStream());

        sorter = new PacketParticleSorter(1024);
        random = new Random(13L);

        for (int tick = 0; tick < 500; tick++)
        {
            for (int point = 0; point < 10; point++)
            {
                sorter.add(tick, at(random.nextDouble() * 40D, 64D, random.nextDouble() * 40D));
            }
        }

        expect("a cloud of 5000 one-shots is a stream", sorter.hasStream());
    }

    private static void clusters()
    {
        /* A fire tornado and a cloud tornado at the same place are two groups; each keeps all its emitters */
        PacketEmitterMerger merger = new PacketEmitterMerger(1024);

        for (int tick = 0; tick < 30; tick++)
        {
            for (int point = 0; point < 5; point++)
            {
                merger.add(tick, new PacketParticleEvent("minecraft:flame", "", 10D + point, 64D, 10D, 0.5F, 0F, 0F, 0F, 0));
                merger.add(tick, new PacketParticleEvent("minecraft:cloud", "", 10D + point, 64D, 10D, 0.5F, 0F, 0F, 0F, 0));
            }
        }

        List<PacketEmitterMerger.Emitter> emitters = merger.finish();
        List<EmitterClusters.Cluster> clusters = EmitterClusters.split(emitters);
        int total = 0;

        for (EmitterClusters.Cluster cluster : clusters)
        {
            total += cluster.emitters().size();
        }

        expect("two types at one place are two clusters", clusters.size() == 2 && total == emitters.size());

        /* The same type far apart is two effects; close, or a chain of near ones, is one */
        List<PacketEmitterMerger.Emitter> still = new ArrayList<>();

        for (double x : new double[] {0D, 6D, 12D, 18D})
        {
            still.add(new PacketEmitterMerger.Emitter(at(x, 64D, 0D), 1, 0, 0, 1, null));
        }

        expect("a chain of emitters 6 blocks apart is one cluster", EmitterClusters.split(still).size() == 1);

        still.add(new PacketEmitterMerger.Emitter(at(300D, 64D, 0D), 1, 5, 0, 1, null));

        List<EmitterClusters.Cluster> far = EmitterClusters.split(still);

        expect("the same type 300 blocks away is another cluster", far.size() == 2 && far.get(1).emitters().size() == 1);

        /* A moving source joins what it is near while both are on, and not what is far then */
        List<double[]> path = new ArrayList<>();

        for (int tick = 0; tick <= 50; tick++)
        {
            path.add(new double[] {0D, 64D, 50D + tick});
        }

        List<PacketEmitterMerger.Emitter> sweep = List.of(
            new PacketEmitterMerger.Emitter(at(0D, 64D, 50D), 1, 0, 1, 51, path),
            new PacketEmitterMerger.Emitter(at(0D, 64D, 100D), 1, 50, 0, 1, null),
            new PacketEmitterMerger.Emitter(at(0D, 64D, 160D), 1, 0, 0, 1, null));

        expect("a path joins the emitter it is near and not the one that is far then", EmitterClusters.split(sweep).size() == 2);

        /* Two tornados that start apart and cross for a moment are two effects; two that go side by side are one */
        List<double[]> there = new ArrayList<>();
        List<double[]> back = new ArrayList<>();
        List<double[]> beside = new ArrayList<>();

        for (int tick = 0; tick <= 100; tick++)
        {
            there.add(new double[] {tick, 64D, 0D});
            back.add(new double[] {100D - tick, 64D, 0D});
            beside.add(new double[] {tick, 64D, 3D});
        }

        PacketEmitterMerger.Emitter first = new PacketEmitterMerger.Emitter(at(0D, 64D, 0D), 1, 0, 1, 101, there);

        expect("two that cross for a moment are two clusters", EmitterClusters.split(List.of(first, new PacketEmitterMerger.Emitter(at(100D, 64D, 0D), 1, 0, 1, 101, back))).size() == 2);
        expect("two that go side by side are one cluster", EmitterClusters.split(List.of(first, new PacketEmitterMerger.Emitter(at(0D, 64D, 3D), 1, 0, 1, 101, beside))).size() == 1);

        /* Past the cap the smallest clusters are one, and no emitter is lost */
        List<PacketEmitterMerger.Emitter> many = new ArrayList<>();

        for (int i = 0; i < 40; i++)
        {
            many.add(new PacketEmitterMerger.Emitter(at(i * 100D, 64D, 0D), 1, i, 0, 1, null));
        }

        List<EmitterClusters.Cluster> capped = EmitterClusters.split(many);
        int kept = 0;

        for (EmitterClusters.Cluster cluster : capped)
        {
            kept += cluster.emitters().size();
        }

        expect("a take far past the cap makes the cap of groups and keeps every emitter", capped.size() == EmitterClusters.MAX_GROUPS && kept == 40);
    }

    private static void groupStreams()
    {
        /* A looped emitter written by the capture comes back as the packets it was: same ticks, same count, nothing approximate */
        PacketEmitterMerger merger = new PacketEmitterMerger(64);

        for (int tick = 0; tick <= 15; tick += 5)
        {
            merger.add(tick, new PacketParticleEvent("minecraft:flame", "", 3D, 64D, 4D, 0.5F, 0.25F, 0F, 0.2F, 6));
        }

        ParticleGroupForm form = new ParticleGroupForm();

        PacketEmitterWriter.write(form.emitters, merger.finish(), new double[3]);

        ParticleGroupStreams.Result result = ParticleGroupStreams.convert(form.emitters.entries(), (entry, name, tick) -> name.equals("enabled") ? (Object) (tick <= 15) : null, 100);
        ParticleStream stream = result.stream();

        expect("a looped emitter is a stream of its four packets", stream.size() == 4 && stream.get(0).tick() == 0 && stream.get(3).tick() == 15
            && stream.get(0).count() == 6 && result.approximate() == 0 && result.emitters() == 1 && !result.cut());
        expect("the place and the spread come back", Math.abs(stream.get(1).x() - 3F) < 1E-4F && Math.abs(stream.get(1).offsetX() - 0.5F) < 1E-4F
            && Math.abs(stream.get(1).speed() - 0.2F) < 1E-4F);

        /* A pooled slot, with the keys the capture writes for it: the events are the bursts, each at its own place */
        merger = new PacketEmitterMerger(64);
        merger.add(2, at(1D, 64D, 1D));
        merger.add(2, at(30D, 64D, 30D));
        merger.add(7, at(5D, 64D, 5D));
        merger.add(7, at(40D, 64D, 40D));

        form = new ParticleGroupForm();

        List<PacketEmitterWriter.Written> written = PacketEmitterWriter.write(form.emitters, merger.finish(), new double[3]);
        Map<String, List<PacketPathThinner.Key>> places = new HashMap<>();

        for (PacketEmitterWriter.Written one : written)
        {
            places.put(one.id(), one.path());
        }

        ParticleGroupStreams.Result pooled = ParticleGroupStreams.convert(form.emitters.entries(), (entry, name, tick) ->
        {
            List<PacketPathThinner.Key> keys = places.get(entry.getId());
            boolean slot = keys != null && keys.size() > 1;

            if (name.equals("enabled") && slot)
            {
                return (Object) (tick == 2 || tick == 7);
            }

            if (slot && name.startsWith("offset_"))
            {
                PacketPathThinner.Key key = tick < 7 ? keys.get(0) : keys.get(1);

                return (float) (name.equals("offset_x") ? key.x() : name.equals("offset_y") ? key.y() : key.z());
            }

            return null;
        }, 20);

        expect("two pooled slots are four events", pooled.stream().size() == 4 && pooled.approximate() == 0 && pooled.emitters() == 2);

        /* What is not a packet is read as the nearest one, and told */
        ParticleEmitterEntry box = form.emitters.addEntry();

        box.shape.set(VanillaParticleForm.SHAPE_BOX);
        box.areaX.set(2F);
        box.areaY.set(1F);
        box.areaZ.set(2F);
        box.burst.set(true);
        box.start.set(3);
        box.count.set(10);

        ParticleGroupStreams.Result rough = ParticleGroupStreams.convert(List.of(box), (entry, name, tick) -> null, 20);

        expect("a box is an approximate emitter and still gives its particles", rough.approximate() == 1 && rough.stream().size() == 1 && rough.stream().get(0).count() == 10
            && rough.stream().get(0).tick() == 3);

        /* Particles that all go one way are one packet for each */
        ParticleEmitterEntry push = form.emitters.addEntry();

        push.burst.set(true);
        push.start.set(1);
        push.count.set(3);
        push.velocityY.set(0.5F);
        push.shape.set(VanillaParticleForm.SHAPE_POINT);
        push.areaX.set(0F);
        push.areaY.set(0F);
        push.areaZ.set(0F);
        push.scatter.set(0F);
        push.radius.set(0F);
        push.chance.set(1F);

        ParticleGroupStreams.Result pushed = ParticleGroupStreams.convert(List.of(push), (entry, name, tick) -> null, 20);

        expect("three particles with one push are three packets", pushed.stream().size() == 3 && pushed.approximate() == 0 && pushed.stream().get(0).count() == 0
            && pushed.stream().get(0).offsetY() == 0.5F && pushed.stream().get(0).speed() == 1F);
    }

    private static void streamMerge()
    {
        List<ParticleStream.Event> from = new ArrayList<>();

        for (int tick = 0; tick < 10; tick++)
        {
            from.add(new ParticleStream.Event(tick, tick % 2, 1F, 2F, 3F, 0.5F, 0F, 0F, 0.1F, 4));
        }

        ParticleStream source = ParticleStream.of(List.of(new ParticleStream.Kind("minecraft:flame", ""), new ParticleStream.Kind("minecraft:cloud", "")), from);
        ParticleStream target = ParticleStream.of(List.of(new ParticleStream.Kind("minecraft:cloud", "")), List.of(new ParticleStream.Event(5, 0, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0)));
        ParticleStreamMerge.Result moved = ParticleStreamMerge.transfer(source, (index) -> true, target, 3, 10F, 20F, 30F, true);

        expect("every event of the source moved, in the kinds of the target and a new one", moved.moved() == 10 && moved.stayed() == 0 && moved.merged().size() == 11
            && moved.merged().kinds().size() == 2 && moved.merged().kinds().get(0).particle().equals("minecraft:cloud"));
        expect("ticks and places move by the difference", moved.merged().firstTick() == 3 && moved.merged().lastTick() == 12 && moved.merged().get(0).tick() == 3
            && Math.abs(moved.merged().get(0).x() - 11F) < 1E-4F && Math.abs(moved.merged().get(0).z() - 33F) < 1E-4F);
        expect("a move leaves nothing in the source", moved.rest().size() == 0 && moved.rest().kinds().isEmpty());

        ParticleStreamMerge.Result copied = ParticleStreamMerge.transfer(source, (index) -> index < 4, target, -2, 0F, 0F, 0F, false);

        expect("a copy keeps the source whole", copied.rest() == source && copied.moved() == 2 && copied.stayed() == 2);
        expect("an event whose tick would be before 0 stays", copied.merged().size() == 3);
    }

    private static void curves()
    {
        /* A circle: the smooth keys are fewer than the straight ones, and every place is put back within the tolerance by the engine's formula */
        List<double[]> circle = new ArrayList<>();

        for (int i = 0; i < 600; i++)
        {
            double angle = i * Math.PI * 2D / 120D;

            circle.add(new double[] {10D + Math.cos(angle) * 3D, 64D, 10D + Math.sin(angle) * 3D});
        }

        List<PacketPathThinner.Key> straight = PacketPathThinner.thin(circle, 0, 1, PacketPathThinner.TOLERANCE);
        List<PacketPathThinner.Key> smooth = PacketPathThinner.thinSmooth(circle, 0, 1, PacketPathThinner.TOLERANCE, straight.size());

        expect("a circle has fewer smooth keys than straight ones", smooth != null && smooth.size() < straight.size());

        double worst = 0D;

        for (int k = 0; smooth != null && k + 1 < smooth.size(); k++)
        {
            PacketPathThinner.Key a = smooth.get(k);
            PacketPathThinner.Key b = smooth.get(k + 1);
            PacketPathThinner.Key before = k > 0 ? smooth.get(k - 1) : a;
            PacketPathThinner.Key after = k + 2 < smooth.size() ? smooth.get(k + 2) : b;

            for (int tick = a.tick() + 1; tick < b.tick(); tick++)
            {
                double x = (double) (tick - a.tick()) / (b.tick() - a.tick());
                double dx = circle.get(tick)[0] - Lerps.cubicHermite(before.x(), a.x(), b.x(), after.x(), x);
                double dz = circle.get(tick)[2] - Lerps.cubicHermite(before.z(), a.z(), b.z(), after.z(), x);
                double dy = circle.get(tick)[1] - Lerps.cubicHermite(before.y(), a.y(), b.y(), after.y(), x);

                worst = Math.max(worst, Math.sqrt(dx * dx + dy * dy + dz * dz));
            }
        }

        expect("the smooth keys put every place back within the tolerance", smooth != null && worst <= PacketPathThinner.TOLERANCE + 1E-9);

        /* A straight path needs no curve, and a path of noise is not worth one */
        List<double[]> line = new ArrayList<>();
        Random noise = new Random(3L);
        List<double[]> noisy = new ArrayList<>();

        for (int i = 0; i < 200; i++)
        {
            line.add(new double[] {i * 0.2D, 64D, 10D});
            noisy.add(new double[] {noise.nextDouble() * 10D, 64D, noise.nextDouble() * 10D});
        }

        expect("a straight path is not smooth", PacketPathThinner.thinSmooth(line, 0, 1, PacketPathThinner.TOLERANCE, PacketPathThinner.thin(line, 0, 1, PacketPathThinner.TOLERANCE).size()) == null);
        expect("a path of noise is not smooth", PacketPathThinner.thinSmooth(noisy, 0, 1, PacketPathThinner.TOLERANCE, PacketPathThinner.thin(noisy, 0, 1, PacketPathThinner.TOLERANCE).size()) == null);

        /* The writer keeps the smooth keys for the circle, and says so */
        PacketEmitterMerger merger = new PacketEmitterMerger(64);

        for (int i = 0; i < circle.size(); i++)
        {
            merger.add(i, at(circle.get(i)[0], circle.get(i)[1], circle.get(i)[2]));
        }

        ParticleGroupForm form = new ParticleGroupForm();
        List<PacketEmitterWriter.Written> written = PacketEmitterWriter.write(form.emitters, merger.finish(), new double[3]);

        expect("a circle is written with smooth keys", written.size() == 1 && written.get(0).smooth() && written.get(0).path().size() == smooth.size());

        /* A saved emitter has only what is not the default, and reads back the same */
        ParticleEmitterEntry entry = form.emitters.addEntry();

        entry.particle.set("minecraft:smoke");
        entry.count.set(9);
        entry.offsetY.set(2.5F);

        MapType data = (MapType) entry.toData();
        ParticleEmitterEntry back = new ParticleEmitterEntry("e9");

        back.fromData(data);
        expect("an emitter writes only the values that are not the default", data.size() == 3 && data.has("count") && data.has("particle") && data.has("offset_y"));
        expect("and reads back the same, with the others at the default", back.particle.get().equals("minecraft:smoke") && back.count.get() == 9
            && back.offsetY.get() == 2.5F && back.frequency.get() == 4 && back.shape.get() == VanillaParticleForm.SHAPE_BOX);
    }

    private static void streams()
    {
        /* A stream is read back as it was written: ticks, places, kinds, the push of a packet, and nothing else */
        List<ParticleStream.Kind> kinds = List.of(new ParticleStream.Kind("minecraft:flame", ""), new ParticleStream.Kind("minecraft:dust", "{\"color\":[1,0,0,1]}"));
        ParticleStream stream = ParticleStream.of(kinds, List.of(
            new ParticleStream.Event(30, 1, 1.5F, -2.25F, 3F, 0.5F, 0F, 0.25F, 0.1F, 7),
            new ParticleStream.Event(10, 0, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0),
            new ParticleStream.Event(10, 0, 100.123F, 64F, -100F, 0F, 0F, 0F, 0F, 3)));
        ParticleStream read = ParticleStream.parse(stream.toText());

        expect("a stream keeps its events in the order of their ticks", read.size() == 3 && read.get(0).tick() == 10 && read.get(2).tick() == 30 && read.firstTick() == 10 && read.lastTick() == 30);
        expect("and its kinds", read.kinds().equals(kinds) && read.countOf(0) == 2);
        expect("and the place of each event, to a thousandth of a block", Math.abs(read.get(1).x() - 100.123F) < 1F / 1024F && read.get(2).y() == -2.25F);
        expect("and the push of a packet that has one", read.get(2).offsetX() == 0.5F && read.get(2).speed() == 0.1F && read.get(2).count() == 7 && read.get(0).speed() == 0F);
        expect("it finds the first event of a tick", read.firstAt(10) == 0 && read.firstAt(11) == 2 && read.firstAt(31) == 3);
        expect("a text that is not a stream is an empty one", ParticleStream.parse("not a stream").size() == 0 && ParticleStream.parse("").size() == 0 && ParticleStream.empty().toText().isEmpty());

        /* A looped command on a cart stays editable; a plugin that draws many points in each tick is a stream, and no particle is lost */
        PacketParticleSorter sorter = new PacketParticleSorter(1024);
        long said = 0L;

        for (int tick = 0; tick < 200; tick++)
        {
            sorter.add(tick, packet("minecraft:smoke", 10D + tick * 0.2D, 0, 0F));
            said += 1L;

            for (int point = 0; point < 50; point++)
            {
                double angle = tick * 0.3D + point * 0.4D;
                PacketParticleEvent event = new PacketParticleEvent("minecraft:flame", "", 50D + Math.cos(angle) * (1D + point * 0.1D), 64D + point * 0.2D, 50D + Math.sin(angle) * (1D + point * 0.1D), 0F, 0F, 0F, 0F, 0);

                expect("a packet of the tornado is kept", sorter.add(tick, event));
                said += 1L;
            }
        }

        List<PacketEmitterMerger.Emitter> editable = sorter.finish();
        PacketParticleSorter.Plan plan = sorter.plan();
        ParticleStream tornado = plan.streams().isEmpty() ? ParticleStream.empty() : plan.streams().get(0).stream();
        long made = 0L;

        for (PacketEmitterMerger.Emitter emitter : editable)
        {
            made += (long) emitter.particles() * emitter.occurrences();
        }

        for (int i = 0; i < tornado.size(); i++)
        {
            made += tornado.get(i).particles();
        }

        expect("the tornado is a stream, with every one of its packets", plan.streams().size() == 1 && tornado.size() == 200 * 50 && tornado.kinds().size() == 1
            && tornado.kinds().get(0).particle().equals("minecraft:flame"));
        expect("the trail of the cart is one editable emitter", editable.size() == 1 && editable.get(0).moving() && editable.get(0).event().particle().equals("minecraft:smoke"));
        expect("no particle is lost between the emitters and the stream", made == said);
        expect("a stream of ten thousand events is small", tornado.toText().length() < 200_000);
        System.out.println("A stream of " + tornado.size() + " events is a text of " + tornado.toText().length() + " characters");

        /* A big effect and a small one of the same type, far apart: the big one is a stream and the small one stays editable */
        sorter = new PacketParticleSorter(1024);
        long all = 0L;

        for (int tick = 0; tick < 100; tick++)
        {
            for (int point = 0; point < 100; point++)
            {
                double angle = tick * 0.05D + point * 0.0628D;

                sorter.add(tick, new PacketParticleEvent("minecraft:flame", "", 500D + Math.cos(angle) * 3D, 64D + point * 0.1D, 500D + Math.sin(angle) * 3D, 0F, 0F, 0F, 0F, 0));
                all += 1L;
            }

            sorter.add(tick, packet("minecraft:flame", 10D + (tick % 2) * 0.5D, 0, 0F));
            all += 1L;
        }

        plan = sorter.plan();

        long inGroups = 0L;
        long inStreams = 0L;

        for (EmitterClusters.Cluster cluster : plan.groups())
        {
            for (PacketEmitterMerger.Emitter emitter : cluster.emitters())
            {
                inGroups += (long) emitter.copies() * emitter.occurrences();
            }
        }

        for (PacketParticleSorter.StreamPart part : plan.streams())
        {
            inStreams += part.stream().size();
        }

        expect("a big and a small effect of one type are a stream and a group", plan.streams().size() == 1 && plan.groups().size() == 1);
        expect("the stream of the big one holds only its packets", inStreams == 100 * 100 && plan.streams().get(0).particle().equals("minecraft:flame"));
        expect("no packet is lost between the group and the stream", inGroups + inStreams == all);

        /* Parts of a stream: two effects far apart are two parts; one leaves the stream and the kind that no event uses goes with it */
        List<ParticleStream.Kind> twoKinds = List.of(new ParticleStream.Kind("minecraft:flame", ""), new ParticleStream.Kind("minecraft:cloud", ""));
        List<ParticleStream.Event> pairs = new ArrayList<>();

        for (int tick = 0; tick < 40; tick++)
        {
            for (int point = 0; point < 5; point++)
            {
                pairs.add(new ParticleStream.Event(tick, 0, 1F + point, 0F, 0F, 0F, 0F, 0F, 0F, 0));
                pairs.add(new ParticleStream.Event(tick, 1, 400F + point, 0F, 0F, 0F, 0F, 0F, 0F, 0));
            }
        }

        ParticleStream mixedStream = ParticleStream.of(twoKinds, pairs);
        ParticleStreamParts split = ParticleStreamParts.of(mixedStream, (type) -> true, 0, 0);
        int owned = 0;

        for (int i = 0; i < mixedStream.size(); i++)
        {
            owned += split.ownerOf(i) >= 0 ? 1 : 0;
        }

        expect("a stream of two effects far apart has two parts, with every event", split.parts().size() == 2 && owned == mixedStream.size()
            && split.parts().get(0).events() == 200 && split.parts().get(1).events() == 200);

        ParticleStream rest = mixedStream.without((index) -> split.ownerOf(index) == 1);

        expect("taking one part leaves the other and drops the kind nobody uses", rest.size() == 200 && rest.kinds().size() == 1
            && rest.kinds().get(0).particle().equals(mixedStream.kinds().get(mixedStream.get(0).kind()).particle()) == (split.parts().get(0).particle().equals(rest.kinds().get(0).particle())));

        ParticleStreamBridge.Plan onlyOne = ParticleStreamBridge.plan(mixedStream, (type) -> true, 0, 0, 0, 1024, (index) -> split.ownerOf(index) == 0);

        expect("the emitters of a part have only the packets of that part", onlyOne.packets() == 200 && onlyOne.refused() == 0);

        /* A few sources are not a heavy effect */
        sorter = new PacketParticleSorter(1024);

        for (int source = 0; source < 10; source++)
        {
            sorter.add(0, packet("minecraft:flame", 5D + source * 3D, 0, 0F));
        }

        expect("ten sources of one kind are not a stream", !sorter.hasStream() && sorter.finish().size() == 10);

        /* The bridge makes emitters of what plays: the types, the range and the shift of the stream, under the limit of a group */
        List<ParticleStream.Kind> two = List.of(new ParticleStream.Kind("minecraft:smoke", ""), new ParticleStream.Kind("minecraft:flame", ""));
        List<ParticleStream.Event> events = new ArrayList<>();

        for (int tick = 0; tick < 100; tick++)
        {
            events.add(new ParticleStream.Event(tick, 0, tick * 0.2F, 0F, 0F, 0F, 0F, 0F, 0F, 0));
        }

        for (int point = 0; point < 12; point++)
        {
            events.add(new ParticleStream.Event(50, 1, point * 3F, 0F, 0F, 0F, 0F, 0F, 0F, 0));
        }

        ParticleStream mixed = ParticleStream.of(two, events);
        ParticleStreamBridge.Plan smoke = ParticleStreamBridge.plan(mixed, (particle) -> particle.equals("minecraft:smoke"), 0, 0, 0, 1024);

        expect("the smoke of a trail is one moving emitter", smoke.emitters().size() == 1 && smoke.emitters().get(0).moving() && smoke.packets() == 100 && smoke.refused() == 0 && !smoke.big());

        ParticleStreamBridge.Plan cut = ParticleStreamBridge.plan(mixed, (particle) -> particle.equals("minecraft:smoke"), 10, 20, 39, 1024);

        expect("a range and a shift keep the ticks it plays at", cut.packets() == 20 && cut.emitters().get(0).start() == 30 && cut.emitters().get(0).last() == 49);

        ParticleStreamBridge.Plan flames = ParticleStreamBridge.plan(mixed, (particle) -> particle.equals("minecraft:flame"), 0, 0, 0, 5);

        expect("what does not fit in the emitters of a group is counted", flames.emitters().size() == 5 && flames.refused() == 7 && flames.packets() == 12);
        expect("a shift that puts a packet before the start leaves it out", ParticleStreamBridge.plan(mixed, (particle) -> true, -60, 0, 0, 1024).packets() == 40);
    }

    private static void presets()
    {
        try
        {
            presetsChecked();
        }
        catch (Exception exception)
        {
            throw new IllegalStateException(exception);
        }
    }

    private static void presetsChecked() throws Exception
    {
        String full = "{\"format\":1,\"category\":\"animals\",\"name\":\"Love\",\"translation\":\"bbs.particle_presets.love\",\"emitters\":["
            + "{\"particle\":\"minecraft:heart\",\"arguments\":\"\",\"burst\":true,\"count\":7,\"frequency\":2,\"chance\":0.5,\"start\":3,\"shape\":\"sphere\","
            + "\"radius\":1.5,\"area\":[1,2,3],\"offset\":[0,0.5,0],\"velocity\":[0,0.1,0],\"scatter\":0.2,"
            + "\"tracks\":{\"offset_y\":[{\"tick\":0,\"value\":0.5},{\"tick\":10,\"value\":2}]}}]}";
        ParticlePreset preset = ParticlePresetFiles.parse(full).result().orElse(null);

        expect("a preset is read from its JSON", preset != null && preset.category().equals("animals") && preset.name().equals("Love") && preset.emitters().size() == 1);

        ParticlePreset.Emitter heart = preset.emitters().get(0);

        expect("with the values of its emitter", heart.burst() && heart.count() == 7 && heart.frequency() == 2 && heart.chance() == 0.5F && heart.start() == 3
            && heart.shape() == ParticlePreset.Shape.SPHERE && heart.area().equals(new ParticlePreset.Vec(1F, 2F, 3F)) && heart.offset().y() == 0.5F);
        expect("and its tracks", heart.tracks().get("offset_y").size() == 2 && heart.tracks().get("offset_y").get(1).tick() == 10);

        ParticlePreset minimal = ParticlePresetFiles.parse("{\"format\":1,\"emitters\":[{\"particle\":\"flame\"}]}").result().orElse(null);

        expect("what is left out takes the values of a new emitter", minimal != null && minimal.emitters().get(0).count() == 5 && minimal.emitters().get(0).frequency() == 4
            && minimal.emitters().get(0).shape() == ParticlePreset.Shape.BOX && minimal.emitters().get(0).area().x() == 0.5F && minimal.emitters().get(0).tracks().isEmpty());
        expect("and they are the ones of an emitter of a group", new ParticleEmitterEntry("e1").count.get() == 5 && new ParticleEmitterEntry("e1").frequency.get() == 4
            && new ParticleEmitterEntry("e1").shape.get() == VanillaParticleForm.SHAPE_BOX && new ParticleEmitterEntry("e1").areaX.get() == 0.5F && new ParticleEmitterEntry("e1").radius.get() == 0.5F);

        String[] wrong = {
            "{\"format\":1,\"emitters\":[{\"particle\":\"Not A Particle\"}]}",
            "{\"format\":1,\"emitters\":[{\"particle\":\"flame\",\"count\":9999}]}",
            "{\"format\":1,\"emitters\":[{\"particle\":\"flame\",\"area\":[1,2]}]}",
            "{\"format\":1,\"emitters\":[{\"particle\":\"flame\",\"shape\":\"cube\"}]}",
            "{\"format\":1,\"emitters\":[{\"particle\":\"flame\",\"tracks\":{\"particle\":[]}}]}",
            "{\"format\":1,\"emitters\":[{\"particle\":\"flame\",\"tracks\":{\"count\":[{\"tick\":5,\"value\":1},{\"tick\":2,\"value\":1}]}}]}",
            "{\"format\":1,\"emitters\":[]}",
            "{\"format\":2,\"emitters\":[{\"particle\":\"flame\"}]}",
            "{\"emitters\":[{\"particle\":\"flame\"}]}",
            "{not json"
        };

        for (int i = 0; i < wrong.length; i++)
        {
            expect("a preset that is wrong is refused with a reason (" + i + ")", ParticlePresetFiles.parse(wrong[i]).error().isPresent());
        }

        expect("a preset is read back as it was written", ParticlePresetFiles.parse(ParticlePresetFiles.write(preset)).result().orElse(null).equals(preset));

        ParticleGroupForm form = new ParticleGroupForm();
        List<ParticleEmitterEntry> added = ParticlePresetEntries.addTo(form.emitters, preset);

        expect("a group takes the emitters of a preset with their values", added.size() == 1 && added.get(0).particle.get().equals("minecraft:heart") && added.get(0).burst.get()
            && added.get(0).shape.get() == VanillaParticleForm.SHAPE_SPHERE && added.get(0).areaZ.get() == 3F && added.get(0).offsetY.get() == 0.5F);
        expect("and gives them back", ParticlePresetEntries.read(added.get(0), heart.tracks()).equals(heart));
        expect("a particle with no namespace is the game's", ParticlePresetEntries.addTo(form.emitters, minimal).get(0).particle.get().equals("minecraft:flame"));

        Path folder = Files.createTempDirectory("bbs-presets");

        try
        {
            ParticlePresetFiles.save(folder, "Animals/Love", preset);
            Files.writeString(folder.resolve("flame.json"), "{\"format\":1,\"emitters\":[{\"particle\":\"flame\"}]}");
            Files.writeString(folder.resolve("broken.json"), "{\"format\":1,\"emitters\":[{\"particle\":\"flame\",\"count\":-1}]}");
            Files.writeString(folder.resolve("notes.txt"), "not a preset");

            ParticlePresetFiles.Loaded loaded = ParticlePresetFiles.readFolder(folder);

            expect("a folder gives the presets by the path of their file, in lower case", loaded.presets().keySet().equals(Set.of("flame", "animals/love")));
            expect("a file that is wrong is told, and does not stop the others", loaded.problems().size() == 1 && loaded.problems().get(0).startsWith("broken: "));
            expect("a folder that is not there holds nothing", ParticlePresetFiles.readFolder(folder.resolve("nothing")).presets().isEmpty());

            boolean refused = false;

            try
            {
                ParticlePresetFiles.save(folder, "../outside", preset);
            }
            catch (IOException exception)
            {
                refused = true;
            }

            expect("an id cannot leave the folder", refused);

            recording(folder);
        }
        finally
        {
            try (Stream<Path> files = Files.walk(folder))
            {
                files.sorted(Comparator.reverseOrder()).forEach((file) -> file.toFile().delete());
            }
        }
    }

    /** Record event: the keys relative to the first, the id of a name, and a preset that is written and read back with its tracks. */
    private static void recording(Path folder) throws Exception
    {
        Map<String, List<ParticlePreset.Key>> absolute = new LinkedHashMap<>();

        absolute.put("offset_y", List.of(new ParticlePreset.Key(50, 2D), new ParticlePreset.Key(40, 1D)));
        absolute.put("count", List.of(new ParticlePreset.Key(45, 8D)));
        absolute.put("radius", List.of());

        Map<String, List<ParticlePreset.Key>> relative = ParticlePresetRecorder.relative(absolute);

        expect("the first key of all the tracks is tick 0", relative.get("offset_y").get(0).tick() == 0 && relative.get("count").get(0).tick() == 5);
        expect("the keys keep their order and their distance", relative.get("offset_y").get(1).tick() == 10 && relative.get("offset_y").get(1).value() == 2D);
        expect("a track with no keys is left out", !relative.containsKey("radius") && relative.size() == 2);

        List<Map<String, List<ParticlePreset.Key>>> two = ParticlePresetRecorder.relativeAll(List.of(
            Map.of("count", List.of(new ParticlePreset.Key(30, 1D))), Map.of("count", List.of(new ParticlePreset.Key(20, 1D)))));

        expect("several emitters share the first key", two.get(0).get("count").get(0).tick() == 10 && two.get(1).get("count").get(0).tick() == 0);
        expect("no keys at all gives no tracks", ParticlePresetRecorder.relative(Map.of()).isEmpty());

        expect("a name is an id of lower case and underscores", ParticlePresetRecorder.idOf("  My Big  Boom! 2 ").equals("my_big_boom_2"));
        expect("a name with no letter or digit has the fallback id", ParticlePresetRecorder.idOf("!!!").equals(ParticlePresetRecorder.FALLBACK_ID));
        expect("a taken id gets the first free number", ParticlePresetRecorder.freeId("boom", (id) -> id.equals("boom") || id.equals("boom_2")).equals("boom_3"));
        expect("a free id is kept", ParticlePresetRecorder.freeId("boom", (id) -> false).equals("boom"));

        ParticlePreset.Emitter emitter = new ParticlePreset.Emitter("minecraft:flame", "", false, 5, 4, 1F, 0, false, ParticlePreset.Shape.BOX, 0.5F,
            new ParticlePreset.Vec(0.5F, 0.5F, 0.5F), ParticlePreset.Vec.ZERO, ParticlePreset.Vec.ZERO, 0F, relative);
        ParticlePreset recorded = ParticlePresetRecorder.build(" mine ", " My Boom ", List.of(emitter));

        expect("a recorded preset has the name as typed and no translation", recorded.name().equals("My Boom") && recorded.category().equals("mine") && recorded.translation().isEmpty());

        ParticlePresetFiles.save(folder, ParticlePresetRecorder.idOf("My Boom"), recorded);

        ParticlePreset back = ParticlePresetFiles.readFolder(folder).presets().get("my_boom");

        expect("a recorded preset is read back with its tracks", back != null && back.emitters().get(0).tracks().equals(relative));
    }

    private static float writtenArea(PacketParticleEvent event)
    {
        ParticleGroupForm form = new ParticleGroupForm();
        PacketEmitterMerger merger = new PacketEmitterMerger(4);

        merger.add(0, event);
        PacketEmitterWriter.write(form.emitters, merger.finish(), new double[3]);

        return form.emitters.entries().get(0).areaX.get();
    }

    private static ParticleEffectsSettings settings(boolean burst, int count, boolean own, float offsetY)
    {
        return new ParticleEffectsSettings("minecraft:flame", "", burst, count, 4, 1F, own, VanillaParticleForm.SHAPE_SPHERE, 2F, 3F, 3F, 3F,
            0F, offsetY, 0F, 0F, 0F, 0F, 0F, 0);
    }

    private static ParticleEmitterSpec spec(boolean burst, int count, int frequency, float chance, int start)
    {
        return new ParticleEmitterSpec("minecraft:flame", "", VanillaParticleForm.SHAPE_BOX, 1F, false, 1F, 0.5F, 2F,
            0F, 0.1F, 0F, 0F, 0.05F, 0F, burst, count, frequency, chance, start, 99L);
    }

    private static void expect(String name, boolean condition)
    {
        if (!condition)
        {
            failures += 1;
            System.out.println("FAILED: " + name);
        }
    }
}
