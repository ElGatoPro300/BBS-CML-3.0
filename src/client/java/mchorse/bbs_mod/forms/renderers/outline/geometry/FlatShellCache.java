package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.cubic.render.vao.ModelVAO;

import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The VAOs of the flat shells, kept by what makes them: the corners of the rectangle, its UV, the width and the UV mode. A form whose size changes
 * (a video, a framebuffer with an animated view) asks for a shell per size, so the cache is small and drops the one used longest ago, deleting its
 * VAO. Render thread only.
 */
public final class FlatShellCache implements AutoCloseable
{
    private static final int CAPACITY = 16;

    private final Map<Key, ModelVAO> shells = new LinkedHashMap<>(CAPACITY, 0.75F, true);

    private record Key(float[] quad, float[] uv, float grow, boolean extrapolate, boolean plainUv)
    {
        @Override
        public boolean equals(Object object)
        {
            return object instanceof Key key
                && Arrays.equals(this.quad, key.quad)
                && Arrays.equals(this.uv, key.uv)
                && this.grow == key.grow
                && this.extrapolate == key.extrapolate
                && this.plainUv == key.plainUv;
        }

        @Override
        public int hashCode()
        {
            return 31 * (31 * Arrays.hashCode(this.quad) + Arrays.hashCode(this.uv)) + Float.hashCode(this.grow) + (this.extrapolate ? 7 : 0) + (this.plainUv ? 13 : 0);
        }
    }

    /** @return the shell of this rectangle, made when it is not there; the arrays are copied, the caller may reuse them */
    public ModelVAO get(float[] quadXY, float[] uvXY, float grow, boolean extrapolate, boolean plainUv)
    {
        Key key = new Key(quadXY.clone(), uvXY.clone(), grow, extrapolate, plainUv);
        ModelVAO shell = this.shells.get(key);

        if (shell != null)
        {
            return shell;
        }

        shell = OutlineFlatShell.vao(OutlineFlatShell.build(quadXY, uvXY, grow, extrapolate, plainUv));
        this.shells.put(key, shell);
        this.trim();

        return shell;
    }

    private void trim()
    {
        Iterator<Map.Entry<Key, ModelVAO>> iterator = this.shells.entrySet().iterator();

        while (this.shells.size() > CAPACITY && iterator.hasNext())
        {
            iterator.next().getValue().delete();
            iterator.remove();
        }
    }

    @Override
    public void close()
    {
        for (ModelVAO shell : this.shells.values())
        {
            shell.delete();
        }

        this.shells.clear();
    }
}
