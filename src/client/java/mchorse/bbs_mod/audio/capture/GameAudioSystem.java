package mchorse.bbs_mod.audio.capture;

import java.nio.ByteBuffer;

public interface GameAudioSystem
{
    boolean bbs$isCapturing();

    void bbs$beginCapture();

    void bbs$renderSamples(ByteBuffer buffer, int samples);

    void bbs$endCapture();
}
