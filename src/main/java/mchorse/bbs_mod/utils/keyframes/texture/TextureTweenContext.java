package mchorse.bbs_mod.utils.keyframes.texture;

import mchorse.bbs_mod.forms.forms.ModelForm;

public final class TextureTweenContext implements AutoCloseable
{
    private final ModelForm previousForm;

    TextureTweenContext(ModelForm previousForm)
    {
        this.previousForm = previousForm;
    }

    @Override
    public void close()
    {
        TextureTweenBridge.restore(this.previousForm);
    }
}
