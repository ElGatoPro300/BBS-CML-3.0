package mchorse.bbs_mod.forms.renderers.model;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.renderers.FormGeometry;
import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** The limbs of a model as they are posed, for the geometry modifiers, with what is worn, held and hung on them. */
abstract class LimbGeometrySource implements GeometrySource
{
    protected final ModelInstance model;
    private final BiConsumer<String, List<GeometryPiece.Part>> equipment;
    private final BiConsumer<String, List<GeometryPiece.Part>> bodyParts;

    /** @return the limb a bone is, or {@link PieceReach#FORM} when the model does not have it */
    static String limbOf(ModelInstance model, String bone)
    {
        return model.limbOf(bone);
    }

    /**
     * @param equipment adds what is worn and held at a bone
     * @param bodyParts adds what hangs from it
     */
    LimbGeometrySource(ModelInstance model, BiConsumer<String, List<GeometryPiece.Part>> equipment, BiConsumer<String, List<GeometryPiece.Part>> bodyParts)
    {
        this.model = model;
        this.equipment = equipment;
        this.bodyParts = bodyParts;
    }

    @Override
    public final List<GeometryPiece.Part> parts(String bone)
    {
        List<GeometryPiece.Part> parts = new ArrayList<>();

        this.addFaces(bone, parts);
        this.equipment.accept(bone, parts);

        return parts;
    }

    @Override
    public final List<GeometryPiece.Part> seen(String bone)
    {
        if (!this.isHidden(bone))
        {
            return this.parts(bone);
        }

        List<GeometryPiece.Part> parts = new ArrayList<>();

        this.equipment.accept(bone, parts);

        return parts;
    }

    @Override
    public final List<GeometryPiece.Part> bodyParts(String bone)
    {
        List<GeometryPiece.Part> parts = new ArrayList<>();

        this.bodyParts.accept(bone, parts);

        return parts;
    }

    /** @return the faces of a limb as one thing, or {@code null} when it has none or its points are not moved */
    @Override
    public GeometryPiece.Part faces(String bone)
    {
        return null;
    }

    /** Whether the pose hides the limb itself; the ones that hang from it are asked for one by one. */
    protected abstract boolean isHidden(String bone);

    /** Adds the faces of the limb itself. */
    protected abstract void addFaces(String bone, List<GeometryPiece.Part> out);

    /** Leaves on every limb what is done to it, until the model is posed again. */
    abstract void shape(FormGeometry geometry);
}
