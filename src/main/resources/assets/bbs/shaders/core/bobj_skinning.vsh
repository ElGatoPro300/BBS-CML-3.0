#version 150

in vec3 bindPosition;
in vec3 bindNormal;
in vec4 weights;
in ivec4 boneIndices;

uniform mat4 bones[BBS_BONE_COUNT];
#if BBS_TURNS
uniform mat3 turns[BBS_BONE_COUNT];
#endif

out vec3 skinnedPosition;
out vec3 skinnedNormal;

void main()
{
    vec4 position = vec4(0.0);
    vec3 normal = vec3(0.0);
    bool weighted = false;

    for (int slot = 0; slot < 4; slot++)
    {
        if (weights[slot] > 0.0)
        {
            mat4 bone = bones[boneIndices[slot]];
            position += (bone * vec4(bindPosition, 1.0)) * weights[slot];
#if BBS_TURNS
            normal += (turns[boneIndices[slot]] * bindNormal) * weights[slot];
#else
            normal += (mat3(bone) * bindNormal) * weights[slot];
#endif
            weighted = true;
        }
    }

    skinnedPosition = weighted ? position.xyz / position.w : bindPosition;
    skinnedNormal = weighted ? normal : bindNormal;
}
