package mchorse.bbs_mod.forms.forms;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.api.FormPropertyAliases;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.runtime.ActorHold;
import mchorse.bbs_mod.film.replays.runtime.ActorLinks;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.ITickable;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.forms.forms.utils.Anchor;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.forms.states.AnimationStates;
import mchorse.bbs_mod.forms.states.StatePlayer;
import mchorse.bbs_mod.forms.values.ValueActorLink;
import mchorse.bbs_mod.forms.values.ValueAnchor;
import mchorse.bbs_mod.modifiers.ColorMigration;
import mchorse.bbs_mod.modifiers.LimitRotationMigration;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.OutlineMigration;
import mchorse.bbs_mod.modifiers.bevel.BevelMigration;
import mchorse.bbs_mod.modifiers.constraint.ConstraintTable;
import mchorse.bbs_mod.modifiers.folders.ModifierFolders;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierStackKind;
import mchorse.bbs_mod.modifiers.runtime.ModifierPlaybackFrame;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueOpaque;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.core.ValueTransform;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;

public abstract class Form extends ValueGroup
{
    public final ValueBoolean visible = new ValueBoolean("visible", true);
    public final ValueBoolean animatable = new ValueBoolean("animatable", true);
    public final ValueString trackName = new ValueString("track_name", "");
    public final ValueFloat lighting = new ValueFloat("lighting", 1F);
    /** With it on the form ignores the world light and is drawn at {@link #lightLevel}; as a track it holds until the next keyframe. */
    public final ValueBoolean lightFixed = new ValueBoolean("light_fixed", false);
    public final ValueFloat lightLevel = new ValueFloat("light_level", 15F, 0F, 15F);
    /** The fixed level snaps to whole numbers instead of the continuous range of the light map. */
    public final ValueBoolean lightTruncate = new ValueBoolean("light_truncate", false);
    public final ValueString name = new ValueString("name", "");
    public final ValueTransform transform = new ValueTransform("transform", new Transform());
    public final ValueTransform transformOverlay = new ValueTransform("transform_overlay", new Transform());
    public final ValueFloat uiScale = new ValueFloat("uiScale", 1F);
    public final ValueAnchor anchor = new ValueAnchor("anchor", new Anchor());
    /** How far along the path it is anchored to, from 0 to 1 of its length; it does nothing anywhere else. */
    public final ValueFloat pathProgress = new ValueFloat("path_progress", 0F);
    /* What it takes from other actors; only for the form of a replay */
    public final ValueActorLink linkTurn = new ValueActorLink(ActorLinks.Kind.TURN.track);
    public final ValueActorLink linkPlace = new ValueActorLink(ActorLinks.Kind.PLACE.track);
    public final ValueActorLink linkLook = new ValueActorLink(ActorLinks.Kind.LOOK.track);
    public final ValueActorLink linkSize = new ValueActorLink(ActorLinks.Kind.SIZE.track);
    public final ValueBoolean shaderShadow = new ValueBoolean("shaderShadow", true);
    /** Draw without the shader pack lighting under Iris; the flag of the colour keyframe, never edited as a property. */
    public final ValueBoolean noshadingOpacity = new ValueBoolean("noshading_opacity", false);

    public final List<ValueTransform> additionalTransforms = new ArrayList<>();

    /* Hitbox properties */
    public final ValueBoolean hitbox = new ValueBoolean("hitbox", false);
    public final ValueFloat hitboxWidth = new ValueFloat("hitboxWidth", 0.5F);
    public final ValueFloat hitboxHeight = new ValueFloat("hitboxHeight", 1.8F);
    public final ValueFloat hitboxSneakMultiplier = new ValueFloat("hitboxSneakMultiplier", 0.9F);
    public final ValueFloat hitboxEyeHeight = new ValueFloat("hitboxEyeHeight", 0.9F);

    /* Morphing properties */
    public final ValueFloat hp = new ValueFloat("hp", 20F);
    public final ValueFloat speed = new ValueFloat("movement_speed", 0.1F);
    public final ValueFloat stepHeight = new ValueFloat("step_height", 0.5F);

    /**
     * Default actor invulnerability when the replay's invulnerable track has no
     * keyframes. Keyframes on that track override it.
     */
    public final ValueBoolean filmInvulnerable = new ValueBoolean("film_invulnerable", false);

    public final ValueInt hotkey = new ValueInt("keybind", 0);

    public final BodyPartManager parts = new BodyPartManager("parts");
    public final AnimationStates states = new AnimationStates("states");
    public final ModifierStack modifiers = new ModifierStack(ModifiersConstants.STACK_ID, ModifierStackKind.FORM);
    /** The folders of the modifiers of this form (the form side of the modifiers timeline); written only when not empty. */
    public final ModifierFolders modifierFolders = new ModifierFolders(ModifiersConstants.FOLDERS_ID);
    /** What a migration found in the data of the form (old properties that became modifiers), kept only until the tracks that go with it are converted. Never saved. */
    public final transient MapType legacy = new MapType();

    protected Object renderer;
    protected String cachedID;

