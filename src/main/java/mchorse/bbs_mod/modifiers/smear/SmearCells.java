package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryBlock;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryEdge;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.MeshDeform;

import org.joml.Matrix4f;

/** The Simple smear when its end dissolves: the matrix still does all of it, and some blocks of the faces are not drawn. Zero-UI. */
record SmearCells(Matrix4f matrix, SmearTip tip) implements MeshDeform
{
    @Override
    public boolean choosesBlocks()
    {
        return true;
    }

    @Override
    public boolean sticksBlocks()
    {
        return this.tip.sticks();
    }

    @Override
    public int blocks(GeometryEdge edge)
    {
        return this.tip.blocks(edge);
    }

    @Override
    public boolean keeps(GeometryBlock block, BoneDeform bone)
    {
        return this.tip.keeps(block, bone);
    }

    @Override
    public void key(GeometryKey key)
    {
        this.tip.key(key);
    }
}
