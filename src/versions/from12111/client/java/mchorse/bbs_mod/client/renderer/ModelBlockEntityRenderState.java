package mchorse.bbs_mod.client.renderer;

import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.utils.pose.Transform;

import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;

public class ModelBlockEntityRenderState extends BlockEntityRenderState
{
    public ModelBlockEntity entity;
    public float tickDelta;
    public Form form;
    public Transform transform;
    public boolean lookAt;
    public boolean shadow;
}
