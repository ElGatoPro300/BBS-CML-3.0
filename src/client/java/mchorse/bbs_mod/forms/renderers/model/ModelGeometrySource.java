package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.data.model.GroupShape;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.cubic.render.ICubicRenderer;
import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryChains;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;
import mchorse.bbs_mod.modifiers.runtime.PieceReach;
import mchorse.bbs_mod.utils.AABB;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The limbs of a cubic model as they are posed, for the geometry modifiers. The groups an importer made of the materials of a limb are that limb, as they
 * are in the interface.
 */
final class ModelGeometrySource implements GeometrySource
{
    /** A group whose faces are shown, with the matrices it is drawn with from the root of the model. */
    private record Drawn(ModelGroup group, Matrix4f position, Matrix3f normal)
    {}

    private final ModelInstance model;
    /** By the name of the limb, the ones that hold others before them. */
    private final Map<String, ModelGroup> limbs = new LinkedHashMap<>();
    private final Map<String, List<Drawn>> drawn = new HashMap<>();
    private final BiConsumer<String, List<GeometryPiece.Part>> equipment;
    private final BiConsumer<String, List<GeometryPiece.Part>> bodyParts;

    /** @return the limb a bone is, or {@link PieceReach#FORM} when the model does not have it */
    static String limbOf(ModelInstance model, String bone)
    {
        String owner = model.materialOwners.get(bone);

        if (owner != null && model.model.getBone(owner) != null)
        {
            return owner;
        }

        return model.model.getBone(bone) == null ? PieceReach.FORM : bone;
    }

    /**
     * @param equipment adds what is worn and held at a bone
     * @param bodyParts adds what hangs from it
     */
    ModelGeometrySource(ModelInstance model, Model cubic, BiConsumer<String, List<GeometryPiece.Part>> equipment, BiConsumer<String, List<GeometryPiece.Part>> bodyParts)
    {
        this.model = model;
        this.equipment = equipment;
        this.bodyParts = bodyParts;

        for (ModelGroup group : cubic.topGroups)
        {
            this.addLimbs(group);
        }

        CubicRenderer.processRenderModel(new ICubicRenderer()
        {
            @Override
            public boolean renderGroup(BufferBuilder builder, MatrixStack stack, ModelGroup group, Model walked)
            {
                ModelGeometrySource.this.drawn.computeIfAbsent(limbOf(model, group.id), (key) -> new ArrayList<>())
                    .add(new Drawn(group, new Matrix4f(stack.peek().getPositionMatrix()), new Matrix3f(stack.peek().getNormalMatrix())));

                return false;
            }
        }, null, new MatrixStack(), cubic);
    }

    private void addLimbs(ModelGroup group)
    {
        if (limbOf(this.model, group.id).equals(group.id))
        {
            this.limbs.put(group.id, group);
        }

        for (ModelGroup child : group.children)
        {
            this.addLimbs(child);
        }
    }

    @Override
    public Collection<String> bones()
    {
        return this.limbs.keySet();
    }

    @Override
    public String parent(String bone)
    {
        ModelGroup parent = this.limbs.get(bone).parent;

        return parent == null ? null : limbOf(this.model, parent.id);
    }

    @Override
    public List<GeometryPiece.Part> parts(String bone)
    {
        List<GeometryPiece.Part> parts = new ArrayList<>();

        for (Drawn limb : this.drawn.getOrDefault(bone, List.of()))
        {
            AABB box = this.model.getLimbBox(limb.group());

            if (box != null)
            {
                parts.add(new GeometryPiece.Part(bone, box, limb.position()));
            }
        }

        this.equipment.accept(bone, parts);

        return parts;
    }

    @Override
    public List<GeometryPiece.Part> bodyParts(String bone)
    {
        List<GeometryPiece.Part> parts = new ArrayList<>();

        this.bodyParts.accept(bone, parts);

        return parts;
    }

    /** Leaves on every limb what the chains do to it, until the model is posed again. */
    void shape(GeometryChains chains)
    {
        this.drawn.forEach((bone, groups) ->
        {
            GeometryChain chain = chains.bone(bone);
            Matrix4f matrix = chain == null ? null : chain.matrix();

            if (matrix != null)
            {
                groups.forEach((limb) -> limb.group().shape = GroupShape.of(matrix, limb.position(), limb.normal()));
            }
        });
    }
}
