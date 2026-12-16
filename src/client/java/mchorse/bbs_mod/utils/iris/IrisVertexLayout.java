package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.cubic.render.vao.Attributes;

import net.irisshaders.iris.pipeline.GraphicsBackend;
import net.irisshaders.iris.pipeline.transform.Glsl;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Map;

import io.github.douira.glsl_transformer.ast.node.TranslationUnit;
import io.github.douira.glsl_transformer.ast.node.declaration.DeclarationMember;
import io.github.douira.glsl_transformer.ast.node.declaration.TypeAndInitDeclaration;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.NamedLayoutQualifierPart;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.StorageQualifier;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.TypeQualifier;
import io.github.douira.glsl_transformer.ast.query.Root;

/**
 * Pre-assigns canonical OpenGL vertex attribute {@code layout(location = N)} qualifiers
 * before Iris 1.12's {@code LayoutTransformer} assigns arbitrary alphabetical locations.
 *
 * <p>This keeps BBS's retained VAOs ({@code ModelVAO}, {@code BOBJModelVAO}) aligned with
 * Iris world/shadow shaders while Iris's own {@code WorldShaderTransformer#attributes}
 * automatically reads these exact locations for vanilla draws.</p>
 */
public final class IrisVertexLayout
{
    private enum LayoutKind
    {
        NONE,
        ENTITY,
        POSITION_TEX
    }

    private record InputEntry(String name, TypeQualifier qualifier)
    {}

    private IrisVertexLayout()
    {}

    /** Assigns canonical vertex input locations on the vertex AST under OpenGL before Iris runs layout assignment. */
    public static void assignCanonicalLocations(Map<PatchShaderType, TranslationUnit> trees, boolean vulkan)
    {
        if (vulkan || trees == null || !GraphicsBackend.isOpenGL())
        {
            return;
        }

        TranslationUnit vertex = trees.get(PatchShaderType.VERTEX);

        if (vertex == null)
        {
            return;
        }

        Root root = vertex.getRoot();
        List<TypeAndInitDeclaration> declarations = root.nodeIndex.getStream(TypeAndInitDeclaration.class).toList();
        List<InputEntry> unlocated = new ArrayList<>();
        BitSet occupied = new BitSet();

        boolean hasPosition = false;
        boolean hasColor = false;
        boolean hasUv0 = false;
        boolean hasUv1 = false;
        boolean hasUv2 = false;
        boolean hasNormal = false;
        boolean hasIrisExtra = false;

        for (TypeAndInitDeclaration declaration : declarations)
        {
            TypeQualifier qualifier = declaration.getType().getTypeQualifier();

            if (!Glsl.hasStorage(qualifier, StorageQualifier.StorageType.IN))
            {
                continue;
            }

            Integer existing = readLocation(qualifier, root);

            if (existing != null && existing >= 0)
            {
                occupied.set(existing);
            }

            List<DeclarationMember> members = declaration.getMembers();

            for (DeclarationMember member : members)
            {
                String name = member.getName().getName();

                if (isPosition(name)) hasPosition = true;
                else if (isColor(name)) hasColor = true;
                else if (isUv0(name)) hasUv0 = true;
                else if (isUv1(name)) hasUv1 = true;
                else if (isUv2(name)) hasUv2 = true;
                else if (isNormal(name)) hasNormal = true;
                else if (isIrisExtra(name)) hasIrisExtra = true;
            }

            if (existing == null && members.size() == 1)
            {
                unlocated.add(new InputEntry(members.get(0).getName().getName(), qualifier));
            }
        }

        LayoutKind kind = classify(hasPosition, hasColor, hasUv0, hasUv1, hasUv2, hasNormal, hasIrisExtra);

        if (kind == LayoutKind.NONE || unlocated.isEmpty())
        {
            return;
        }

        root.indexBuildSession(() ->
        {
            for (InputEntry entry : unlocated)
            {
                int slot = canonicalSlot(kind, entry.name());

                if (slot >= 0 && !occupied.get(slot))
                {
                    Glsl.setLayout(entry.qualifier(), "location", slot);
                    occupied.set(slot);
                }
            }
        });
    }

    private static LayoutKind classify(
        boolean hasPosition, boolean hasColor, boolean hasUv0,
        boolean hasUv1, boolean hasUv2, boolean hasNormal, boolean hasIrisExtra
    )
    {
        if (hasNormal || hasUv1 || hasUv2 || hasColor || hasIrisExtra)
        {
            return hasPosition ? LayoutKind.ENTITY : LayoutKind.NONE;
        }

        if (hasPosition && hasUv0)
        {
            return LayoutKind.POSITION_TEX;
        }

        return LayoutKind.NONE;
    }

    private static int canonicalSlot(LayoutKind kind, String name)
    {
        if (kind == LayoutKind.ENTITY)
        {
            if (isPosition(name)) return Attributes.POSITION;
            if (isColor(name)) return Attributes.COLOR;
            if (isUv0(name)) return Attributes.TEXTURE_UV;
            if (isUv1(name)) return Attributes.OVERLAY_UV;
            if (isUv2(name)) return Attributes.LIGHTMAP_UV;
            if (isNormal(name)) return Attributes.NORMAL;
            if ("iris_Entity".equals(name) || "mc_Entity".equals(name)) return IrisVertexAttributes.ENTITY_ID;
            if ("mc_midTexCoord".equals(name)) return IrisVertexAttributes.MID_TEXTURE_UV;
            if ("at_tangent".equals(name)) return IrisVertexAttributes.TANGENTS;

            return -1;
        }

        if (isPosition(name)) return 0;
        if (isUv0(name)) return 1;

        return -1;
    }

    private static Integer readLocation(TypeQualifier qualifier, Root root)
    {
        NamedLayoutQualifierPart part = Glsl.layout(qualifier, "location");

        if (part == null || part.getExpression() == null)
        {
            return null;
        }

        try
        {
            return Glsl.integer(part.getExpression(), root);
        }
        catch (RuntimeException ignored)
        {
            return null;
        }
    }

    private static boolean isPosition(String name)
    {
        return "Position".equals(name) || "iris_Position".equals(name);
    }

    private static boolean isColor(String name)
    {
        return "Color".equals(name) || "iris_Color".equals(name);
    }

    private static boolean isUv0(String name)
    {
        return "UV0".equals(name) || "iris_UV0".equals(name);
    }

    private static boolean isUv1(String name)
    {
        return "UV1".equals(name) || "iris_UV1".equals(name);
    }

    private static boolean isUv2(String name)
    {
        return "UV2".equals(name) || "iris_UV2".equals(name);
    }

    private static boolean isNormal(String name)
    {
        return "Normal".equals(name) || "iris_Normal".equals(name);
    }

    private static boolean isIrisExtra(String name)
    {
        return "iris_Entity".equals(name) || "mc_Entity".equals(name)
            || "mc_midTexCoord".equals(name) || "at_tangent".equals(name);
    }
}
