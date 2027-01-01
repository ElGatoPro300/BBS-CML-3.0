package mchorse.bbs_mod.platform;

import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

/** A projectile without tracked data, with what hitting something does in this version of the game. */
public abstract class PlatformProjectile extends CommandedProjectile
{
    public PlatformProjectile(EntityType<? extends Projectile> type, Level world)
    {
        super(type, world);
    }

    @Override
    protected void defineSynchedData()
    {}

    /** What is in the way from where it is to where it goes. */
    protected HitResult findHit()
    {
        return ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity, ClipContext.Block.COLLIDER);
    }

    /** Whether arrows bounce off the entity. */
    protected static boolean deflects(Entity entity)
    {
        return entity.getType().is(EntityTypeTags.DEFLECTS_ARROWS);
    }

    /** The enchantments of both, after the damage. */
    protected static void afterDamage(LivingEntity target, Entity owner)
    {
        if (owner instanceof LivingEntity living)
        {
            EnchantmentHelper.doPostHurtEffects(target, living);
            EnchantmentHelper.doPostDamageEffects(living, target);
        }
    }
}
