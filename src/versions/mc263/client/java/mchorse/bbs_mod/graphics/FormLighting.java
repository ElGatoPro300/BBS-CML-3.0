package mchorse.bbs_mod.graphics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.client.renderer.DynamicGpuDataStorageMapped;
import net.minecraft.util.Mth;

import org.joml.Matrix3fc;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;

import java.nio.ByteBuffer;

/** BBS preview lighting, with immutable uniform slices for nested previews. */
public final class FormLighting implements AutoCloseable
{
    public interface Host
    {
        FormLighting bbs$getFormLighting();
    }

    private DynamicGpuDataStorage<Lights> storage;

    private record Lights(Vector3f first, Vector3f second) implements DynamicGpuDataStorage.DynamicGpuData
    {
        @Override
        public void write(ByteBuffer buffer)
        {
            Std140Builder.intoBuffer(buffer).putVec3(this.first).putVec3(this.second);
        }
    }

    public static FormLighting get()
    {
        return ((Host) Minecraft.getInstance().gameRenderer).bbs$getFormLighting();
    }

    public void thumbnail()
    {
        this.apply(new Vector3f(0F, 1F, -0.2F).normalize(), new Vector3f(-0.85F, 0.85F, 1F).normalize());
    }

    public void framebuffer()
    {
        this.apply(new Vector3f(0F, 0F, 1F), new Vector3f(0F, 0F, -1F));
    }

    public void editor(Matrix4fc view)
    {
        Vector3f first = new Vector3f(0F, 0.85F, -1F).normalize();
        Vector3f second = new Vector3f(0F, 0.85F, 1F).normalize();

        view.transformDirection(first);
        view.transformDirection(second);
        this.apply(first, second);
    }

    public void world()
    {
        this.world(null, false);
    }

    /** Keeps world lighting in the same space as camera-oriented framebuffer content. */
    public void world(Matrix3fc view, boolean darkened)
    {
        Vector3f first = new Vector3f(0.2F, 1F, -0.7F).normalize();
        Vector3f second = new Vector3f(-0.2F, darkened ? -1F : 1F, 0.7F).normalize();

        if (view != null)
        {
            view.transform(first);
            view.transform(second);
        }

        this.apply(first, second);
    }

    public void entity()
    {
        this.apply(new Vector3f(0.85F, 0.85F, -1F).normalize(), new Vector3f(-0.85F, 0.85F, 1F).normalize());
    }

    /**
     * Turns the lights there are now, for a mesh whose normals stay in its own space.
     *
     * @return {@code false} when nobody knows where the lights point, and nothing was changed
     */
    public boolean turned(Matrix3fc matrix)
    {
        Vector3f[] lights = LightDirections.get(RenderSystem.getShaderLights());

        if (lights == null)
        {
            return false;
        }

        this.apply(matrix.transform(lights[0]), matrix.transform(lights[1]));

        return true;
    }

    /** Lights with two directions of the one who asks. */
    public void set(Vector3f first, Vector3f second)
    {
        this.apply(new Vector3f(first), new Vector3f(second));
    }

    private void apply(Vector3f first, Vector3f second)
    {
        if (this.storage == null)
        {
            /* Each entry is bound as its own slice; 26.3 rejects offsets below the device alignment. */
            int alignment = RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment();

            this.storage = new DynamicGpuDataStorageMapped<>("BBS preview lighting", Mth.roundToward(Lighting.UBO_SIZE, alignment), 16, GpuBuffer.USAGE_UNIFORM);
        }

        GpuBufferSlice slice = this.storage.writeData(new Lights(first, second));

        LightDirections.recordTransient(slice, first, second);
        RenderSystem.setShaderLights(slice);
    }

    public void endFrame()
    {
        if (this.storage != null)
        {
            this.storage.endFrame();
        }
    }

    @Override
    public void close()
    {
        if (this.storage != null)
        {
            this.storage.close();
            this.storage = null;
        }
    }
}
