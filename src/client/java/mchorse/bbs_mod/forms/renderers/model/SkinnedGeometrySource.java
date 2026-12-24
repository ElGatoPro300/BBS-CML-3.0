package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.bobj.BOBJBone;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.vao.BOBJModelVAO;
import mchorse.bbs_mod.forms.renderers.FormGeometry;
import mchorse.bbs_mod.modifiers.geometry.DrawnParts;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.utils.AABB;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;

import java.util.Collection;
import java.util.List;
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

    SkinnedGeometrySource(ModelInstance model, BOBJModel skinned, BiConsumer<String, List<GeometryPiece.Part>> equipment, BiConsumer<String, List<GeometryPiece.Part>> bodyParts)
    {
        super(model, equipment, bodyParts);

        this.skinned = skinned;
        this.skinned.poseMeshes();
    }

    @Override
    public Collection<String> bones()
    {
        return this.skinned.getArmature().orderedBones.stream().map((bone) -> bone.name).toList();
    }

    @Override
    public String parent(String bone)
    {
        BOBJBone parent = this.skinned.getArmature().bones.get(bone).parentBone;

        return parent == null ? null : parent.name;
    }

    @Override
    protected void addFaces(String bone, List<GeometryPiece.Part> out)
    {
        int index = this.skinned.getArmature().bones.get(bone).index;

        for (BOBJModelVAO mesh : this.skinned.getVaos())
        {
            AABB box = mesh.boxOf(index);

            if (box != null)
            {
                DrawnParts.add(out, bone, box, new Matrix4f(TURN).mul(mesh.armature.matrices[index]));
            }
        }
    }

    @Override
    void shape(FormGeometry geometry)
    {
        for (BOBJBone bone : this.skinned.getArmature().orderedBones)
        {
            Matrix4f matrix = geometry.bone(bone.name);

            /* Half a turn is its own way back */
            bone.shape = matrix == null ? null : new Matrix4f(TURN).mul(matrix).mul(TURN);
        }
    }
}
