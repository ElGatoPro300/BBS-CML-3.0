package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.platform.Programs;

import com.mojang.blaze3d.opengl.GlProgram;

import org.lwjgl.opengl.GL20;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Default-block uniform locations of a linked program, resolved once per program
 * instead of querying the driver by name on every retained mesh draw.
 */
public final class UniformLocations
{
    public static final int SAMPLERS = 8;

    /* Keyed by program identity; entries are dropped once reloaded programs are collected. */
    private static final Map<GlProgram, UniformLocations> CACHE = new WeakHashMap<>();

    public final int normalMat;
    public final int modelViewMat;
    public final int projMat;
    public final int colorModulator;
    public final int viewRotationMat;
    public final int irisModelViewInverse;
    public final int irisNormalMat;
    public final int[] samplers = new int[SAMPLERS];

    public static UniformLocations get(GlProgram program)
    {
        return CACHE.computeIfAbsent(program, UniformLocations::new);
    }

    public static UniformLocations get(GpuProgram program)
    {
        return get(Programs.vanilla(program));
    }

    private UniformLocations(GlProgram program)
    {
        int id = program.getProgramId();

        this.normalMat = GL20.glGetUniformLocation(id, "NormalMat");
        this.modelViewMat = GL20.glGetUniformLocation(id, "ModelViewMat");
        this.projMat = GL20.glGetUniformLocation(id, "ProjMat");
        this.colorModulator = GL20.glGetUniformLocation(id, "ColorModulator");
        this.viewRotationMat = GL20.glGetUniformLocation(id, "ViewRotationMat");
        this.irisModelViewInverse = GL20.glGetUniformLocation(id, "iris_ModelViewMatInverse");
        this.irisNormalMat = GL20.glGetUniformLocation(id, "iris_NormalMat");

        for (int i = 0; i < SAMPLERS; i++)
        {
            this.samplers[i] = GL20.glGetUniformLocation(id, "Sampler" + i);
        }
    }
}
