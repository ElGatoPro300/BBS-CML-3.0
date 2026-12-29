package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorMotion;
import mchorse.bbs_mod.forms.forms.Form;

import org.joml.Vector3d;

import java.util.List;

/**
 * How an object of a project that is not a model with parts looks here.
 *
 * @param offset from where its geometry starts in the project to the origin of the form, in the axes of a model file and in units
 * @param tracks what changes in it
 * @param scale how many times bigger the form has to be
 * @param motion how it moves by itself
 */
record MineimatorProp(Form form, Vector3d offset, List<MineimatorTrack<?>> tracks, double scale, MineimatorMotion motion)
{
    MineimatorProp(Form form, Vector3d offset, List<MineimatorTrack<?>> tracks)
    {
        this(form, offset, tracks, 1D);
    }

    MineimatorProp(Form form, Vector3d offset, List<MineimatorTrack<?>> tracks, double scale)
    {
        this(form, offset, tracks, scale, MineimatorMotion.NONE);
    }
}
