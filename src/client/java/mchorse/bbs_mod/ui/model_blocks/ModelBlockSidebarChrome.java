package mchorse.bbs_mod.ui.model_blocks;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;

/**
 * Surface chrome elements and undo host bridge for {@link UIModelBlockPanel}.
 */
final class ModelBlockSidebarChrome
{
    private ModelBlockSidebarChrome()
    {}

    static UIElement createOutlinerHeader()
    {
        return new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.area);
                }
                else
                {
                    this.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.y + 1, outline);
                context.batcher.box(this.area.x, this.area.ey() - 1, this.area.ex(), this.area.ey(), outline);
                super.render(context);
            }
        };
    }

    static UIRenderable createSidebarBackground(UIElement rightSidebar, UIElement outliner)
    {
        return new UIRenderable((context) ->
        {
            if (rightSidebar.isVisible())
            {
                int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, rightSidebar.area);
                }
                else
                {
                    rightSidebar.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.box(rightSidebar.area.x, rightSidebar.area.y, rightSidebar.area.ex(), rightSidebar.area.y + 1, outline);
                context.batcher.box(rightSidebar.area.x, rightSidebar.area.y, rightSidebar.area.x + 1, rightSidebar.area.ey(), outline);

                int sy = outliner.area.ey();

                context.batcher.box(rightSidebar.area.x, sy, rightSidebar.area.ex(), sy + 1, outline);
            }
        });
    }

    static UIElement createIconsBar()
    {
        return new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

                if (BBSSettings.isSurfaceBlur())
                {
                    UIHomeBackground.renderAuroraSurface(context, this.area);
                }
                else
                {
                    this.area.render(context.batcher, BBSSettings.surfaceDark());
                }

                context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), outline);
                super.render(context);
            }
        };
    }

    static ModelBlockUndoHandler.Host createUndoHost(UIModelBlockPanel panel)
    {
        return new ModelBlockUndoHandler.Host()
        {
            @Override
            public ModelBlockEntity getModelBlock()
            {
                return panel.getModelBlock();
            }

            @Override
            public Iterable<ModelBlockEntity> listModelBlocks()
            {
                return panel.modelBlocks.getList();
            }

            @Override
            public void selectModelBlock(ModelBlockEntity entity)
            {
                panel.selectModelBlockWithoutUndoReset(entity);
            }

            @Override
            public void refillInspector()
            {
                if (panel.getModelBlock() != null)
                {
                    panel.fillData();
                }
            }

            @Override
            public void markDirty(ModelBlockEntity entity)
            {
                panel.markDirty(entity);
            }

            @Override
            public void saveIfNotEditing(ModelBlockEntity entity)
            {
                panel.saveIfNotEditing(entity);
            }
        };
    }
}
