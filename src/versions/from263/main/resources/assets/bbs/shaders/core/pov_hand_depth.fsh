#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;

layout(std140) uniform BBSPovHandDepth {
    int Stage;
    int Mode;
    float ClipScale;
    int PriorHands;
};

layout(location = 0) in vec2 uv;
layout(location = 0) out vec4 fragColor;

float preparedDepth(float prior)
{
    float world = texture(Sampler0, uv).r;
    float replays = texture(Sampler1, uv).r;
    float scene = texture(Sampler2, uv).r;
    bool previousHand = prior < 1.0 && abs(scene - prior) < 0.0000001;
    float laterWorld = scene < replays - 0.0000001 && !previousHand ? scene : 1.0;
    float selected = Mode == 3 ? (previousHand ? replays : scene) : Mode == 1 ? min(world, laterWorld)
        : Mode == 2 && replays < world - 0.0000001 ? replays : 1.0;
    float mapped = selected < 1.0 ? selected * ClipScale + (1.0 - ClipScale) * 0.5 : 1.0;
    return min(mapped, prior);
}

void main()
{
    float prior = PriorHands != 0 ? texture(Sampler3, uv).r : 1.0;
    if (Stage == 0)
    {
        gl_FragDepth = preparedDepth(prior);
    }
    else if (Stage == 1)
    {
        float observed = texture(Sampler4, uv).r;
        gl_FragDepth = observed < preparedDepth(prior) - 0.0000001 ? min(observed, prior) : prior;
    }
    else
    {
        float scene = texture(Sampler2, uv).r;
        gl_FragDepth = ClipScale < 1.0 && prior < 1.0 ? prior : min(scene, prior);
    }
    fragColor = vec4(0.0);
}
