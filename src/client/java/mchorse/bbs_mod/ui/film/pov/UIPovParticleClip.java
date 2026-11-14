package mchorse.bbs_mod.ui.film.pov;

import mchorse.bbs_mod.film.replays.pov.actions.PovParticleClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.framework.elements.UISection;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.List;

public final class UIPovParticleClip extends UIPovVisualClip<PovParticleClip>
{
    private UIToggle burst;
    private UIToggle collision;
    private UIToggle itemUse;
    private UITrackpad seed;

    public UIPovParticleClip(PovParticleClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void contentSheets()
    {
        this.sheet(this.clip.settings, UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_TITLE);
        this.sheet(this.clip.transform, UIKeys.FORMS_EDITORS_TRANSFORMS);
        this.sheet(this.clip.velocity, UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_VELOCITY);
        this.sheet(this.clip.spread, UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_SCATTER);
        this.sheet(this.clip.count, UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_COUNT);
        this.sheet(this.clip.frequency, UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_FREQUENCY);
        this.sheet(this.clip.size, UIKeys.TRANSFORMS_SCALE);
        this.sheet(this.clip.lifetime, UIKeys.CAMERA_PANELS_DURATION);
        this.sheet(this.clip.tint, UIKeys.CAMERA_PANELS_IMAGE_COLOR);
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        this.burst = new UIToggle(UIKeys.SNOWSTORM_RATE_INSTANT, button -> this.editor.editMultiple(this.clip.burst, value -> value.set(button.getValue())));
        this.collision = new UIToggle(UIKeys.SNOWSTORM_COLLISION_ENABLED, button -> this.editor.editMultiple(this.clip.collision, value -> value.set(button.getValue())));
        this.itemUse = new UIToggle(UIKeys.POV.get("show_use_particles"), button -> this.editor.editMultiple(this.clip.itemUse, value -> value.set(button.getValue())));
        this.seed = new UITrackpad(value -> this.editor.editMultiple(this.clip.seed, value.intValue())).integer();
        this.seed.tooltip(UIKeys.CAMERA_PANELS_EFFECTS_SEED);
        this.panels.add(new UISection(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_EMISSION, this.burst, this.itemUse, this.seed),
            new UISection(UIKeys.FORMS_EDITORS_MODEL_PHYSICS_COLLISIONS, this.collision),
            new UISection(UIKeys.SNOWSTORM_SPACE_TITLE, new UIButton(UIKeys.SNOWSTORM_SPACE_TITLE, button ->
                this.getContext().replaceContextMenu(menu ->
                {
                    for (String space : List.of("actor", "world", "view"))
                    {
                        IKey label = switch (space)
                        {
                            case "world" -> UIKeys.TRANSFORMS_SPACE_WORLD;
                            case "view" -> UIKeys.TRANSFORMS_SPACE_VIEW;
                            default -> UIKeys.FILM_REPLAY_ACTOR;
                        };
                        menu.action(Icons.MATERIAL, label, () ->
                            this.editor.editMultiple(this.clip.space, value -> value.set(space)));
                    }
                }))));
    }

    @Override
    public void fillData()
    {
        super.fillData();
        this.burst.setValue(this.clip.burst.get());
        this.collision.setValue(this.clip.collision.get());
        this.itemUse.setValue(this.clip.itemUse.get());
        this.seed.setValue(this.clip.seed.get());
    }
}
