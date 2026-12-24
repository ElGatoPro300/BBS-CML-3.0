package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Vector3f;

/**
 * An edge at rest, the same for all the faces that share it, whichever end they start from. Zero-UI.
 *
 * @param a      an end, in the space of the faces
 * @param length in blocks, without the shape keys: the cuts do not change while a face smiles
 */
public record GeometryEdge(String boneA, String boneB, Vector3f a, Vector3f b, float length)
{}
