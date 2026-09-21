package mchorse.bbs_mod.client.renderer.entity;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;

import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.EntityPose;

public class ActorEntityRenderState extends EntityRenderState
{
    public float bodyYaw;
    public int overlay;
    public float tickDelta;
    public Form form;
    public IEntity entity;
    public EntityPose pose;
    public int deathTime;
}
