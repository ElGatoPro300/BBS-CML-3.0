import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.model.ModifierUiCategory;
import mchorse.bbs_mod.modifiers.model.UnknownModifier;
import mchorse.bbs_mod.modifiers.registry.BuiltInModifierTypes;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.resources.Link;

/**
 * Checks the gate of the stacks: a type that does not belong in a kind of stack (an Overlay lives in the replay only) cannot
 * be added to it, cannot be loaded into it, and the types that have no restriction are not affected. It uses a stand-in type
 * that is registered here only, so the gate is covered before the first real Overlay exists.
 */
public class ModifierStackGateCheck
{
    private static final Link REPLAY_ONLY = Link.create("bbs_check:replay_only");

    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    public static void main(String[] args)
    {
        BuiltInModifierTypes.register(ModifierRegistry.INSTANCE);
        ModifierRegistry.INSTANCE.register(new ReplayOnlyType());

        Modifier replayOnly = ModifierRegistry.INSTANCE.create(REPLAY_ONLY);
        Modifier unrestricted = ModifierRegistry.INSTANCE.create(Link.create("bbs:shake"));
        Modifier unknown = new UnknownModifier(Link.create("bbs_check:not_registered"));

        for (ModifierStackKind kind : ModifierStackKind.values())
        {
            ModifierStack stack = new ModifierStack("check", kind);
            boolean replay = kind == ModifierStackKind.REPLAY;

            stack.addModifier(ModifierRegistry.INSTANCE.create(REPLAY_ONLY));
            stack.addModifier(ModifierRegistry.INSTANCE.create(Link.create("bbs:shake")));
            stack.addModifier(new UnknownModifier(Link.create("bbs_check:not_registered")));

            check(stack.accepts(replayOnly) == replay, kind + ": the replay-only type is accepted exactly in a replay stack");
            check(stack.accepts(unrestricted), kind + ": a type without a restriction is accepted");
            check(stack.accepts(unknown), kind + ": a type that is not registered is kept (its data must survive)");
            check(stack.size() == (replay ? 3 : 2), kind + ": add leaves the rejected type out (" + stack.size() + " in the stack)");

            /* Saved data goes through the same gate */
            ModifierStack source = new ModifierStack("check", ModifierStackKind.REPLAY);

            source.addModifier(ModifierRegistry.INSTANCE.create(REPLAY_ONLY));
            source.addModifier(ModifierRegistry.INSTANCE.create(Link.create("bbs:shake")));

            ModifierStack loaded = new ModifierStack("check", kind);

            loaded.fromData((ListType) source.toData());

            check(loaded.size() == (replay ? 2 : 1), kind + ": loading leaves the rejected type out (" + loaded.size() + " loaded)");
        }

        /* The categories that cannot exist in a stack are not shown in its Add menu */
        for (ModifierUiCategory category : ModifierUiCategory.values())
        {
            check(category.availableIn(null), category + ": shown when the kind is not known");

            for (ModifierStackKind kind : ModifierStackKind.values())
            {
                boolean expected = category != ModifierUiCategory.OVERLAY || kind == ModifierStackKind.REPLAY || kind == ModifierStackKind.STATE;

                check(category.availableIn(kind) == expected, category + " in " + kind + ": availability");
            }
        }

        /* The built-in types that are not an Overlay have no restriction: nothing that was possible before is refused now */
        for (IModifierType type : ModifierRegistry.INSTANCE.all())
        {
            if (type.getId().equals(REPLAY_ONLY))
            {
                continue;
            }

            boolean overlay = type.getUiCategory() == ModifierUiCategory.OVERLAY;

            for (ModifierStackKind kind : ModifierStackKind.values())
            {
                boolean expected = !overlay || kind == ModifierStackKind.REPLAY || kind == ModifierStackKind.STATE;

                check(type.supportsStack(kind) == expected, type.getId() + " in " + kind + ": "
                    + (overlay ? "an Overlay lives in a replay or a state only" : "the built-in type is not restricted"));
            }
        }

        if (failures > 0)
        {
            System.out.println(failures + " failure(s)");
            System.exit(1);
        }

        System.out.println("ModifierStackGateCheck ok");
    }

    private static class ReplayOnlyModifier extends Modifier
    {
        @Override
        public Link getType()
        {
            return REPLAY_ONLY;
        }
    }

    private static class ReplayOnlyType implements IModifierType
    {
        @Override
        public Link getId()
        {
            return REPLAY_ONLY;
        }

        @Override
        public ModifierUiCategory getUiCategory()
        {
            return ModifierUiCategory.OVERLAY;
        }

        @Override
        public Modifier create()
        {
            return new ReplayOnlyModifier();
        }

        @Override
        public boolean supportsStack(ModifierStackKind kind)
        {
            return kind == ModifierStackKind.REPLAY;
        }
    }
}