    /**
     * Current-frame modifier evaluation (film / state / form defaults).
     * Not serialized.
     */
    public final ModifierPlaybackFrame modifierPlayback = new ModifierPlaybackFrame();

    private final List<StatePlayer> statePlayers = new ArrayList<>();

    public Form()
    {
        super("");

        this.animatable.invisible();
        this.trackName.invisible();
        this.name.invisible();
        this.uiScale.invisible();
        this.shaderShadow.invisible();
        this.noshadingOpacity.invisible();

        this.add(this.visible);
        this.add(this.animatable);
        this.add(this.trackName);
        this.add(this.lighting);
        this.add(this.lightFixed);
        this.add(this.lightLevel);
        this.add(this.lightTruncate);
        this.add(this.name);
        this.add(this.transform);
        this.add(this.transformOverlay);

        for (int i = 0; i < BBSSettings.recordingTransformOverlays.get(); i++)
        {
            ValueTransform valueTransform = new ValueTransform("transform_overlay" + i, new Transform());

            this.additionalTransforms.add(valueTransform);
            this.add(valueTransform);
        }

        this.add(this.uiScale);
        this.add(this.anchor);
        this.add(this.pathProgress);
        this.add(this.linkTurn);
        this.add(this.linkPlace);
        this.add(this.linkLook);
        this.add(this.linkSize);
        this.add(this.shaderShadow);
        this.add(this.noshadingOpacity);

        this.hitbox.invisible();
        this.hitboxWidth.invisible();
        this.hitboxHeight.invisible();
        this.hitboxSneakMultiplier.invisible();
        this.hitboxEyeHeight.invisible();

        this.add(this.hitbox);
        this.add(this.hitboxWidth);
        this.add(this.hitboxHeight);
        this.add(this.hitboxSneakMultiplier);
        this.add(this.hitboxEyeHeight);

        this.hp.invisible();
        this.speed.invisible();
        this.stepHeight.invisible();
        this.filmInvulnerable.invisible();

        this.add(this.hp);
        this.add(this.speed);
        this.add(this.stepHeight);
        this.add(this.filmInvulnerable);

        this.hotkey.invisible();

        this.add(this.hotkey);

        this.add(this.parts);
        this.add(this.states);
        this.add(this.modifiers);
        this.add(this.modifierFolders);
    }

    @Override
    protected boolean canPersist(BaseValue value)
    {
        return ModifierFolders.persists(value) && (value != this.pathProgress || this.pathProgress.getOriginalValue() != 0F)
            && !(value instanceof ValueActorLink link && link.getOriginalValue().actor == ActorLink.NO_ACTOR) && super.canPersist(value);
    }

    /** Whether a property does something with how the others are now, so its track is worth a place. */
    public boolean isUsed(BaseValue value)
    {
        return true;
    }

    /** What holds this form somewhere else, with the values of the frame. */
    public ActorHold getHold()
    {
        return new ActorHold(this.anchor.get(), this.pathProgress.get(), ActorLinks.of(this), ConstraintTable.of(this));
    }

    public Object getRenderer()
    {
        return this.renderer;
    }

    public void setRenderer(Object renderer)
    {
        this.renderer = renderer;
    }

    public Form getParentForm()
    {
        BaseValue parentValue = this.getParent();

        while (parentValue != null)
        {
            if (parentValue instanceof Form form)
            {
                return form;
            }

            parentValue = parentValue.getParent();
        }

        return null;
    }

    /**
     * Gives the animation states of this form and of its body parts the film that plays it (read-only), so
     * {@code bbs.global.*} and {@code sound} resolve inside the states. Called by the film player on its copy of the form.
     */
    public void attachFilm(Supplier<Film> film)
    {
        for (AnimationState state : this.states.getAllTyped())
        {
            state.attachFilm(film);
        }

        for (BodyPart part : this.parts.getAllTyped())
        {
            if (part.getForm() != null)
            {
                part.getForm().attachFilm(film);
            }
        }
    }

    /**
     * Whether the preview of this form in the form editor runs on the preview clock of the editor (the one of the modifiers):
     * the preview tick is then the time of the clock, which the player can play, pause and move, and the clock starts playing
     * when the editor opens. A form whose content plays over time and is hard to see at rest (a particle effect) says yes.
     */
    public boolean playsOnPreviewClock()
    {
        return false;
    }

    /* Animation states */

    public boolean findState(int hotkey, IStateFoundCallback callback)
    {
        if (callback == null)
        {
            return false;
        }

        for (AnimationState state : this.states.getAllTyped())
        {
            if (state.keybind.get() == hotkey)
            {
                callback.acceptState(this, state);

                return true;
            }
        }

        return false;
    }

    public void clearStatePlayers()
    {
        this.statePlayers.clear();
    }

    public void playState(AnimationState state)
    {
        if (state != null)
        {
            if (state.looping.get())
            {
                for (StatePlayer statePlayer : this.statePlayers)
                {
                    if (statePlayer.getState() == state)
                    {
                        statePlayer.expire();

                        return;
                    }
                }
            }

            this.statePlayers.add(new StatePlayer(state));
        }
    }

