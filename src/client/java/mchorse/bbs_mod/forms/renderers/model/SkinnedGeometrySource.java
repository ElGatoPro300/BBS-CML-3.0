package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.forms.renderers.FormGeometry;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.DeformedMesh;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySurface;
import mchorse.bbs_mod.utils.AABB;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The bones of a skinned model. A vertex belongs to the bone that moves it the most when it is measured, and takes the shape of every bone that moves it when
 * it is drawn, so a joint stays closed. The worn armor of an emoticon follows the bones as the skin does.
 */
final class SkinnedGeometrySource extends LimbGeometrySource
{
    /** A mesh is drawn turned once more than the root its bones are captured in. */
    private static final Matrix4f TURN = new Matrix4f().rotateY(MathUtils.PI);

    private final BOBJModel skinned;
    private final LimbSkins skins;
    /** The faces of each bone before anything is done to it: the matrices of the mesh have it once the model is drawn. */
    private final Map<String, List<GeometryPiece.Part>> posed = new HashMap<>();
    private final Map<String, GeometrySurface> surfaces = new HashMap<>();
    /** Whether the draw leaves out by itself what the mesh loses. */
    private final boolean holesApart;

    SkinnedGeometrySource(ModelInstance model, BOBJModel skinned, LimbSkins skins, BiConsumer<String, List<GeometryPiece.Part>> equipment, BiConsumer<String, List<GeometryPiece.Part>> bodyParts, boolean holesApart)
    {
        super(model, equipment, bodyParts);

        this.holesApart = holesApart;

        this.skinned = skinned;
        this.skins = skins;
        this.skinned.poseMeshes();

        for (BOBJBone bone : skinned.getArmature().orderedBones)
        {
            this.posed.put(bone.name, this.facesOf(bone));
        }
    }

    @Override
    public Collection<String> bones()
    {
        return this.skinned.getArmature().orderedBones.stream().map((bone) -> bone.name).toList();
    }

    @Override
    public String parent(String bone)
    {
        BOBJBone at = this.skinned.getArmature().bones.get(bone);

        return at == null || at.parentBone == null ? null : at.parentBone.name;
    }

    @Override
    public boolean hasMesh()
    {
        return true;
    }

    @Override
    protected boolean isHidden(String bone)
    {
        BOBJBone at = this.skinned.getArmature().bones.get(bone);

        return at != null && !at.visible;
    }

    /** What goes with no bone is asked for too, when the whole form is one piece. */
    @Override
    protected void addFaces(String bone, List<GeometryPiece.Part> out)
    {
        out.addAll(this.posed.getOrDefault(bone, List.of()));
    }

    /**
     * The faces of a bone in each mesh, at rest, in blocks and turned as the mesh is drawn: the front of a limb is then on the same side of its box as in a cubic
     * model, and a limb that spins in place smears the same way.
     */
    private List<GeometryPiece.Part> facesOf(BOBJBone bone)
    {
        List<GeometryPiece.Part> faces = new ArrayList<>();
        int index = bone.index;

        for (BOBJModelVAO mesh : this.skinned.getVaos())
        {
            AABB box = mesh.getBoxes().boxOf(index);

            if (box != null)
            {
                float unit = mesh.unitOf(index);

                DrawnParts.add(
                    faces, bone.name, new AABB((-box.x - box.w) * unit, box.y * unit, (-box.z - box.d) * unit, box.w * unit, box.h * unit, box.d * unit),
                    new Matrix4f(TURN).mul(mesh.armature.matrices[index]).mul(TURN).scale(1F / unit),
                    this.skins.matterOf(List.of(new LimbSkins.Painted(bone.name, () -> mesh.getBoxes().getPaintedFaces(index), Colors.WHITE)))
                );
            }
        }

        return faces;
    }

    /** All the meshes of a bone are one thing, in the space of the first of them. */
    @Override
    public GeometryPiece.Part faces(String bone)
    {
        List<GeometryPiece.Part> parts = new ArrayList<>();

        this.addFaces(bone, parts);

        return parts.size() < 2 ? parts.isEmpty() ? null : parts.get(0) : together(bone, parts);
    }

