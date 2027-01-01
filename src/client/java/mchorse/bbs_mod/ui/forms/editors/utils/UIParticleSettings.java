package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import net.minecraft.resources.ResourceLocation;

public class UIParticleSettings extends UIElement
{
    public UIButton particle;
    public UITextbox arguments;

    private ParticleSettings settings;

    public UIParticleSettings()
    {
        this.particle = new UIButton(UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_EDITOR_PICK, (b) ->
        {
            UIParticleListOverlay overlayPanel = new UIParticleListOverlay(this.settings, this::setParticle, (args) ->
            {
                this.setArguments(args);
                this.arguments.setText(args);
            });

            UIOverlay.addOverlay(this.getContext(), overlayPanel, 500, 320);
        });

        this.arguments = new UITextbox(1000, this::setArguments);

        this.column().vertical().stretch();
        this.add(this.particle, this.arguments);
    }

    public void setSettings(ParticleSettings settings)
    {
        this.settings = settings;

        this.arguments.setText(settings.arguments);
        this.particle.label = settings.particle == null ? UIKeys.FORMS_EDITORS_VANILLA_PARTICLE_EDITOR_PICK : IKey.constant(settings.particle.toString());
    }

    protected void setParticle(ResourceLocation id)
    {
        this.settings.particle = id;
        this.particle.label = IKey.constant(id.toString());
    }

    protected void setArguments(String args)
    {
        this.settings.arguments = args;
    }
}
