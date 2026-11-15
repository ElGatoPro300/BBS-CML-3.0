package mchorse.bbs_mod.ui.film.views;

import net.irisshaders.iris.uniforms.CapturedRenderingState;

import org.joml.Matrix4f;
import org.joml.Vector3d;

/**
 * Iris captures fog before our pass; the primary world must receive its original values.
 */
final class SceneShaderState implements AutoCloseable
{
    private final CapturedRenderingState state = CapturedRenderingState.INSTANCE;
    private final Matrix4f view = new Matrix4f(this.state.getGbufferModelView());
    private final Matrix4f projection = new Matrix4f(this.state.getGbufferProjection());
    private final Vector3d fog = new Vector3d(this.state.getFogColor());
    private final float density = this.state.getFogDensity();
    private final float darkness = this.state.getDarknessLightFactor();
    private final float tickDelta = this.state.getTickDelta();
    private final float realTickDelta = this.state.getRealTickDelta();
    private final float cloudTime = this.state.getCloudTime();
    private final int entity = this.state.getCurrentRenderedEntity();
    private final int blockEntity = this.state.getCurrentRenderedBlockEntity();
    private final int item = this.state.getCurrentRenderedItem();
    private final float alpha = this.state.getCurrentAlphaTest();

    @Override
    public void close()
    {
        this.state.setGbufferModelView(this.view);
        this.state.setGbufferProjection(this.projection);
        this.state.setFogColor((float) this.fog.x, (float) this.fog.y, (float) this.fog.z);
        this.state.setFogDensity(this.density);
        this.state.setDarknessLightFactor(this.darkness);
        this.state.setTickDelta(this.tickDelta);
        this.state.setRealTickDelta(this.realTickDelta);
        this.state.setCloudTime(this.cloudTime);
        this.state.setCurrentEntity(this.entity);
        this.state.setCurrentBlockEntity(this.blockEntity);
        this.state.setCurrentRenderedItem(this.item);
        this.state.setCurrentAlphaTest(this.alpha);
    }
}
