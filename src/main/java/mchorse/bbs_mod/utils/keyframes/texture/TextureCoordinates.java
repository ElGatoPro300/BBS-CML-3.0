package mchorse.bbs_mod.utils.keyframes.texture;

public interface TextureCoordinates
{
    int width();

    int height();

    float u(int pixelX, int pixelY);

    float v(int pixelX, int pixelY);

    float z(int pixelX, int pixelY);

    boolean isMapped(int pixelX, int pixelY);
}
