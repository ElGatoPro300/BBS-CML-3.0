package mchorse.bbs_mod.api.client.events;

import mchorse.bbs_mod.cubic.model.ModelManager;
import mchorse.bbs_mod.cubic.model.loaders.IModelLoader;

import java.util.function.Supplier;

/**
 * Posted on the client before model loaders are initialized.
 */
public class RegisterModelLoadersEvent
{
    public void register(Supplier<IModelLoader> factory)
    {
        ModelManager.registerLoader(factory);
    }
}
