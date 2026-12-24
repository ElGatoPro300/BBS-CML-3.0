#ifndef BBS_BBS_BODY_MASK_GLSL
#define BBS_BBS_BODY_MASK_GLSL

#include <bbs:depth_convention.glsl>

/* The cut of an outline by the silhouette of the body of the form, by the screen coordinate, for the draws that the body does not paint over (see OutlineCut). */
uniform sampler2D Sampler3;

/* mode: 0 no cut; 1 the silhouette, whose alpha is set where the body is; 2 the depth of the body, which also leaves out what is behind it.
   opacity: how much of what is over the body is drawn, 0 for an outline around the form, 1 for one around every cube, in between the opacity of its inner lines (MaskedOpacity in the block of each program).
   Returns the opacity the fragment is drawn with, 0 to discard it */
float bbsBodyMaskShown(int mode, float opacity)
{
    if (mode == 0)
    {
        return 1.0;
    }

    vec4 body = texelFetch(Sampler3, ivec2(gl_FragCoord.xy), 0);

    if (mode == 2 ? body.r <= DEPTH_FARTHEST : body.a <= 0.01)
    {
        return 1.0;
    }

    return mode == 2 && depthCloser(body.r, gl_FragCoord.z) ? 0.0 : opacity;
}

#endif
