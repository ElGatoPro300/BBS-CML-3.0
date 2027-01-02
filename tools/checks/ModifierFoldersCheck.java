import mchorse.bbs_mod.BBSSettings;

import mchorse.bbs_mod.modifiers.types.variables.VariablesModifier;
import mchorse.bbs_mod.modifiers.types.variables.VariablesModifierType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.LabelForm;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderEditor;
import mchorse.bbs_mod.modifiers.folders.ModifierFolderLayout.Row;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.model.UnknownModifier;
import mchorse.bbs_mod.modifiers.presets.ModifierPreset;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierStackWalk;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.SettingsBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Folders of the modifiers timeline in the domain: the rows (folders as contiguous stretches of the evaluation order, empty folders by
 * anchor), the edits (create, rename, colour, lock, move a modifier or a folder, remove), what a move writes into the stacks (owners
 * never change, film modifiers are re-anchored), the lock rules and the sparse data; and the two families that share a stack, which are
 * seen, moved and turned off apart. Nothing here needs the client.
 */
public class ModifierFoldersCheck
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

    private static Modifier modifier(String id)
    {
        Modifier modifier = ModifierRegistry.INSTANCE.create(Link.create("bbs:shake"));

        modifier.instanceId.set(id);

        return modifier;
    }

    /** The rows as text: {@code f1 c1 [B f2] f3 c2}, a folder in brackets with its modifiers. */
    private static String show(ModifierFolderEditor editor)
    {
        StringBuilder text = new StringBuilder();
        boolean open = false;

        for (Row row : editor.rows())
        {
            if (row.header())
            {
                text.append(open ? "] " : "").append("[").append(row.folder()).append(' ');
                open = true;
            }
            else
            {
                if (open && row.folder().isEmpty())
                {
                    text.setLength(text.length() - 1);
                    text.append("] ");
                    open = false;
                }

                text.append(row.modifier().instanceId.get()).append(' ');
            }
        }

        if (open)
        {
            text.setLength(text.length() - 1);
            text.append("]");
        }

        return text.toString().replace(" ]", "]").replace("[ ", "[").trim().replaceAll("\\[(\\w+) \\]", "[$1]");
    }

    private static List<String> ids(ModifierStack stack)
    {
        List<String> ids = new ArrayList<>();

        for (Modifier modifier : stack.getAllTyped())
        {
            ids.add(modifier.instanceId.get());
        }

        return ids;
    }

    /** Form stack f1 f2 f3 and context stack c1 c2, c1 anchored before f2: f1 c1 f2 f3 c2. */
    private static class Host
    {
        private final ModifierStack form = new ModifierStack("modifiers", ModifierStackKind.FORM);
        private final ModifierStack context = new ModifierStack("context_modifiers", ModifierStackKind.REPLAY);
        private final ModifierFolders formFolders = new ModifierFolders("modifier_folders");
        private final ModifierFolders contextFolders = new ModifierFolders("context_modifier_folders");
        private final ModifierFolderEditor editor;

        private Host()
        {
            for (String id : List.of("f1", "f2", "f3"))
            {
                this.form.addModifier(modifier(id));
            }

            for (String id : List.of("c1", "c2"))
            {
                this.context.addModifier(modifier(id));
            }

            this.context.findByInstanceId("c1").runsBefore.set("f2");
            this.editor = new ModifierFolderEditor(this.form, this.context, this.formFolders, this.contextFolders, null);
        }

        private Modifier m(String id)
        {
            Modifier found = this.form.findByInstanceId(id);

            return found != null ? found : this.context.findByInstanceId(id);
        }
    }

    private static void checkRows()
    {
        Host host = new Host();

        check(show(host.editor).equals("f1 c1 f2 f3 c2"), "no folders: the rows are the evaluation order: " + show(host.editor));
        check(host.editor.createFolder("  A ") && show(host.editor).equals("f1 c1 f2 f3 c2 [A]"), "an empty folder is made at the end, trimmed: " + show(host.editor));
        check(!host.editor.createFolder("A") && !host.editor.createFolder("  ") && !host.editor.createFolder(null), "a repeated or empty name is refused");
        check(host.editor.createFolderWith("B", host.m("f2")) && show(host.editor).equals("f1 c1 [B f2] f3 c2 [A]"), "a folder is made with a modifier at its place: " + show(host.editor));
        check(host.contextFolders.find("B") != null && host.formFolders.get().isEmpty(), "a new folder is written on the film side");

        /* Data that left a folder split heals in the layout */
        Host split = new Host();

        split.m("f1").group.set("S");
        split.m("f3").group.set("S");

        check(show(split.editor).equals("[S f1 f3] c1 f2 c2"), "a folder gathers its modifiers where its first one is: " + show(split.editor));
    }

    private static void checkMoves()
    {
        Host host = new Host();

        host.editor.createFolderWith("B", host.m("f2"));

        check(host.editor.moveModifier(host.m("f3"), "B", 1) && show(host.editor).equals("f1 c1 [B f2 f3] c2") && host.m("f3").group.get().equals("B"), "a modifier goes into a folder at a gap: " + show(host.editor));
        check(!host.editor.moveModifier(host.m("f3"), "B", 2) && !host.editor.moveModifier(host.m("f3"), "B", 1), "the gaps around a modifier do not move it");

        check(host.editor.moveModifier(host.m("c2"), "B", 0) && show(host.editor).equals("f1 c1 [B c2 f2 f3]"), "a film modifier goes into a folder: " + show(host.editor));
        check(host.m("c2").runsBefore.get().equals("f2") && ids(host.form).equals(List.of("f1", "f2", "f3")) && ids(host.context).equals(List.of("c1", "c2")), "the film modifier is re-anchored and the owners do not change");

        check(host.editor.moveFolder("B", 0) && show(host.editor).equals("[B c2 f2 f3] f1 c1"), "a folder moves above the loose modifiers: " + show(host.editor));
        check(ids(host.form).equals(List.of("f2", "f3", "f1")), "the form modifiers of the folder are reordered in the form stack: " + ids(host.form));
        check(host.m("c2").runsBefore.get().equals("f2") && host.m("c1").runsBefore.get().isEmpty() && host.m("c1").runsAfter.get().equals("f1"), "film modifiers keep their visual place: " + host.m("c1").runsBefore.get() + " / " + host.m("c1").runsAfter.get());
        check(!host.editor.moveFolder("B", 0) && !host.editor.moveFolder("B", 1), "the gaps around a folder do not move it");

        check(host.editor.moveModifier(host.m("f2"), "", 3) && show(host.editor).equals("[B c2 f3] f1 c1 f2") && host.m("f2").group.get().isEmpty(), "a modifier leaves a folder to the end of the root: " + show(host.editor));
        check(host.editor.moveModifier(host.m("f1"), "", 0) && show(host.editor).equals("f1 [B c2 f3] c1 f2"), "a modifier goes above a folder: " + show(host.editor));
    }

    private static void checkSteps()
    {
        Host host = new Host();

        host.editor.createFolderWith("B", host.m("f2"));
        host.editor.moveModifier(host.m("f3"), "B", 1);

        check(show(host.editor).equals("f1 c1 [B f2 f3] c2"), "setup: " + show(host.editor));
        check(host.editor.moveStep(host.m("c1"), 1) && show(host.editor).equals("f1 [B f2 f3] c1 c2"), "a loose modifier passes a whole folder: " + show(host.editor));
        check(host.editor.moveStep(host.m("c1"), -1) && show(host.editor).equals("f1 c1 [B f2 f3] c2"), "...and back: " + show(host.editor));
        check(!host.editor.moveStep(host.m("f1"), -1) && !host.editor.moveStep(host.m("c2"), 1), "no step past the ends");
        check(host.editor.moveStep(host.m("f2"), 1) && show(host.editor).equals("f1 c1 [B f3 f2] c2"), "a modifier steps inside its folder: " + show(host.editor));
        check(!host.editor.moveStep(host.m("f2"), 1) && !host.editor.moveStep(host.m("f3"), -1), "a modifier does not step out of its folder");

        check(host.editor.removeFromFolder(host.m("f3")) && show(host.editor).equals("f1 c1 f3 [B f2] c2") && host.editor.removeFromFolder(host.m("f2")) && show(host.editor).equals("f1 c1 f3 f2 [B] c2"), "a first modifier leaves above its folder, the only one left too (the folder stays, empty): " + show(host.editor));
    }

    private static void checkReportedDrops()
    {
        /* Two empty folders above and a loose modifier below: it can go above the first, between them and under the last */
        Host host = new Host();

        host.editor.createFolder("A");
        host.editor.createFolder("B");
        host.editor.moveFolder("A", 0);
        host.editor.moveFolder("B", 1);

        check(show(host.editor).equals("[A] [B] f1 c1 f2 f3 c2"), "setup: " + show(host.editor));
        check(host.editor.moveModifier(host.m("f1"), "", 0) && show(host.editor).equals("f1 [A] [B] c1 f2 f3 c2"), "a modifier goes above the first of two empty folders: " + show(host.editor));
        check(host.editor.moveModifier(host.m("f1"), "", 2) && show(host.editor).equals("[A] f1 [B] c1 f2 f3 c2"), "...between them: " + show(host.editor));
        check(host.editor.moveModifier(host.m("f1"), "", 3) && show(host.editor).equals("[A] [B] f1 c1 f2 f3 c2"), "...and under the last: " + show(host.editor));
        check(host.editor.moveModifier(host.m("f1"), "A", 0) && show(host.editor).equals("[A f1] [B] c1 f2 f3 c2"), "...or into one: " + show(host.editor));
        check(ids(host.form).equals(List.of("f1", "f2", "f3")) && ids(host.context).equals(List.of("c1", "c2")), "the owners never change");
    }

    private static void checkMute()
    {
        /* A form (f1 f2) and an animation state that holds the context modifiers (c1 c2): the owner of the context stack and its folders,
         * as a replay is */
        AnimationState replay = new AnimationState("r");
        Form form = new LabelForm();

        for (String id : List.of("f1", "f2"))
        {
            form.modifiers.addModifier(modifier(id));
        }

        for (String id : List.of("c1", "c2"))
        {
            replay.contextModifiers.addModifier(modifier(id));
        }

        ModifierFolderEditor editor = new ModifierFolderEditor(form.modifiers, replay.contextModifiers, form.modifierFolders, replay.contextFolders, null);
        Modifier f1 = form.modifiers.findByInstanceId("f1");
        Modifier f2 = form.modifiers.findByInstanceId("f2");
        Modifier c1 = replay.contextModifiers.findByInstanceId("c1");
        Modifier c2 = replay.contextModifiers.findByInstanceId("c2");

        editor.createFolderWith("A", f1);
        editor.moveModifier(c1, "A", 1);

        check(!f1.isMuted() && !c1.isMuted(), "a folder with its eye on mutes nothing");

        editor.setMuted("A", true);

        check(f1.isMuted() && c1.isMuted() && !f2.isMuted() && !c2.isMuted(), "the eye of a folder mutes its modifiers, form and film, and no others");
        check(!f1.muted.get() && !c1.muted.get(), "their own eye is not touched");
        check(form.modifierFolders.find("A").muted() && replay.contextFolders.find("A").muted(), "the folder is muted on both sides, so a modifier of the form sees it by itself");

        f1.muted.set(true);
        editor.setMuted("A", false);

        check(f1.isMuted() && !c1.isMuted(), "turning the eye of the folder on gives each modifier its own eye back");
        ModifierFolders loaded = new ModifierFolders("modifier_folders");

        editor.setMuted("A", true);
        loaded.fromData(form.modifierFolders.toData());

        check(loaded.find("A").muted() && form.modifierFolders.toData().asList().get(0).asMap().getBool("muted"), "a muted folder saves and loads");

        editor.setMuted("A", false);

        check(!form.modifierFolders.toData().asList().get(0).asMap().has("muted"), "an eye that is on writes no key");

        f1.muted.set(false);
        editor.setMuted("A", true);
        editor.removeFromFolder(c1);

        check(f1.isMuted() && !c1.isMuted(), "a modifier taken out of a muted folder is applied again");

        /* A form on its own, or a region: only its own side */
        Form single = new LabelForm();
        ModifierFolderEditor alone = new ModifierFolderEditor(single.modifiers, null, single.modifierFolders, null, null);

        single.modifiers.addModifier(modifier("s1"));
        alone.createFolderWith("B", single.modifiers.findByInstanceId("s1"));
        alone.setMuted("B", true);

        check(single.modifiers.findByInstanceId("s1").isMuted() && single.modifierFolders.find("B").muted(), "a form on its own mutes by its own folders");
    }

    private static void checkLocks()
    {
        Host host = new Host();

        host.editor.createFolderWith("B", host.m("f2"));
        host.editor.moveModifier(host.m("f3"), "B", 1);
        host.editor.setLocked("B", true);

        check(host.editor.isLocked("B") && !host.editor.moveFolder("B", 0), "a locked folder does not move");
        check(!host.editor.moveModifier(host.m("f1"), "B", 0) && !host.editor.moveModifier(host.m("f2"), "", 0), "nothing goes into or out of a locked folder");
        check(host.editor.moveModifier(host.m("f3"), "B", 0) && show(host.editor).equals("f1 c1 [B f3 f2] c2"), "the modifiers of a locked folder can be reordered inside: " + show(host.editor));

        host.editor.setLocked("B", false);
        host.m("f1").locked.set(true);
        host.m("c1").locked.set(true);

        check(!host.editor.moveFolder("B", 1) && show(host.editor).equals("f1 c1 [B f3 f2] c2"), "a folder cannot land between two locked modifiers: " + show(host.editor));

        host.m("f2").locked.set(true);
        host.m("f3").locked.set(true);

        check(host.editor.moveFolder("B", 0) && show(host.editor).equals("[B f3 f2] f1 c1 c2"), "a folder with locked modifiers inside can move: " + show(host.editor));
        check(!host.editor.moveModifier(host.m("f3"), "B", 2), "a locked modifier does not move (the lock rules stay)");
    }

    private static void checkEdits()
    {
        Host host = new Host();

        host.editor.createFolderWith("B", host.m("f2"));
        host.editor.setColor("B", 0x336699);

        check(host.editor.folder("B").color() == 0x336699, "a folder keeps its colour");
        check(host.editor.renameFolder("B", "Rig") && show(host.editor).equals("f1 c1 [Rig f2] f3 c2") && host.m("f2").group.get().equals("Rig") && host.editor.folder("Rig").color() == 0x336699, "renaming moves the modifiers and keeps the colour");
        check(!host.editor.renameFolder("Rig", " ") && host.editor.createFolder("Z") && !host.editor.renameFolder("Rig", "Z") && !host.editor.renameFolder("none", "Q"), "an empty, taken or unknown name is refused");

        /* Both sides: the film side wins */
        host.formFolders.put(ModifierFolders.Folder.of("Rig").withColor(0x111111));
        host.contextFolders.put(ModifierFolders.Folder.of("Rig").withColor(0x222222));

        check(host.editor.folder("Rig").color() == 0x222222, "where both sides define a folder the film side wins");

        host.editor.setColor("Rig", 0x444444);

        check(host.formFolders.find("Rig").color() == 0x444444 && host.contextFolders.find("Rig").color() == 0x444444, "an edit is written on both sides (the form inside the film, not the asset)");

        /* Removing */
        Host keep = new Host();

        keep.editor.createFolderWith("B", keep.m("f2"));
        keep.editor.moveModifier(keep.m("c2"), "B", 1);

        check(keep.editor.removeFolder("B", false, null) && show(keep.editor).equals("f1 c1 f2 c2 f3"), "removing without the modifiers keeps them in place, outside any folder: " + show(keep.editor));
        check(keep.m("f2").group.get().isEmpty() && keep.contextFolders.find("B") == null, "the folder and the groups are gone");

        Host drop = new Host();

        drop.editor.createFolderWith("B", drop.m("f2"));
        drop.editor.moveModifier(drop.m("f3"), "B", 1);
        drop.m("f3").locked.set(true);

        check(drop.editor.removeFolder("B", true, null) && ids(drop.form).equals(List.of("f1")) && ids(drop.context).equals(List.of("c1", "c2")), "removing with the modifiers deletes them, the locked ones too: " + ids(drop.form));
        check(!drop.editor.removeFolder("B", true, null), "a folder that does not exist is refused");
    }

    private static void checkEmptyAnchors()
    {
        Host host = new Host();

        host.editor.createFolder("E");

        check(host.editor.moveFolder("E", 1) && show(host.editor).equals("f1 [E] c1 f2 f3 c2"), "an empty folder moves between rows: " + show(host.editor));
        check(host.contextFolders.find("E").runsBefore().equals("c1") && host.contextFolders.find("E").runsAfter().equals("f1"), "an empty folder stores the modifiers around it");

        host.form.removeModifier(host.m("f1"));
        host.context.removeModifier(host.m("c1"));

        check(show(host.editor).equals("f2 f3 c2 [E]"), "an anchor that no longer resolves puts the folder at the end: " + show(host.editor));

        /* A region has no context stack */
        ModifierStack region = new ModifierStack("modifiers", ModifierStackKind.FORM);
        ModifierFolders regionFolders = new ModifierFolders("modifier_folders");

        region.addModifier(modifier("r1"));
        region.addModifier(modifier("r2"));

        ModifierFolderEditor regionEditor = new ModifierFolderEditor(region, null, regionFolders, null, null);

        check(regionEditor.createFolderWith("G", region.findByInstanceId("r2")) && show(regionEditor).equals("r1 [G r2]") && regionFolders.find("G") != null, "a folder of a region is on the form side and has only its modifiers: " + show(regionEditor));
        check(regionEditor.moveFolder("G", 0) && ids(region).equals(List.of("r2", "r1")), "moving a folder of a region reorders its stack");
    }

    /** A modifier of the other family; no type of it is needed for what is checked. */
    private static final IModifierType CONSTRAINT = new IModifierType()
    {
        @Override
        public Link getId()
        {
            return Link.create("bbs:check_constraint");
        }

        @Override
        public ModifierUiCategory getUiCategory()
        {
            return ModifierUiCategory.CONSTRAINT;
        }

        @Override
        public Modifier create()
        {
            return new UnknownModifier(this.getId());
        }
    };

    private static Modifier constraint(String id)
    {
        Modifier modifier = ModifierRegistry.INSTANCE.create(CONSTRAINT.getId());

        modifier.instanceId.set(id);

        return modifier;
    }

    /** The modifiers and the constraints of one stack, seen and moved apart: m1 k1 m2 k2 m3, and in the film kc before m2. */
    private static void checkFamilies()
    {
        ModifierStack form = new ModifierStack("modifiers", ModifierStackKind.FORM);
        ModifierStack context = new ModifierStack("context_modifiers", ModifierStackKind.REPLAY);
        ModifierFolders folders = new ModifierFolders("modifier_folders");
        ModifierFolders contextFolders = new ModifierFolders("context_modifier_folders");

        for (Modifier modifier : List.of(modifier("m1"), constraint("k1"), modifier("m2"), constraint("k2"), modifier("m3")))
        {
            form.addModifier(modifier);
        }

        context.addModifier(constraint("kc"));
        context.findByInstanceId("kc").runsBefore.set("m2");

        ModifierFolderEditor both = new ModifierFolderEditor(form, context, folders, contextFolders, null);
        ModifierFolderEditor modifiers = new ModifierFolderEditor(form, context, folders, contextFolders, null, ModifierFamily.MODIFIER);
        ModifierFolderEditor constraints = new ModifierFolderEditor(form, context, folders, contextFolders, null, ModifierFamily.CONSTRAINT);

        check(show(modifiers).equals("m1 m2 m3") && show(constraints).equals("k1 kc k2"), "each family has only its rows: " + show(modifiers) + " / " + show(constraints));
        check(constraints.moveModifier(form.findByInstanceId("k2"), "", 0) && show(constraints).equals("k2 k1 kc"), "a constraint moves among the constraints: " + show(constraints));
        check(show(modifiers).equals("m1 m2 m3") && show(both).equals("m1 k2 k1 m2 kc m3"), "and the modifiers stay where they were: " + show(both));
        check(modifiers.moveModifier(form.findByInstanceId("m3"), "", 0) && show(both).equals("m3 k2 k1 m1 kc m2"), "a modifier leaves the constraints where they were: " + show(both));
        check(form.size() == 5 && context.size() == 1, "nothing changes of owner or is lost");

        check(constraints.createFolderWith("Rig", form.findByInstanceId("k1")) && show(constraints).equals("k2 [Rig k1] kc"), "a folder of constraints: " + show(constraints));
        check(show(modifiers).equals("m3 m1 m2") && modifiers.folders().isEmpty(), "is not among the modifiers: " + show(modifiers));
        check(!modifiers.createFolder("Rig") && !modifiers.createFolderWith("Rig", form.findByInstanceId("m1")), "and its name is taken there too");
        check(constraints.createFolder("Empty") && show(constraints).endsWith("[Empty]") && show(modifiers).equals("m3 m1 m2"), "an empty folder is only in the family it was made in: " + show(constraints) + " / " + show(modifiers));

        ModifierFolders loaded = new ModifierFolders("context_modifier_folders");

        loaded.fromData(contextFolders.toData());
        check(loaded.find("Empty").family() == ModifierFamily.CONSTRAINT, "also after saving and loading it");

        /* A preset of modifiers with a folder called as one of constraints */
        ModifierStack source = new ModifierStack("modifiers", ModifierStackKind.FORM);
        Modifier grouped = modifier("p1");

        grouped.group.set("Rig");
        source.addModifier(grouped);

        MapType preset = ModifierPreset.capture(ModifierStackKind.FORM, List.of(grouped), new ModifierFolders("folders"), null, null);

        check(ModifierPreset.apply(preset, context, -1, contextFolders, null, null).added().get(0).group.get().equals("Rig 2") && show(constraints).contains("[Rig k1]"), "a preset does not mix the two families in one folder: " + show(modifiers));
        check(constraints.folders().stream().noneMatch((folder) -> folder.name().equals("Rig 2")), "and its folder is of its own family");
    }

    private static VariablesModifier variables(ModifierFamily family, ModifierStack stack)
    {
        VariablesModifier variables = new VariablesModifier();

        variables.configureForHost(family, stack.getAllTyped());
        variables.instanceId.set(family.id);
        stack.addModifier(variables);

        return variables;
    }

    /** The Variables modifier is of use to both families, so each one is of the one it was added to. */
    private static void checkBothFamilies()
    {
        ModifierStack form = new ModifierStack("modifiers", ModifierStackKind.FORM);
        ModifierFolders folders = new ModifierFolders("modifier_folders");
        IModifierType type = ModifierRegistry.INSTANCE.get(VariablesModifierType.ID);

        check(type.getUiCategory(ModifierFamily.MODIFIER) == ModifierUiCategory.TIMING && type.getUiCategory(ModifierFamily.CONSTRAINT) == ModifierUiCategory.CONSTRAINT, "it is in the menu of both");

        for (IModifierType other : ModifierRegistry.INSTANCE.all())
        {
            check(other == type || ModifierFamily.of(other.getUiCategory(ModifierFamily.MODIFIER)) == ModifierFamily.of(other.getUiCategory(ModifierFamily.CONSTRAINT)), "and no other one is: " + other.getId());
        }

        form.addModifier(modifier("m"));
        form.addModifier(constraint("k"));

        VariablesModifier first = variables(ModifierFamily.MODIFIER, form);
        VariablesModifier second = variables(ModifierFamily.CONSTRAINT, form);
        ModifierFolderEditor modifiers = new ModifierFolderEditor(form, null, folders, null, null, ModifierFamily.MODIFIER);
        ModifierFolderEditor constraints = new ModifierFolderEditor(form, null, folders, null, null, ModifierFamily.CONSTRAINT);

        check(show(modifiers).equals("m modifier") && show(constraints).equals("k constraint"), "each one is seen where it was added: " + show(modifiers) + " / " + show(constraints));
        check(!first.name.get().equals(second.name.get()), "with a name of its own, as they are not seen together: " + second.name.get());
        check(!ModifierRegistry.INSTANCE.toData(first).asMap().has("family"), "the one of the modifiers is saved as it was before");

        ModifierStack loaded = new ModifierStack("modifiers", ModifierStackKind.FORM);

        loaded.fromData(form.toData());
        check(show(new ModifierFolderEditor(loaded, null, folders, null, null, ModifierFamily.CONSTRAINT)).equals("k constraint"), "it is still there after saving and loading it");
        check(constraints.createFolderWith("Rig", second) && show(constraints).equals("k [Rig constraint]") && show(modifiers).equals("m modifier"), "a folder with only it is of the constraints: " + show(constraints));

        /* Copied to another form, and to a clip, which has no constraints */
        MapType preset = ModifierPreset.capture(ModifierStackKind.FORM, List.of(second), folders, null, null);
        ModifierStack clip = new ModifierStack("modifiers", ModifierStackKind.CLIP);
        ModifierFolders clipFolders = new ModifierFolders("modifier_folders");

        check(ModifierFamily.of(ModifierPreset.apply(preset, loaded, -1, new ModifierFolders("folders"), null, null).added().get(0)) == ModifierFamily.CONSTRAINT, "a copy of it goes to the constraints");
        check(ModifierFamily.of(ModifierPreset.apply(preset, clip, -1, clipFolders, null, null).added().get(0)) == ModifierFamily.MODIFIER, "in a clip it is where it can be seen");
        check(clipFolders.find("Rig").family() == ModifierFamily.MODIFIER, "and its folder too");
    }

    private static List<String> walked(Form form)
    {
        List<String> seen = new ArrayList<>();

        ModifierStackWalk.walk(form, ModifierKeyframeContext.FILM_REPLAY, new ModifierKeyframeMaps("maps"), 0F, null, (modifier) -> true, (modifier, place, env) -> seen.add(modifier.instanceId.get()));

        return seen;
    }

    /** Each switch stops its own family only. */
    private static void checkSwitches()
    {
        Form form = new LabelForm();

        form.modifiers.addModifier(modifier("m"));
        form.modifiers.addModifier(constraint("k"));

        check(walked(form).equals(List.of("m", "k")), "with both on both run: " + walked(form));
        BBSSettings.constraintsEnabled.set(false);
        check(walked(form).equals(List.of("m")), "without the constraints the modifiers run: " + walked(form));
        BBSSettings.modifiersEnabled.set(false);
        check(walked(form).isEmpty(), "with both off nothing does: " + walked(form));
        BBSSettings.constraintsEnabled.set(true);
        check(walked(form).equals(List.of("k")), "without the modifiers the constraints run: " + walked(form));
        BBSSettings.modifiersEnabled.set(true);
    }

    private static void checkData()
    {
        ModifierFolders folders = new ModifierFolders("modifier_folders");

        check(!ModifierFolders.persists(folders), "no folders, no key");

        folders.put(ModifierFolders.Folder.of("A").withColor(0x123456).withLocked(true).withAnchors("x", "y"));
        folders.put(ModifierFolders.Folder.of("B"));

        ModifierFolders loaded = new ModifierFolders("modifier_folders");

        loaded.fromData(folders.toData());

        check(ModifierFolders.persists(folders) && loaded.get().equals(folders.get()), "the folders save and load");

        MapType owner = new MapType();

        loaded.clearIfAbsent(owner);

        check(loaded.get().isEmpty(), "data with no key leaves no folders behind");

        Modifier modifier = modifier("m");

        check(!ModifierRegistry.INSTANCE.toData(modifier).asMap().has("group"), "a modifier in no folder writes no group");

        modifier.group.set("A");

        MapType data = ModifierRegistry.INSTANCE.toData(modifier).asMap();
        Modifier reloaded = ModifierRegistry.INSTANCE.fromData(data);

        check(data.getString("group").equals("A") && reloaded.group.get().equals("A"), "a modifier in a folder saves and loads its group");
    }

    public static void main(String[] args)
    {
        BBSSettings.register(new SettingsBuilder(null, "bbs", new File(System.getProperty("java.io.tmpdir"), "modifier-folders-check.json")));
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);
        ModifierRegistry.INSTANCE.register(CONSTRAINT);

        checkRows();
        checkMoves();
        checkSteps();
        checkReportedDrops();
        checkMute();
        checkLocks();
        checkEdits();
        checkEmptyAnchors();
        checkData();
        checkFamilies();
        checkBothFamilies();
        checkSwitches();

        System.out.println(failures == 0 ? "ModifierFoldersCheck ok" : "ModifierFoldersCheck FAILED (" + failures + ")");

        if (failures != 0)
        {
            System.exit(1);
        }
    }
}