    public void playState(String stateId)
    {
        this.playState(this.states.getById(stateId));
    }

    public void playMain()
    {
        this.clearStatePlayers();
        this.playState(this.states.getMainRandom());
    }

    public void applyStates(float transition)
    {
        for (StatePlayer statePlayer : this.statePlayers)
        {
            statePlayer.assignValues(this, transition);
        }
    }

    public void unapplyStates()
    {
        for (StatePlayer statePlayer : this.statePlayers)
        {
            statePlayer.resetValues(this);
        }
    }

    /* Morphing */

    public void onMorph(LivingEntity entity)
    {
        float hp = this.hp.get();
        float speed = this.speed.get();
        float stepHeight = this.stepHeight.get();

        if (hp != 20F)
        {
            entity.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(hp);
            entity.setHealth(hp);
        }
        if (speed != 0.1F) entity.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(speed);
        if (stepHeight != 0.5F) entity.getAttributeInstance(EntityAttributes.GENERIC_STEP_HEIGHT).setBaseValue(stepHeight);
    }

    public void onDemorph(LivingEntity entity)
    {
        entity.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(20F);
        entity.setHealth(20F);
        entity.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(0.1F);
        entity.getAttributeInstance(EntityAttributes.GENERIC_STEP_HEIGHT).setBaseValue(0.5F);
    }

    /* ID and display name */

    public String getFormId()
    {
        if (this.cachedID == null)
        {
            this.cachedID = BBSMod.getForms().getType(this).toString();
        }

        return this.cachedID;
    }

    public String getFormIdOrName()
    {
        String name = this.name.get();

        return name.isEmpty() ? this.getFormId() : name;
    }

    public final String getDisplayName()
    {
        String name = this.name.get();

        if (!name.isEmpty())
        {
            return name;
        }

        return this.getDefaultDisplayName();
    }

    protected String getDefaultDisplayName()
    {
        return this.getFormId();
    }

    /** The name of the form itself, not the one that was typed in, for the HUD of the replay. */
    public final String getDefaultDisplayNameForHud()
    {
        return this.getDefaultDisplayName();
    }

    public String getTrackName(String property)
    {
        String s = this.trackName.get();

        if (!s.isEmpty())
        {
            if (property.isEmpty())
            {
                return s;
            }

            int slash = property.lastIndexOf('/');
            String last = slash == -1 ? property : property.substring(slash + 1);

            return s + (StringUtils.isInteger(last) ? "" : "/" + last);
        }

        return property;
    }

    /* Update */

    public void update(IEntity entity)
    {
        this.parts.update(entity);

        if (this.renderer instanceof ITickable)
        {
            ((ITickable) this.renderer).tick(entity);
        }

        Iterator<StatePlayer> it = this.statePlayers.iterator();

        while (it.hasNext())
        {
            StatePlayer next = it.next();

            next.update();

            if (next.canBeRemoved())
            {
                it.remove();

                /* The last state that ended leaves its frame armed: the form goes back to its own modifiers */
                if (this.statePlayers.isEmpty() && this.modifierPlayback.getContext() == ModifierKeyframeContext.ANIMATION_STATE)
                {
                    this.modifierPlayback.clear();
                }
            }
        }
    }

    /* Data comparison and (de)serialization */

    @Override
    public void fromData(BaseType data)
    {
        this.modifierFolders.clearIfAbsent(data);

        if (data instanceof MapType map)
        {
            /* Compatibility with older forms */
            if (map.has("bodyParts"))
            {
                MapType bodyParts = map.getMap("bodyParts");

                if (bodyParts.has("parts"))
                {
                    map.remove("bodyParts");
                    map.put("parts", bodyParts.getList("parts"));
                }
            }
        }

        if (data instanceof MapType original)
        {
            for (BaseValue value : this.getAll())
            {
                if (value instanceof ValueOpaque)
                {
                    this.remove(value);
                }
            }

            MapType migrated = original;

            for (String key : original.keys())
            {
                String canonical = FormPropertyAliases.get(key);

                if (!canonical.equals(key))
                {
                    if (migrated == original)
                    {
                        migrated = (MapType) original.copy();
                    }

                    if (!original.has(canonical))
                    {
                        migrated.put(canonical, original.get(key).copy());
                    }

                    migrated.remove(key);
                }
            }

            data = migrated;

            for (String key : migrated.keys())
            {
                if (key.contains(":") && this.get(key) == null)
                {
                    this.add(new ValueOpaque(key, migrated.get(key)));
                }
            }
        }

        super.fromData(data);

        if (data instanceof MapType map)
        {
            /* Compatibility with state triggers */
            FormUtils.readOldStateTriggers(this, map);

            /* Old properties that became modifiers */
            OutlineMigration.migrateForm(this, map);
            ColorMigration.migrateForm(this, map);
            BevelMigration.migrateForm(this, map);
            LimitRotationMigration.migrateForm(this);
        }
    }

    @Override
    public BaseType toData()
    {
        BaseType data = super.toData();

        if (data instanceof MapType map)
        {
            BBSMod.getForms().appendId(this, map);
        }

        return data;
    }
}
