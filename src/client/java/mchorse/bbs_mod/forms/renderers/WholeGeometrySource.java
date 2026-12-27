package mchorse.bbs_mod.forms.renderers;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;
import mchorse.bbs_mod.modifiers.geometry.GeometrySource;

import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * A form without bones, which is one thing.
 *
 * @param faces how many faces it is drawn with, when its points can be moved, or 0
 * @param drawn from the space it is measured in to the root of the form: not the identity for one that turns to the camera
 */
record WholeGeometrySource(FormRenderer<?> renderer, FormRenderingContext context, int faces, Matrix4f drawn) implements GeometrySource
{
    @Override
    public Collection<String> bones()
    {
        return List.of();
    }

    @Override
    public boolean hasMesh()
    {
        return this.faces > 0 && !FormGeometry.isTooBig(this.faces);
    }

    @Override
    public String parent(String bone)
    {
        return null;
    }

    @Override
    public List<GeometryPiece.Part> parts(String bone)
    {
        List<GeometryPiece.Part> parts = new ArrayList<>();

        this.renderer.measureShape(bone, this.drawn, parts);

        return parts;
    }

    @Override
    public List<GeometryPiece.Part> bodyParts(String bone)
    {
        return this.renderer.measureBodyParts(this.context);
    }
}
