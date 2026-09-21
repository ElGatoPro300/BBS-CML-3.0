package mchorse.bbs_mod.client.renderer.entity;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.items.GunProperties;

import net.minecraft.client.render.entity.state.EntityRenderState;

public class GunProjectileEntityRenderState extends EntityRenderState
{
    public GunProperties properties;
    public float bodyYaw;
    public float pitch;
    public float scale;
    public float tickDelta;
    public Form form;
    public IEntity entity;
}
