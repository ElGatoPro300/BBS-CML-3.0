package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.bridge.IEntityRenderState;

import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public class EntityRenderStateMixin implements IEntityRenderState
{
    @Unique
    private Entity bbs$entity;

    @Unique
    private float bbs$tickDelta;

    @Override
    public void bbs$setTickDelta(float tickDelta)
    {
        this.bbs$tickDelta = tickDelta;
    }

    @Override
    public float bbs$getTickDelta()
    {
        return this.bbs$tickDelta;
    }

    @Override
    public void bbs$setEntity(Entity entity)
    {
        this.bbs$entity = entity;
    }

    @Override
    public Entity bbs$getEntity()
    {
        return this.bbs$entity;
    }
}
