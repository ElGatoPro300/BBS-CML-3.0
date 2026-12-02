package mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.ui.utils.shapes.UIShapeKeys;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.List;
import java.util.Set;

public class UIShapeKeysKeyframeFactory extends UIKeyframeFactory<ShapeKeys>
{
    private UIShapeKeys shapeKeys;

    public UIShapeKeysKeyframeFactory(Keyframe<ShapeKeys> keyframe, UIKeyframes editor)
    {
        super(keyframe, editor);

        this.shapeKeys = new UIShapeKeysEditor(this);

        UIKeyframeSheet sheet = editor != null && editor.getGraph() != null ? editor.getGraph().getSheet(keyframe) : null;
        boolean found = false;

        if (sheet != null && sheet.property != null && FormUtils.getForm(sheet.property) instanceof ModelForm form)
        {
            if (FormUtilsClient.getRenderer(form) instanceof ModelFormRenderer renderer)
            {
                ModelInstance model = renderer.getModel();

                if (model != null && model.model != null)
                {
                    Set<String> shapeKeys = model.model.getShapeKeys();

                    if (shapeKeys != null && !shapeKeys.isEmpty())
                    {
                        this.shapeKeys.setShapeKeys(model.poseGroup, shapeKeys, keyframe.getValue());
                        this.scroll.add(this.shapeKeys);

                        found = true;
                    }
                }
            }
        }

        if (!found)
        {
            /* A form with no shape keys would otherwise show nothing under the values of the keyframe */
            this.scroll.add(new UIEmptyHint());
        }
    }

    /** An icon and a text in the middle of the room that is left under the values of the keyframe, in the style of the empty timeline of the modifiers. */
    private class UIEmptyHint extends UIElement
    {
        private static final int HEIGHT = 120;
        private static final int ICON_HALF = 8;
        private static final int ICON_GAP = 8;
        private static final int LINE_GAP = 4;

        public UIEmptyHint()
        {
            this.h(HEIGHT);
        }

        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            List<String> lines = font.wrap(UIKeys.SHAPE_KEYS_EMPTY.get(), Math.max(40, this.area.w - 24));
            int bottom = Math.max(this.area.ey(), UIShapeKeysKeyframeFactory.this.scroll.area.ey());
            int lineStep = font.getHeight() + LINE_GAP;
            int textH = lines.size() * lineStep - LINE_GAP;
            int totalH = ICON_HALF * 2 + ICON_GAP + textH;
            int cx = this.area.mx();
            int top = (this.area.y + bottom) / 2 - totalH / 2;

            context.batcher.icon(Icons.SHAPES, Colors.setA(Colors.GRAY, 0.5F), cx, top + ICON_HALF, 0.5F, 0.5F);

            int ty = top + ICON_HALF * 2 + ICON_GAP;

            for (String line : lines)
            {
                context.batcher.textShadow(line, cx - font.getWidth(line) / 2, ty, Colors.setA(Colors.WHITE, 0.35F));

                ty += lineStep;
            }

            super.render(context);
        }
    }

    public static class UIShapeKeysEditor extends UIShapeKeys
    {
        private UIShapeKeysKeyframeFactory editor;

        public UIShapeKeysEditor(UIShapeKeysKeyframeFactory editor)
        {
            this.editor = editor;
        }

        @Override
        protected void changedShapeKeys(Runnable runnable)
        {
            super.changedShapeKeys(runnable);
        }

        @Override
        protected void setValue(float v)
        {
            this.editor.keyframe.preNotify();
            super.setValue(v);
            this.editor.keyframe.postNotify();
        }
    }
}
