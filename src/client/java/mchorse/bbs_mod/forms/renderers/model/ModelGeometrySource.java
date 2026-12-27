package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.bend.BendDeformer;
import mchorse.bbs_mod.cubic.bend.BendRest;
import mchorse.bbs_mod.cubic.data.model.GroupShape;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.render.CubicRenderer;
import mchorse.bbs_mod.cubic.render.ICubicRenderer;
import mchorse.bbs_mod.cubic.render.LimbMesh;
import mchorse.bbs_mod.forms.renderers.FormGeometry;
import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.PieceMatter;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySurface;
import mchorse.bbs_mod.utils.AABB;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The limbs of a cubic model. The groups an importer made of the materials of a limb are that limb, as they
 * are in the interface.
 */
final class ModelGeometrySource extends LimbGeometrySource
{
    /** A group, with the matrices it is drawn with from the root of the model. */
    private record Drawn(ModelGroup group, Matrix4f position, Matrix3f normal)
    {}

    /** By the name of the limb, the ones that hold others before them. */
    private final Map<String, ModelGroup> limbs = new LinkedHashMap<>();
    private final Map<String, List<Drawn>> drawn = new HashMap<>();
    private final Map<String, GeometryPiece.Part> faces = new HashMap<>();
    private final LimbSkins skins;
    private final Map<String, GeometrySurface> surfaces = new HashMap<>();
    /** Whether the draw leaves out by itself what the limbs lose. */
    private final boolean holesApart;

    ModelGeometrySource(ModelInstance model, Model cubic, LimbSkins skins, BiConsumer<String, List<GeometryPiece.Part>> equipment, BiConsumer<String, List<GeometryPiece.Part>> bodyParts, boolean holesApart)
    {
        super(model, equipment, bodyParts);

        this.skins = skins;
        this.holesApart = holesApart;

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

            /** The copy of a limb is as that limb was in the whole form: measured alone it would be stretched as a smaller thing. */
            @Override
            public boolean takesHidden()
            {
                return true;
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
    public boolean hasMesh()
    {
        return true;
    }

    @Override
    public float grain()
    {
        return this.model.getGrain(this.skins::of);
    }

    @Override
    public String parent(String bone)
    {
        ModelGroup parent = this.limbs.get(bone).parent;

        return parent == null ? null : limbOf(this.model, parent.id);
    }

    @Override
    protected boolean isHidden(String bone)
    {
        return this.drawn.getOrDefault(bone, List.of()).stream().noneMatch((drawn) -> drawn.group().visible);
    }

    @Override
    protected void addFaces(String bone, List<GeometryPiece.Part> out)
    {
        GeometryPiece.Part faces = this.faces(bone);

        if (faces != null)
        {
            out.add(faces.of(this.matterOf(bone)));
        }
    }

    /** The color of the pose is taken now: a body part with the same model poses it in another way. */
    private PieceMatter matterOf(String bone)
    {
        List<LimbSkins.Painted> painted = new ArrayList<>();

        for (Drawn limb : this.drawn.getOrDefault(bone, List.of()))
        {
            ModelGroup group = limb.group();

            painted.add(new LimbSkins.Painted(group.id, () -> this.model.getPaintedFaces(group), group.color.getRGBColor()));
        }

        return this.skins.matterOf(painted);
    }

    /** @return the way back from the bend of the joint of a limb, or {@code null} for a straight one */
    private static GeometryPiece.Part.Rest restOf(ModelGroup group)
    {
        ModelGroup limb = group.getLimb();
        BendDeformer deformer = limb.createDeformer();

        return deformer == null ? null : new BendRest(limb.joint, deformer, limb.initial.pivot);
    }

    /** All the groups of a limb are one thing, in the space of the first of them. */
    @Override
    public GeometryPiece.Part faces(String bone)
    {
        return this.faces.computeIfAbsent(bone, (name) ->
        {
            Vector3f min = new Vector3f(Float.MAX_VALUE);
            Vector3f max = new Vector3f(-Float.MAX_VALUE);
            Vector3f corner = new Vector3f();
            Matrix4f first = null;
            Matrix4f back = null;
            GeometryPiece.Part.Rest rest = null;

            for (Drawn limb : this.drawn.getOrDefault(name, List.of()))
            {
                AABB box = this.model.getLimbBox(limb.group());

                if (box == null)
                {
                    continue;
                }

                GeometryPiece.Part part = new GeometryPiece.Part(name, box, limb.position());

                if (first == null)
                {
                    first = limb.position();
                    back = new Matrix4f(first).invert();
                    rest = restOf(limb.group());
                }

                for (int i = 0; i < 8; i++)
                {
                    part.corner(i, corner);

                    if (back.isFinite())
                    {
                        back.transformPosition(corner);
                    }

                    min.min(corner);
                    max.max(corner);
                }
            }

            return first == null ? null : new GeometryPiece.Part(name, AABB.fromTwoPoints(min.x, min.y, min.z, max.x, max.y, max.z), back.isFinite() ? first : new Matrix4f(), back.isFinite() ? rest : null);
        });
    }

    /** It is made once: a body part with the same model poses it in another way. */
    @Override
    public GeometrySurface surface(String bone)
    {
        return this.surfaces.computeIfAbsent(bone, (name) ->
        {
            GeometrySurface surface = new GeometrySurface();

            for (Drawn limb : this.drawn.getOrDefault(name, List.of()))
            {
                BoneDeform deform = limb.group().shape == null ? null : limb.group().shape.faces();
                LimbMesh mesh = deform == null ? null : this.model.getLimbMesh(limb.group(), false);

                if (mesh != null && mesh.getDeformed() != null)
                {
                    /* The holes of a limb that is bent are somewhere else on its faces with each angle */
                    surface.add(mesh.getDeformed(), limb.position(), deform.key(), deform.body().rest() == null ? deform.pattern() : null);
                }
            }

            return surface;
        });
    }

    @Override
    void shape(FormGeometry geometry)
    {
        this.drawn.forEach((bone, groups) ->
        {
            GeometryChain chain = geometry.chain(bone);

            if (chain != null)
            {
                groups.forEach((limb) -> limb.group().shape = GroupShape.of(chain, limb.position(), limb.normal(), this.faces(bone), this.skins.of(limb.group()), this.holesApart));
            }
        });
    }
}
