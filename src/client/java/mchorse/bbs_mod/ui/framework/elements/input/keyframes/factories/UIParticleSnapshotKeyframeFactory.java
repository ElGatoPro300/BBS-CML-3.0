package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.film.pov.PovClientParticles;
import mchorse.bbs_mod.forms.forms.utils.ParticleSettings;
import mchorse.bbs_mod.ui.forms.editors.utils.UIParticleSettings;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import net.minecraft.resources.ResourceLocation;

public final class UIParticleSnapshotKeyframeFactory extends UIKeyframeFactory<String>
{
    public UIParticleSnapshotKeyframeFactory(Keyframe<String> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);
        ParticleSettings settings = PovClientParticles.resolve(keyframe.getValue());
        UIParticleSettings picker = new UIParticleSettings()
        {
            @Override
            protected void setParticle(ResourceLocation id)
            {
                boolean changed = !id.equals(settings.particle);
                super.setParticle(id);
                if (changed)
                {
                    settings.arguments = "";
                    this.arguments.setText("");
                }
                UIParticleSnapshotKeyframeFactory.this.setValue(PovClientParticles.capture(settings));
            }

            @Override
            protected void setArguments(String arguments)
            {
                super.setArguments(arguments);
                UIParticleSnapshotKeyframeFactory.this.setValue(PovClientParticles.capture(settings));
            }
        };
        picker.setSettings(settings);
        this.scroll.add(picker);
    }
}
