package mchorse.bbs_mod.modifiers.geometry.mesh;

/**
 * A face at rest: a triangle, or four corners that are a parallelogram, as any other four are drawn as two triangles that are not on one plane. Zero-UI.
 *
 * @param piece   what it is a part of in its bone (a cube, or all the meshes together), counted from 0
 * @param source  the first of the triangles it was given as
 * @param corners the corners of the mesh it has, in the order they are drawn, 3 or 4. They are read and never changed
 */
public record GeometryFace(int piece, int source, int[] corners)
{}
