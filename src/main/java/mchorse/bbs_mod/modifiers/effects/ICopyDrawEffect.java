package mchorse.bbs_mod.modifiers.effects;

/**
 * Marker of an extra draw step a modifier may ask for on a copy (a shader
 * pass, for instance). The renderer that draws copies defines what it can run;
 * the domain only carries the request on the {@link InstanceDrawState}.
 */
public interface ICopyDrawEffect
{
}
