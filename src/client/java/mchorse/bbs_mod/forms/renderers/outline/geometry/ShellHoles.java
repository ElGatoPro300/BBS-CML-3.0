package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.rendering.holes.HoleTextures;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometrySheet;
import mchorse.bbs_mod.modifiers.geometry.mesh.SheetPicture;

import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * What is left out of the triangles of an outline by the program that draws them.
 *
 * @param spots where each vertex is on the picture of the holes; it goes in the place of the overlay
 */
record ShellHoles(int[] spots, Holes holes)
{
    /** @return what is left out of vertices that are on a sheet, or {@code null} for nothing */
    static ShellHoles of(GeometrySheet sheet, int[] spots)
    {
        return sheet.picture() == null ? null : new ShellHoles(spots, holesOf(sheet));
    }

    /** @return what is left out of a sheet by the program that draws it, or {@code null} for nothing */
    static Holes holesOf(GeometrySheet sheet)
    {
        SheetPicture picture = sheet.picture();

        return picture == null ? null : new Holes(HoleTextures.of(picture.picture()), picture.amounts());
    }

    /** Runs a draw of vertices that say where they are on a sheet. */
    static void during(GeometrySheet sheet, CompiledShaderProgram program, Runnable draw)
    {
        during(sheet.picture() == null ? null : new ShellHoles(null, holesOf(sheet)), program, draw);
    }

    /** @param holes the ones of what is drawn, or {@code null} */
    static int overlayOf(ShellHoles holes, int vertex)
    {
        return holes == null ? OverlayTexture.NO_OVERLAY : holes.spots[vertex];
    }

    /** Runs a draw of the triangles. */
    static void during(ShellHoles holes, CompiledShaderProgram program, Runnable draw)
    {
        if (holes == null)
        {
            draw.run();

            return;
        }

        holes.holes.begin(program, OverlayTexture.NO_OVERLAY);

        try
        {
            draw.run();
        }
        finally
        {
            holes.holes.finish();
        }
    }
}
