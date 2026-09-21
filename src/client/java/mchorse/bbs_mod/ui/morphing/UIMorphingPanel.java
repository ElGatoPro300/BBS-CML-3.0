package mchorse.bbs_mod.ui.morphing;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.morphing.IMorphProvider;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.forms.UIFormPalette;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.morphing.camera.MorphPreviewSession;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

import net.minecraft.client.MinecraftClient;

public class UIMorphingPanel extends UIDashboardPanel
{
    public UIFormPalette palette;
    public UIIcon demorph;
    public UIIcon fromMob;
    public UIMorphPreviewCard previewCard;

    private final MorphPreviewSession previewSession;

    public UIMorphingPanel(UIDashboard dashboard)
    {
        super(dashboard);

        this.palette = new UIFormPalette(this::setForm);
        this.palette.updatable().cantExit();
        this.palette.full(this);
        this.palette.canModify();

        this.previewCard = new UIMorphPreviewCard();
        this.previewSession = new MorphPreviewSession(this.previewCard);
        MorphPreviewLayout.mount(this.palette.list, this.previewCard);

        this.demorph = new UIIcon(Icons.POSE, (b) ->
        {
            this.palette.setSelected(null);
            this.setForm(null);
        });
        this.demorph.tooltip(UIKeys.MORPHING_DEMORPH, Direction.BOTTOM);
        this.demorph.wh(18, 18);

        this.fromMob = new UIIcon(Icons.MORPH, (b) ->
        {
            Form form = Morph.getMobForm(MinecraftClient.getInstance().player);

            if (form != null)
            {
                this.palette.setSelected(form);
                this.setForm(form);
            }
        });
        this.fromMob.tooltip(UIKeys.MORPHING_FROM_MOB, Direction.BOTTOM);
        this.fromMob.wh(18, 18);

        this.palette.list.actions.add(this.fromMob, this.demorph);

        this.add(this.palette);
    }

    private void setForm(Form form)
    {
        ClientNetwork.sendPlayerForm(form);
    }

    @Override
    public void appear()
    {
        super.appear();

        this.palette.list.forms.scroll.scrollSpeed = 40;

        Morph morph = MinecraftClient.getInstance().player == null ? null
            : ((IMorphProvider) MinecraftClient.getInstance().player).getMorph();

        this.palette.list.setupForms(BBSModClient.getFormCategories());
        this.palette.setSelected(morph != null ? morph.getForm() : null);

        this.previewCard.reset();
    }

    @Override
    public void startRenderFrame(float tickDelta)
    {
        super.startRenderFrame(tickDelta);

        this.previewSession.update(!this.palette.editor.isEditing() && this.dashboard.main.isVisible(), this.getContext());
    }

    @Override
    public void render(UIContext context)
    {
        this.previewCard.setVisible(!this.palette.editor.isEditing());

        super.render(context);
    }

    @Override
    public void disappear()
    {
        this.previewSession.close();

        super.disappear();
    }

    @Override
    public void close()
    {
        this.previewSession.close();

        super.close();
    }
}
