package mchorse.bbs_mod.forms.states;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.FormProperties;
import mchorse.bbs_mod.film.variables.HostVariables;
import mchorse.bbs_mod.film.variables.VariableTracks;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

import java.util.UUID;
import java.util.function.Supplier;

public class AnimationState extends ValueGroup
{
    public final ValueString id = new ValueString("id", UUID.randomUUID().toString());
    public final ValueString customId = new ValueString("custom_id", "");
    public final FormProperties properties = new FormProperties("properties");
    public final ModifierKeyframeMaps modifierKeyframes = new ModifierKeyframeMaps("modifier_keyframes");
    /** State-only modifier slots (Modifiers timeline Add); does not grow the form stack. */
    public final ModifierStack contextModifiers = new ModifierStack(ModifiersConstants.CONTEXT_STACK_ID, ModifierStackKind.STATE);
    /** The folders of the modifiers of this state; written only when not empty. */
    public final ModifierFolders contextFolders = new ModifierFolders(ModifiersConstants.CONTEXT_FOLDERS_ID);
    public final ValueBoolean main = new ValueBoolean("main", false);
    public final ValueInt keybind = new ValueInt("keybind", 0);
    public final ValueInt duration = new ValueInt("duration", 100);
    public final ValueInt fadeIn = new ValueInt("fade_in", 0);
    public final ValueInt fadeOut = new ValueInt("fade_out", 0);
    public final ValueBoolean looping = new ValueBoolean("looping", false);
    public final ValueInt offset = new ValueInt("offset", 0);

    /**
     * The local variables of the state ({@code bbs.local.<name>} inside the state): sampled at the <b>state time</b>, never mixed
     * with the local tracks of a replay that plays the state.
     */
    public final VariableTracks localVariables = new VariableTracks("local_variables");

    /** Where the global tracks come from when the state plays inside a film; {@code null} in the live world (globals read 0). */
    private Supplier<VariableTracks> filmGlobals;

    /**
     * Gives the state the global tracks of the film it plays in (read-only: a state never writes them). The film is not
     * discoverable from the data of a state, so the runtime that plays a state inside a film attaches it; without it the
     * globals read 0 and are noted.
     */
    public void attachFilm(Supplier<VariableTracks> globals)
    {
        this.filmGlobals = globals;
    }

    @Override
    public void fromData(BaseType data)
    {
        this.localVariables.clearIfAbsent(data);
        this.contextFolders.clearIfAbsent(data);

        super.fromData(data);
    }

    @Override
    protected boolean canPersist(BaseValue value)
    {
        return VariableTracks.persists(value) && ModifierFolders.persists(value) && super.canPersist(value);
    }

    private VariableTracks globalVariables()
    {
        if (this.filmGlobals != null)
        {
            return this.filmGlobals.get();
        }

        Object node = this.getParent();

        while (node instanceof BaseValue value)
        {
            if (value instanceof Film film)
            {
                return film.globalVariables;
            }

            node = value.getParent();
        }

        return null;
    }

    public AnimationState(String id)
    {
        super(id);

        this.add(this.id);
        this.add(this.customId);
        this.add(this.properties);
        this.add(this.modifierKeyframes);
        this.add(this.contextModifiers);
        this.add(this.contextFolders);
        this.add(this.localVariables);
        this.add(this.localVariables.groups);

        /* The expressions and rules of the state read its own tracks and, inside a film, the global ones */
        this.modifierKeyframes.setVariables(new HostVariables(() -> this.localVariables, this::globalVariables)::lookup);

        this.add(this.main);
        this.add(this.keybind);
        this.add(this.duration);
        this.add(this.fadeIn);
        this.add(this.fadeOut);
        this.add(this.looping);
        this.add(this.offset);
    }
}
