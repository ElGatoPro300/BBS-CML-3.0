package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Runs the deforms of a chain over the faces of a mesh: cuts them, moves their points in the order of the stack, turns the normals once at the end, and
 * leaves out the cells nobody keeps. It is the only one that does any of it, whatever the faces are of. Zero-UI.
 */
public final class GeometryDriver
{
    private GeometryDriver()
    {}

    /** A mesh of only one bone. */
    public static DeformedMesh run(GeometryMesh mesh, BoneDeform deform)
    {
        return run(mesh, (bone) -> deform);
    }

    /** @param deforms what is done to each bone, {@code null} for nothing */
    public static DeformedMesh run(GeometryMesh mesh, Function<String, BoneDeform> deforms)
    {
        List<String> bones = mesh.bones();
        Map<String, List<MeshDeform>> asked = new HashMap<>();

        for (String bone : bones)
        {
            asked.put(bone, meshDeforms(deforms.apply(bone)));
        }

        CutRest rest = mesh.cut(parts(mesh, asked), asked.values().stream().anyMatch((each) -> each.stream().anyMatch(MeshDeform::splits)));
        boolean[] kept = kept(rest, asked);

        if (bones.stream().map(deforms).noneMatch((deform) -> deform != null && deform.moves()))
        {
            return rest.write(rest.positions(), rest.normals(), kept);
        }

        float[] positions = move(rest, bones, deforms);

        return rest.write(positions, rest.normals(positions), kept);
    }

    /** The parts each edge is cut into: the most that anything that reaches one of its ends asks for. */
    private static int[] parts(GeometryMesh mesh, Map<String, List<MeshDeform>> deforms)
    {
        int[] parts = new int[mesh.edges().size()];

        for (int i = 0; i < parts.length; i++)
        {
            GeometryEdge edge = mesh.edges().get(i);
            int most = parts(edge, deforms.get(edge.boneA()));

            if (!edge.boneA().equals(edge.boneB()))
            {
                most = Math.max(most, parts(edge, deforms.get(edge.boneB())));
            }

            /* Powers of 2, so the points of a coarse cut are among the ones of a fine one */
            parts[i] = most <= 1 ? 1 : Integer.highestOneBit(Math.min(most, GeometryMesh.MAX_PARTS) - 1) * 2;
        }

        return parts;
    }

    private static int parts(GeometryEdge edge, List<MeshDeform> deforms)
    {
        int most = 1;

        for (MeshDeform each : deforms)
        {
            most = Math.max(most, each.cuts(edge));
        }

        return most;
    }

    private static List<MeshDeform> meshDeforms(BoneDeform deform)
    {
        List<MeshDeform> deforms = new ArrayList<>();

        if (deform != null)
        {
            for (GeometryDeform each : deform.chain().deforms())
            {
                if (each instanceof MeshDeform mesh)
                {
                    deforms.add(mesh);
                }
            }
        }

        return deforms;
    }

    /** A place between two bones goes with each one and stays between them, as the skin of a model does. */
    private static float[] move(CutRest rest, List<String> bones, Function<String, BoneDeform> deforms)
    {
        CutMesh cut = rest.cut();
        float[] moved = new float[rest.positions().length];

        for (String bone : bones)
        {
            int[] places = placesOf(cut, bone);
            float[] positions = move(rest, places, bone, deforms.apply(bone));

            for (int i = 0; i < places.length; i++)
            {
                float weight = cut.weight(places[i], bone);

                for (int axis = 0; axis < 3; axis++)
                {
                    moved[places[i] * 3 + axis] += positions[i * 3 + axis] * weight;
                }
            }
        }

        return moved;
    }

    private static int[] placesOf(CutMesh cut, String bone)
    {
        int[] places = new int[cut.places().size()];
        int count = 0;

        for (int place = 0; place < places.length; place++)
        {
            if (cut.weight(place, bone) > 0F)
            {
                places[count] = place;
                count += 1;
            }
        }

        return Arrays.copyOf(places, count);
    }

    /** The places of a bone as its chain leaves them: they go to the root of the form, where the deforms work, and back. */
    private static float[] move(CutRest rest, int[] places, String bone, BoneDeform deform)
    {
        float[] positions = new float[places.length * 3];

        for (int i = 0; i < places.length; i++)
        {
            System.arraycopy(rest.positions(), places[i] * 3, positions, i * 3, 3);
        }

        if (deform == null || !deform.moves())
        {
            return positions;
        }

        GeometryPoints points = new GeometryPoints(
            bone, positions, rest.cut().isSplit() ? Arrays.stream(places).mapToObj((place) -> rest.cells().get(rest.cut().cellOfPlace(place))).toList() : null
        );

        transform(positions, deform.toRoot());

        for (GeometryDeform each : deform.chain().deforms())
        {
            Matrix4f matrix = each.matrix();

            if (matrix != null)
            {
                transform(positions, matrix);
            }
            else if (each instanceof MeshDeform mesh)
            {
                mesh.move(points);
            }
        }

        transform(positions, new Matrix4f(deform.toRoot()).invert());

        for (int i = 0; i < positions.length; i++)
        {
            /* A point that is not anywhere would take its faces and the box of the limb with it */
            if (!Float.isFinite(positions[i]))
            {
                System.arraycopy(rest.positions(), places[i / 3] * 3, positions, i / 3 * 3, 3);
            }
        }

        return positions;
    }

    private static void transform(float[] positions, Matrix4f matrix)
    {
        Vector3f point = new Vector3f();

        for (int i = 0; i < positions.length; i += 3)
        {
            matrix.transformPosition(point.set(positions[i], positions[i + 1], positions[i + 2]));

            positions[i] = point.x;
            positions[i + 1] = point.y;
            positions[i + 2] = point.z;
        }
    }

    /** @return whether each cell is drawn, or {@code null} for all of them */
    private static boolean[] kept(CutRest rest, Map<String, List<MeshDeform>> deforms)
    {
        if (deforms.values().stream().noneMatch((each) -> each.stream().anyMatch(MeshDeform::choosesCells)))
        {
            return null;
        }

        boolean[] kept = new boolean[rest.cells().size()];

        for (int i = 0; i < kept.length; i++)
        {
            GeometryCell cell = rest.cells().get(i);

            kept[i] = deforms.get(cell.bone()).stream().allMatch((deform) -> deform.keeps(cell));
        }

        return kept;
    }
}
