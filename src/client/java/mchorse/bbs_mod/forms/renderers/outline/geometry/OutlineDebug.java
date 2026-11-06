package mchorse.bbs_mod.forms.renderers.outline.geometry;

import net.minecraft.client.gl.ShaderProgram;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;

/**
 * TEMPORARY diagnostic of the glint over the outline (Geometry): writes to the log, at most once every few seconds, the state of the
 * graphics pipeline at the moments a shell is drawn. Remove it when the cause of the glint on hidden faces is found.
 */
final class OutlineDebug
{
    private static final Logger LOGGER = LoggerFactory.getLogger("BBS/OutlineDebug");
    private static final long INTERVAL_MS = 3000L;
    private static long last;
    private static boolean open;

    private OutlineDebug()
    {}

    /** Starts a report if the interval has passed; the points that follow in the same frame are written too. */
    static void begin(String label)
    {
        long now = System.currentTimeMillis();

        open = now - last >= INTERVAL_MS;

        if (open)
        {
            last = now;
            LOGGER.info("---- {} ----", label);
        }
    }

    /** Whether the glint over the outline is replaced by the sides of the shell in flat colors (-Dbbs.outline.debugfaces=true). */
    static boolean faces()
    {
        return Boolean.getBoolean("bbs.outline.debugfaces");
    }

    /** The flat color of each side: front red, right green, back blue, left yellow, top magenta, bottom cyan. */
    static final float[] SIDE_COLORS = {
        1F, 0F, 0F, 1F, 0F, 1F, 0F, 1F, 0F, 0F, 1F, 1F, 1F, 1F, 0F, 1F, 1F, 0F, 1F, 1F, 0F, 1F, 1F, 1F
    };

    static void end()
    {
        open = false;
    }

    static void point(String where, ShaderProgram program)
    {
        if (!open)
        {
            return;
        }

        LOGGER.info("{}: program={} cull={} cullFace={} frontFace={} depthTest={} depthFunc={} depthMask={} blend={} colorMask={} polyOffset={}",
            where, program == null ? "null" : program.getName(), GL11.glIsEnabled(GL11.GL_CULL_FACE), name(GL11.glGetInteger(GL11.GL_CULL_FACE_MODE)),
            name(GL11.glGetInteger(GL11.GL_FRONT_FACE)), GL11.glIsEnabled(GL11.GL_DEPTH_TEST), name(GL11.glGetInteger(GL11.GL_DEPTH_FUNC)),
            GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK), GL11.glIsEnabled(GL11.GL_BLEND), colorMask(), GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL));
    }

    static void note(String text, Object... values)
    {
        if (open)
        {
            LOGGER.info(text, values);
        }
    }

    private static String colorMask()
    {
        ByteBuffer mask = BufferUtils.createByteBuffer(4);

        GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, mask);

        return (mask.get(0) != 0 ? "r" : "-") + (mask.get(1) != 0 ? "g" : "-") + (mask.get(2) != 0 ? "b" : "-") + (mask.get(3) != 0 ? "a" : "-");
    }

    private static String name(int value)
    {
        return switch (value)
        {
            case GL11.GL_FRONT -> "FRONT";
            case GL11.GL_BACK -> "BACK";
            case GL11.GL_FRONT_AND_BACK -> "FRONT_AND_BACK";
            case GL11.GL_CW -> "CW";
            case GL11.GL_CCW -> "CCW";
            case GL11.GL_LEQUAL -> "LEQUAL";
            case GL11.GL_EQUAL -> "EQUAL";
            case GL11.GL_LESS -> "LESS";
            case GL11.GL_ALWAYS -> "ALWAYS";
            default -> String.valueOf(value);
        };
    }
}
