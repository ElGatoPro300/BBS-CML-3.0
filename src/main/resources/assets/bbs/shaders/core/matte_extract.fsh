#version 150

/* The same picture over black and over white: what changes between both is what lets the background through. */

uniform sampler2D u_black;
uniform sampler2D u_white;
/* The picture that gives the color, and what it has where there is nothing */
uniform sampler2D u_color;
uniform sampler2D u_empty;
uniform float u_hasEmpty;
/* The light that something needs to be seen where the two first pictures have nothing: from none to all of it */
uniform vec2 u_lightGate;
uniform float u_premultiplied;

in vec2 v_uv;
out vec4 fragColor;

void main()
{
    vec3 through = texture(u_white, v_uv).rgb - texture(u_black, v_uv).rgb;
    float passes = clamp(max(through.r, max(through.g, through.b)), 0.0, 1.0);
    float alpha = 1.0 - passes;
    vec3 empty = u_hasEmpty > 0.5 ? texture(u_empty, v_uv).rgb : vec3(0.0);
    vec3 color = clamp(texture(u_color, v_uv).rgb - passes * empty, 0.0, 1.0);
    float light = max(color.r, max(color.g, color.b));

    if (light > alpha)
    {
        /* A glow adds light and covers nothing: it gets the least alpha that can hold its color */
        float seen = u_lightGate.y > u_lightGate.x ? smoothstep(u_lightGate.x, u_lightGate.y, light - alpha) : 1.0;
        float lit = mix(alpha, light, seen);

        color *= lit / light;
        alpha = lit;
    }

    if (alpha < 0.5 / 255.0)
    {
        fragColor = vec4(0.0);

        return;
    }

    fragColor = vec4(u_premultiplied > 0.5 ? color : clamp(color / alpha, 0.0, 1.0), alpha);
}
