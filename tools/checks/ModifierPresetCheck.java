import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierNames;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.presets.ModifierFoldRoles;
import mchorse.bbs_mod.modifiers.presets.ModifierPreset;
import mchorse.bbs_mod.modifiers.presets.ModifierPresetGaps;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.values.ui.ValueEditorLayout;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.presets.PresetInspection;
import mchorse.bbs_mod.utils.presets.PresetInspector;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Presets of modifiers in the domain: what a capture keeps (modifiers in stack order, folders, keys, expressions, folds), what an apply
 * does (new ids, renamed tracks, folder merge, anchors, filter by kind of stack, one change per value) and that two applies are
 * independent copies. Nothing here needs the client.
 */
@SuppressWarnings("unchecked")
public class ModifierPresetCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static Modifier shake(String id)
    {
        Modifier modifier = ModifierRegistry.INSTANCE.create(Link.create("bbs:shake"));

        modifier.instanceId.set(id);

        return modifier;
    }

    private static void key(ModifierKeyframeMaps maps, String id, String param, float tick, float value)
    {
        KeyframeChannel<Float> channel = (KeyframeChannel<Float>) maps.getOrCreate(ModifierKeyframePaths.path(id, param), KeyframeFactories.FLOAT);

        channel.insert(tick, value);
    }

    private static int channelsOf(ModifierKeyframeMaps maps, String id)
    {
        int[] count = {0};

        maps.forEachPath((path) ->
        {
            if (path.startsWith(ModifierKeyframePaths.instancePrefix(id)))
            {
                count[0] += 1;
            }
        });

        return count[0];
    }

    private static int notifications(ModifierStack stack, ModifierKeyframeMaps maps, Runnable action)
    {
        int[] count = {0, 0};

        stack.postCallback((value, flag) -> count[0] += 1);
        maps.postCallback((value, flag) -> count[1] += 1);
        action.run();

        return count[0] * 10 + count[1];
    }

    /** A source with two modifiers in a folder and a third out of it, with keys, an expression and folds. */
    private static final class Source
    {
        final ModifierStack stack = new ModifierStack("source", ModifierStackKind.FORM);
        final ModifierFolders folders = new ModifierFolders("folders");
        final ModifierKeyframeMaps maps = new ModifierKeyframeMaps("maps");
        final ValueEditorLayout layout = new ValueEditorLayout("layout");
        final Modifier first = shake("old-1");
        final Modifier second = shake("old-2");
        final Modifier third = shake("old-3");

        Source()
        {
            this.first.group.set("Group");
            this.second.group.set("Group");
            ModifierNames.set(this.first, "en_us", "First");
            this.second.runsAfter.set("old-1");
            this.second.runsBefore.set("old-3");
            this.third.runsAfter.set("old-2");
            this.stack.addModifier(this.first);
            this.stack.addModifier(this.second);
            this.stack.addModifier(this.third);
            this.folders.put(new ModifierFolders.Folder("Group", 5, true, false, "old-3", "old-0", ModifierFamily.MODIFIER));
            key(this.maps, "old-1", "amount", 0F, 1F);
            key(this.maps, "old-1", "amount", 10F, 4F);
            key(this.maps, "old-2", "speed", 5F, 2F);
            key(this.maps, "old-3", "amount", 1F, 9F);
            this.maps.setExpression(ModifierKeyframePaths.path("old-1", "speed"), "16 + 2");
            this.layout.setModifierTrackFolded(ModifiersConstants.modifierTrackFoldKey("old-1"), true);
            this.layout.setModifierTrackFolded(ModifiersConstants.modifierSubgroupFoldKey("old-1", "masks"), false);
            this.layout.setModifierTrackFolded(ModifiersConstants.modifierTrackFoldKey("old-3"), true);
        }

        MapType capture(Modifier... chosen)
        {
            return ModifierPreset.capture(this.stack, List.of(chosen), this.folders, this.maps, this.layout);
        }
    }

    private static final class Target
    {
        final ModifierStack stack = new ModifierStack("target", ModifierStackKind.FORM);
        final ModifierFolders folders = new ModifierFolders("folders");
        final ModifierKeyframeMaps maps = new ModifierKeyframeMaps("maps");
        final ValueEditorLayout layout = new ValueEditorLayout("layout");

        ModifierPreset.Result apply(MapType preset, int index)
        {
            return ModifierPreset.apply(preset, this.stack, index, this.folders, this.maps, this.layout);
        }
    }

    private static void checkCapture()
    {
        Source source = new Source();
        MapType preset = source.capture(source.second, source.first);

        check(ModifierPreset.kindOf(preset).equals("form"), "the kind of the stack is kept");
        check(preset.getList("modifiers").size() == 2, "the chosen modifiers are kept, the others are not");
        check(preset.getList("modifiers").get(0).asMap().getString("instance_id").equals("old-1"), "they are in the order of the stack, whatever the order chosen");
        check(preset.getList("folders").size() == 1, "only the folder the chosen modifiers name is kept");
        check(preset.getMap("channels").keys().size() == 2, "the keys of the chosen modifiers are kept, not the ones of the third");
        check(preset.getMap("expressions").keys().size() == 1, "the field expression is kept");
        check(preset.getMap("folds").keys().size() == 2, "the folds of the chosen modifiers are kept, not the one of the third");

        try
        {
            String json = DataToString.toString(preset, true);

            check(json.length() > 10 && DataToString.mapFromString(json).getList("modifiers").size() == 2, "the preset is written as the json file the presets use and read back");
        }
        catch (Exception e)
        {
            e.printStackTrace();
            check(false, "the preset is written as the json file the presets use (" + e + ")");
        }

        PresetInspection summary = PresetInspector.inspect("modifiers", preset);

        check(summary.kind == PresetInspection.Kind.MODIFIERS && summary.modifiers.size() == 2, "the window lists the two modifiers, not the parts of the file");
        check(summary.modifiers.get(0).type().equals("bbs:shake") && summary.modifiers.get(0).folder().equals("Group") && summary.modifiers.get(0).tracks() == 1, "each with its type, folder and tracks with keys");
        check(summary.totalKeyframes == 2 && summary.foldedTracks == 1, "and the tracks with keys and the folded ones are counted (" + summary.totalKeyframes + ", " + summary.foldedTracks + ")");
        check(PresetInspector.inspect("keyframes", preset).kind != PresetInspection.Kind.MODIFIERS, "only the folder of modifiers is read this way");
        check(summary.source.equals("form"), "the summary says the kind of stack the preset was saved from");
        check(summary.modifiers.get(0).names().get("en_us") != null && summary.modifiers.get(1).names().isEmpty(), "and the name the user gave a modifier in each language, none when it has none");

        MapType again = DataToString.mapFromString(DataToString.toString(preset));

        check(DataToString.toString(again).equals(DataToString.toString(preset)), "the data survives being written as text");
    }

    private static void checkApply()
    {
        Source source = new Source();
        MapType preset = DataToString.mapFromString(DataToString.toString(source.capture(source.first, source.second)));
        Target target = new Target();
        ModifierPreset.Result result = target.apply(preset, -1);

        check(result.added().size() == 2 && result.skipped().isEmpty(), "both modifiers went in");
        check(target.stack.size() == 2, "the stack holds them");

        Modifier a = target.stack.getAllTyped().get(0);
        Modifier b = target.stack.getAllTyped().get(1);

        check(!a.instanceId.get().equals("old-1") && !b.instanceId.get().equals("old-2") && !a.instanceId.get().equals(b.instanceId.get()), "each one has a new id");
        check(ModifierNames.get(a, "en_us").equals("First") && a.group.get().equals("Group"), "the name and the folder are kept");
        check(b.runsAfter.get().equals(a.instanceId.get()), "an anchor that points at a modifier that came along follows its new id");
        check(b.runsBefore.get().isEmpty(), "an anchor that points at one that did not come is let go");

        ModifierFolders.Folder folder = target.folders.find("Group");

        check(folder != null && folder.color() == 5 && folder.locked() && folder.runsBefore().isEmpty() && folder.runsAfter().isEmpty(), "the folder is made with its look and no anchors");
        check(channelsOf(target.maps, "old-1") == 0 && channelsOf(target.maps, "old-2") == 0, "no path keeps an old id");
        check(channelsOf(target.maps, a.instanceId.get()) == 1 && channelsOf(target.maps, b.instanceId.get()) == 1, "the keys are on the new ids");

        KeyframeChannel<?> moved = target.maps.get(ModifierKeyframePaths.path(a.instanceId.get(), "amount"));

        check(moved != null && moved.getKeyframes().size() == 2 && moved.getKeyframes().get(1).getTick() == 10F, "the keys keep their ticks");
        check(target.maps.getExpression(ModifierKeyframePaths.path(a.instanceId.get(), "speed")).equals("16 + 2"), "the expression is on the new id");
        check(target.layout.isModifierTrackFolded(ModifiersConstants.modifierTrackFoldKey(a.instanceId.get()), false), "the fold of the track comes back on the new id");
        check(!target.layout.isModifierTrackFolded(ModifiersConstants.modifierSubgroupFoldKey(a.instanceId.get(), "masks"), true), "a subgroup that was open stays open");
        check(target.layout.getModifierTrackFoldsOf("old-1").isEmpty(), "no fold is left on an old id");
    }

    private static void checkTwiceAndIndex()
    {
        Source source = new Source();
        MapType preset = source.capture(source.first, source.second);
        Target target = new Target();
        Modifier existing = shake("existing");

        target.stack.addModifier(existing);
        target.apply(preset, 1);
        target.apply(preset, 1);

        check(target.stack.size() == 5, "applying twice adds the modifiers twice");
        check(target.stack.getAllTyped().get(0) == existing, "an index puts them after the first one");

        Set<String> ids = new HashSet<>();

        for (Modifier modifier : target.stack.getAllTyped())
        {
            ids.add(modifier.instanceId.get());
        }

        check(ids.size() == 5, "no id is repeated");

        Modifier firstCopy = target.stack.getAllTyped().get(1);
        Modifier secondCopy = target.stack.getAllTyped().get(3);
        KeyframeChannel<Float> one = (KeyframeChannel<Float>) target.maps.get(ModifierKeyframePaths.path(firstCopy.instanceId.get(), "amount"));
        KeyframeChannel<Float> two = (KeyframeChannel<Float>) target.maps.get(ModifierKeyframePaths.path(secondCopy.instanceId.get(), "amount"));

        check(one != null && two != null && one != two, "each copy has channels of its own");

        one.insert(20F, 7F);

        check(one.getKeyframes().size() == 3 && two.getKeyframes().size() == 2, "an edit of one copy does not move the other");
        check(target.folders.get().size() == 1, "the folder is reused the second time");
    }

    private static void checkOneChange()
    {
        Source source = new Source();
        MapType preset = source.capture(source.first, source.second);
        Target target = new Target();
        int count = notifications(target.stack, target.maps, () -> target.apply(preset, -1));

        check(count == 11, "an apply is one change of the stack and one of the keys (" + count + ")");
    }

    private static void checkMixedOwnership()
    {
        Source source = new Source();
        ModifierStack film = new ModifierStack("film", ModifierStackKind.REPLAY);
        Modifier filmShake = shake("film-1");

        film.addModifier(filmShake);

        /* A timeline shows the form side and the film side together: the preset takes them in the order given and says where it was saved */
        MapType preset = ModifierPreset.capture(ModifierStackKind.REPLAY, List.of(source.third, filmShake, source.first), source.folders, source.maps, source.layout);

        check(ModifierPreset.kindOf(preset).equals("replay"), "modifiers of two stacks are saved as from the kind that is given");
        check(preset.getList("modifiers").size() == 3 && preset.getList("modifiers").get(0).asMap().getString("instance_id").equals("old-3"), "in the order that is given");
        check(preset.getList("folders").size() == 1, "with the folders they name");

        Target target = new Target();

        check(target.apply(preset, -1).added().size() == 3, "and all of them can be added again");
    }

    private static void checkGaps()
    {
        Modifier modifier = shake("gap-1");
        ModifierKeyframeMaps maps = new ModifierKeyframeMaps("maps");
        ModifierReplayBinding binding = new ModifierReplayBinding();
        LabelForm form = new LabelForm();

        modifier.targetFilter.targets.set(Set.of("self", "limb/missing"));
        maps.setExpression(ModifierKeyframePaths.path("gap-1", "amount"), "bbs.global.speed + bbs.global.other");
        binding.targetPath.set("no_such_property");
        modifier.replayBindings.addBinding(binding);

        ModifierPresetGaps gaps = ModifierPresetGaps.of(List.of(modifier), maps, Set.of("self"), (name) -> name.equals("bbs.global.speed"), form);

        check(gaps.limbs().equals(List.of("limb/missing")), "a limb that does not resolve is reported (" + gaps.limbs() + ")");
        check(gaps.variables().equals(List.of("bbs.global.other")), "a variable that does not exist is reported, the one that does is not (" + gaps.variables() + ")");
        check(gaps.properties().equals(List.of("no_such_property")), "a property a binding reads that the form lacks is reported (" + gaps.properties() + ")");
        check(!gaps.isEmpty(), "so the gaps are not empty");

        ModifierPresetGaps none = ModifierPresetGaps.of(List.of(modifier), maps, Set.of("self", "limb/missing"), (name) -> true, null);

        check(none.isEmpty(), "nothing is reported when everything is there, or when it cannot be told");
        check(ModifierPresetGaps.of(List.of(modifier), maps, null, null, null).isEmpty(), "and with nothing to check against");
    }

    private static void checkFoldRoles()
    {
        Map<String, String> typeOf = Map.of("a-1", "bbs:shake", "b-1", "bbs:glint", "c-1", "bbs:shake", "d-1", "bbs:glint");
        ValueEditorLayout source = new ValueEditorLayout("layout");

        source.setModifierTrackFolded("a-1", true);
        source.setModifierTrackFolded("a-1/masks", true);
        source.setModifierTrackFolded("b-1", false);
        source.setModifierTrackFolded("folder//Colour", true);
        source.setModifierTrackFolded("folder/body/Arm", true);
        source.setModifierTrackFolded("region/x", true);
        source.setModifierTrackFolded("gone-1", true);

        Map<String, Boolean> roles = ModifierFoldRoles.capture(source, typeOf);

        check(roles.get("bbs:shake") == Boolean.TRUE && roles.get("bbs:shake/masks") == Boolean.TRUE, "a folded modifier row and its subgroup are kept by their type");
        check(roles.get("folder/Colour") == Boolean.TRUE && roles.size() == 4, "a folder of the film is kept by its name; a folder of a body part, a region and an instance that is gone are not (" + roles.keySet() + ")");
        check(roles.get("bbs:glint") == Boolean.FALSE, "what was opened by hand is told too (the preset keeps only the folded ones)");

        /* Two instances of one type that disagree: the folded one wins */
        source.setModifierTrackFolded("c-1", false);

        check(ModifierFoldRoles.capture(source, typeOf).get("bbs:shake") == Boolean.TRUE, "when two modifiers of a type disagree the folded one wins");

        ValueEditorLayout target = new ValueEditorLayout("layout");

        target.setModifierTrackFolded("c-1", false);
        target.setModifierTrackFolded("d-1", true);
        ModifierFoldRoles.apply(target, typeOf, Map.of("bbs:shake", true, "bbs:shake/masks", true, "folder/Colour", true), Map.of("curve", true));

        check(target.isModifierTrackFolded("c-1", "bbs:shake", false), "after an apply a modifier of the type is folded, over what was done by hand");
        check(target.getModifierTrackFolds().containsKey("d-1"), "a fold by hand on a type the preset does not name stays");
        check(target.isModifierTrackFolded("new-1", "bbs:shake", false), "a modifier added later starts folded as its role says");
        check(ModifierFoldRoles.folded(target, "new-1/masks", "new-1", "bbs:shake", false), "and so does its subgroup");
        check(!ModifierFoldRoles.folded(target, "new-1/limbs", "new-1", "bbs:shake", false), "one the preset does not name keeps the default of the code");
        check(target.isModifierTrackFolded("folder//Colour", "folder/Colour", false), "and a folder by its name");
        check(target.getTrackGroupRoles().equals(Map.of("curve", true)), "the groups of tracks of the replay editor are kept as roles too");

        target.setModifierTrackFolded("new-1", false);

        check(!target.isModifierTrackFolded("new-1", "bbs:shake", true), "what is opened by hand afterwards wins over the role");

        ValueEditorLayout reloaded = new ValueEditorLayout("layout");

        reloaded.fromData(target.toData());

        check(reloaded.getFoldRoles().equals(target.getFoldRoles()) && reloaded.getTrackGroupRoles().equals(target.getTrackGroupRoles()), "the roles survive being saved and read");
        check(!new ValueEditorLayout("layout").toData().asMap().has("fold_roles"), "a layout with no roles writes none");
    }

    private static void checkKindFilter()
    {
        ModifierStack replay = new ModifierStack("replay", ModifierStackKind.REPLAY);
        Modifier overlay = null;

        for (var type : ModifierRegistry.INSTANCE.all())
        {
            if (overlay == null && type.supportsStack(ModifierStackKind.REPLAY) && !type.supportsStack(ModifierStackKind.FORM))
            {
                overlay = ModifierRegistry.INSTANCE.create(type.getId());
            }
        }

        check(overlay != null, "there is a type that lives in a replay and not in a form");

        if (overlay == null)
        {
            return;
        }

        overlay.instanceId.set("overlay-1");
        replay.addModifier(overlay);
        replay.addModifier(shake("shake-1"));

        MapType preset = ModifierPreset.capture(replay, new ArrayList<>(replay.getAllTyped()), null, null, null);

        check(ModifierPreset.kindOf(preset).equals("replay"), "a preset says where it was saved");

        Target form = new Target();
        ModifierPreset.Result result = form.apply(preset, -1);

        check(result.added().size() == 1 && result.skipped().size() == 1, "the type that does not fit a form is skipped and listed");
        check(result.skipped().get(0).reason() == ModifierPreset.Reason.UNSUPPORTED_TYPE && result.skipped().get(0).type().equals(overlay.getType().toString()), "and says which type and why");
        check(form.stack.size() == 1, "the rest goes in");

        Target filtered = new Target();
        ModifierPreset.Result cut = ModifierPreset.apply(preset, filtered.stack, -1, filtered.folders, filtered.maps, filtered.layout, (type) -> !type.getId().toString().equals("bbs:shake"));

        check(cut.added().isEmpty() && cut.skipped().size() == 2 && filtered.stack.size() == 0, "a type the host does not offer is left out as well");

        ModifierPreset.Result empty = form.apply(new MapType(), -1);

        check(empty.added().isEmpty() && empty.skipped().isEmpty(), "data that is not a preset adds nothing");
    }

    /* PresetManager is not used here: its statics ask the game for the settings folder, so the storage is the one of the other presets */
    private static void checkValidity()
    {
        Source source = new Source();
        MapType both = source.capture(source.first, source.second);

        check(ModifierPreset.isPreset(both), "a captured preset is a preset");
        check(ModifierPreset.isPreset(DataToString.mapFromString(DataToString.toString(both))), "also after being written and read as text");

        MapType other = new MapType();

        other.putString("kind", "clip");

        check(!ModifierPreset.isPreset(other) && !ModifierPreset.isPreset(null), "data that is not a preset is told apart");

        MapType newer = both.copy().asMap();

        newer.putInt("version", ModifierPreset.VERSION + 1);

        check(!ModifierPreset.isPreset(newer), "so is a preset of a newer version");
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "modifier-preset-check.json")));
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);
        KeyframeFactories.setup();

        checkCapture();
        checkApply();
        checkTwiceAndIndex();
        checkOneChange();
        checkMixedOwnership();
        checkGaps();
        checkFoldRoles();
        checkKindFilter();
        checkValidity();

        System.out.println(failures == 0 ? "ModifierPresetCheck ok" : "ModifierPresetCheck FAILED (" + failures + ")");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
