package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.forms.forms.Form;

import org.joml.Vector3d;

import java.util.List;

/**
 * How an object of a project that is not a model with parts looks here.
 *
 * @param offset from where its geometry starts in the project to the origin of the form, in the axes of a model file and in units
 * @param tracks what changes in it
 */
record MineimatorProp(Form form, Vector3d offset, List<MineimatorTrack<?>> tracks)
{}
