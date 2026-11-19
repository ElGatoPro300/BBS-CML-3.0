package mchorse.bbs_mod.ui.forms.editors.utils;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.forms.renderers.utils.MatrixCache;

/** Explicit scene placement shared by drawing, native picking and gizmo matrix queries. */
public interface IFormPreviewScene
{
    boolean supports(Form form);

    void setupCamera(UIPickableFormRenderer renderer);

    void render(Form form, FormRenderingContext context);

    MatrixCache collectMatrices(Form form, IEntity entity, float transition);
}
