package mchorse.bbs_mod.modifiers.smear;

import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.BoneDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryBlock;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryEdge;
import mchorse.bbs_mod.modifiers.geometry.mesh.GeometryKey;
import mchorse.bbs_mod.modifiers.geometry.mesh.MeshDeform;
import mchorse.bbs_mod.modifiers.geometry.mesh.OrderedHoles;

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
    public OrderedHoles holes()
    {
        return this.tip;
    }

    @Override
    public GeometryDeform shape()
    {
        return new SmearDeform(this.matrix);
    }

    @Override
    public boolean sticksBlocks()
    {
        return this.tip.sticksBlocks();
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