    /** The points of the file are not turned as the box is. */
    @Override
    public GeometryPiece.Part skin(String bone)
    {
        GeometryPiece.Part faces = this.faces(bone);

        if (faces == null)
        {
            return null;
        }

        AABB box = faces.box();

        return new GeometryPiece.Part(bone, new AABB(-box.x - box.w, box.y, -box.z - box.d, box.w, box.h, box.d), new Matrix4f(faces.matrix()).mul(TURN));
    }

    /** It is made once: a body part with the same model poses it in another way. */
    @Override
    public GeometrySurface surface(String bone)
    {
        BOBJBone at = this.skinned.getArmature().bones.get(bone);

        return at == null ? null : this.surfaces.computeIfAbsent(bone, (name) ->
        {
            GeometrySurface surface = new GeometrySurface();

            for (BOBJModelVAO mesh : this.skinned.getVaos())
            {
                DeformedMesh faces = mesh.facesOf(at.index);

                if (faces == null && mesh.armature.deforms() != null)
                {
                    /* The draw waits in a queue: it is posed now, and again then if another one came before */
                    this.skinned.poseMeshes();
                    mesh.updateMesh(null);
                    faces = mesh.facesOf(at.index);
                }

                if (faces != null)
                {
                    /* A matrix that does all of it is in the pose already, and the root is where nothing was done */
                    surface.add(faces, at.shape == null ? TURN : new Matrix4f(TURN).mul(new Matrix4f(at.shape).invert()));
                }
            }

            return surface;
        });
    }

    private static GeometryPiece.Part together(String bone, List<GeometryPiece.Part> parts)
    {
        Matrix4f first = parts.get(0).matrix();
        Matrix4f back = new Matrix4f(first).invert();
        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);
        Vector3f corner = new Vector3f();

        for (GeometryPiece.Part part : parts)
        {
            for (int i = 0; i < 8; i++)
            {
                back.transformPosition(part.corner(i, corner));
                min.min(corner);
                max.max(corner);
            }
        }

        /* One that is flattened to nothing has no space of its own */
        return back.isFinite() ? new GeometryPiece.Part(bone, AABB.fromTwoPoints(min.x, min.y, min.z, max.x, max.y, max.z), first) : parts.get(0);
    }

    /**
     * What the points a bone pulls are of. One that pulls some without being the main one of any (the twist of a forearm) has no faces: it takes the ones of the closest bone it hangs from,
     * or of the first one that hangs from it, or its part of those points would stay out of the curve.
     */
    private GeometryPiece.Part bodyOf(BOBJBone bone)
    {
        GeometryPiece.Part body = this.faces(bone.name);

        if (body != null || !this.skinned.boneDeformsMesh(bone.index))
        {
            return body;
        }

        for (BOBJBone parent = bone.parentBone; parent != null && body == null; parent = parent.parentBone)
        {
            body = this.faces(parent.name);
        }

        for (BOBJBone other : this.skinned.getArmature().orderedBones)
        {
            for (BOBJBone parent = other.parentBone; parent != null && body == null; parent = parent.parentBone)
            {
                body = parent == bone ? this.faces(other.name) : null;
            }
        }

        return body;
    }

    @Override
    void shape(FormGeometry geometry)
    {
        for (BOBJBone bone : this.skinned.getArmature().orderedBones)
        {
            GeometryChain chain = geometry.chain(bone.name);
            /* The vertices are in the space of the armature once they are posed */
            BoneDeform deform = chain == null || !chain.needsMesh() ? null : BoneDeform.of(chain, TURN, this.bodyOf(bone));
            Matrix4f matrix = deform != null && deform.moves() ? null : geometry.bone(bone.name);

            /* Half a turn is its own way back */
            bone.shape = matrix == null ? null : new Matrix4f(TURN).mul(matrix).mul(TURN);
            bone.deform = deform;
            bone.holesApart = this.holesApart && deform != null;
        }
    }
}
