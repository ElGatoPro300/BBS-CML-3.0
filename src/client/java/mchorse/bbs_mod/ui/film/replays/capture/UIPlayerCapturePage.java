package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.ui.ValueMobCaptureConditions;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;

/**
 * What every take records of the player and of what happens around them, with or without entities: ropes, orbs and particles. A
 * change is saved at once, as these are not choices of one take.
 */
public final class UIPlayerCapturePage extends UIElement
{
    public UIPlayerCapturePage()
    {
        ValueMobCaptureConditions prefs = BBSSettings.recordingMobCaptureConditions;
        UILabel title = MobCaptureEntitiesTab.sectionLabel(UIKeys.FILM_MOB_CAPTURE_SECTION_PLAYER);
        UITextbox particleTypes = new UITextbox(256, prefs.worldParticleTypes::set);

        title.relative(this).x(0).y(0).w(1F).h(14);
        particleTypes.setText(prefs.worldParticleTypes.get());
        particleTypes.tooltip(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLE_TYPES_TOOLTIP);
        particleTypes.w(1F).h(MobCaptureConditionsTab.FIELD_HEIGHT);

        UIScrollView scroll = UI.scrollView(8, 4,
            toggle(UIKeys.FILM_MOB_CAPTURE_RECORD_ROPES, UIKeys.FILM_MOB_CAPTURE_RECORD_ROPES_TOOLTIP, prefs.recordRopes),
            toggle(UIKeys.FILM_MOB_CAPTURE_RECORD_ORBS, UIKeys.FILM_MOB_CAPTURE_RECORD_ORBS_TOOLTIP, prefs.recordOrbs),
            toggle(UIKeys.FILM_MOB_CAPTURE_RECORD_PARTICLE_EFFECTS, UIKeys.FILM_MOB_CAPTURE_RECORD_PARTICLE_EFFECTS_TOOLTIP, prefs.recordParticleEffects),
            toggle(UIKeys.FILM_MOB_CAPTURE_RECORD_WORLD_PARTICLES, UIKeys.FILM_MOB_CAPTURE_RECORD_WORLD_PARTICLES_TOOLTIP, prefs.recordWorldParticles),
            UI.label(UIKeys.FILM_MOB_CAPTURE_WORLD_PARTICLE_TYPES).w(1F).h(14), particleTypes
        );

        scroll.relative(this).x(0).y(18).w(1F).h(1F, -18);
        this.add(title, scroll);
    }

    private static UIToggle toggle(IKey label, IKey tooltip, ValueBoolean value)
    {
        return MobCaptureConditionsTab.toggle(label, value.get(), tooltip, value::set);
    }
}
