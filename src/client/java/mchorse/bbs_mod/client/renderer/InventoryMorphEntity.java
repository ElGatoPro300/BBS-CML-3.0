package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.forms.entities.MCEntity;

import net.minecraft.client.render.entity.state.LivingEntityRenderState;

/** Read-only preview angles, without changing the player's world orientation. */
final class InventoryMorphEntity extends MCEntity
{
    private final MCEntity source;
    private final float bodyYaw;
    private final float headYaw;
    private final float pitch;

    InventoryMorphEntity(MCEntity source, LivingEntityRenderState state)
    {
        super(source.getMcEntity());
        this.source = source;
        this.bodyYaw = state.bodyYaw;
        this.headYaw = state.bodyYaw + state.relativeHeadYaw;
        this.pitch = state.pitch;
    }

    @Override
    public boolean isRenderingInUI()
    {
        return true;
    }

    @Override
    public float getYaw()
    {
        return this.headYaw;
    }

    @Override
    public float getPrevYaw()
    {
        return this.headYaw;
    }

    @Override
    public float getHeadYaw()
    {
        return this.headYaw;
    }

    @Override
    public float getPrevHeadYaw()
    {
        return this.headYaw;
    }

    @Override
    public float getPitch()
    {
        return this.pitch;
    }

    @Override
    public float getPrevPitch()
    {
        return this.pitch;
    }

    @Override
    public float getBodyYaw()
    {
        return this.bodyYaw;
    }

    @Override
    public float getPrevBodyYaw()
    {
        return this.bodyYaw;
    }

    @Override
    public float getPrevPrevBodyYaw()
    {
        return this.bodyYaw;
    }

    @Override
    public float[] getExtraVariables()
    {
        return this.source.getExtraVariables();
    }

    @Override
    public float[] getPrevExtraVariables()
    {
        return this.source.getPrevExtraVariables();
    }
}
