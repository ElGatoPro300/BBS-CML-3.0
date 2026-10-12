package mchorse.bbs_mod.audio.capture;

import java.nio.ByteBuffer;

/** Scoped OpenAL loopback control on Minecraft's sound engine instance. */
public interface GameAudioEngine
{
    void bbs$setCapture(boolean capture);

    boolean bbs$isCapturing();

    void bbs$renderSamples(ByteBuffer buffer, int samples);
}
