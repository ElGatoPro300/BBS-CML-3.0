package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Initializes a separate camera without invoking the core's global camera controller.
 */
@Mixin(Camera.class)
public interface SecondaryCameraAccessor
{
    @Accessor("level")
    void bbs$setArea(Level area);

    @Accessor("entity")
    void bbs$setEntity(Entity entity);

    @Accessor("initialized")
    void bbs$setReady(boolean ready);

    @Accessor("projection")
    Projection bbs$getProjection();

    @Accessor("fov")
    void bbs$setFov(float fov);

    @Accessor("depthFar")
    void bbs$setDepthFar(float depthFar);

    @Invoker("setupPerspective")
    void bbs$setupPerspective(float zNear, float zFar, float fov, float width, float height);

    @Invoker("prepareCullFrustum")
    void bbs$prepareCullFrustum();

    @Accessor("cullFrustum")
    void bbs$setCullFrustum(Frustum frustum);

    @Accessor("fogType")
    void bbs$setFogType(FogType fogType);

    @Invoker("calculateFogType")
    FogType bbs$calculateFogType();
}
