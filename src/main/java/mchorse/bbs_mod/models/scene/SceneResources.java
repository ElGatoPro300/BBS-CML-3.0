package mchorse.bbs_mod.models.scene;

import java.io.IOException;

/** Reads dependencies relative to the scene source, including archive-backed assets. */
@FunctionalInterface
public interface SceneResources
{
    public byte[] read(String path) throws IOException;
}
