package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSRendering;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;

/** The two lights of the world. Before 1.21 they are turned with the view of the camera, as the vertices already are. */
public final class WorldLights
{
    private WorldLights()
    {}

    public static void level(Vector3f first, Vector3f second, Matrix4f view)
    {
        RenderSystem.setupLevelDiffuseLighting(first, second, view);
    }

    public static void nether(Matrix4f view)
    {
        Lighting.setupNetherLevel(view);
    }

    /** The lights of an entity that is drawn in a slot of the interface. */
    public static void slot()
    {
        Lighting.setupFor3DItems();
    }

    /** A block entity is about to be drawn by the game, which has its lights already, in the space of the camera. */
    public static void blockEntity()
    {}

    /** The one of the flat items of the interface. */
    public static void flat()
    {
        Lighting.setupForFlatItems();
    }

    /** The ones of a mesh that the program of the forms lights, which the game keeps set here. */
    public static void entity()
    {
    }

    /** The ones of the world again, after what a preview set. */
    public static void restored()
    {
        BBSRendering.setupMatchingWorldDiffuseLighting();
    }
}
