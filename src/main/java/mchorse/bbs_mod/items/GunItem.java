package mchorse.bbs_mod.items;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.entity.GunProjectileEntity;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.platform.EntityActions;
import mchorse.bbs_mod.platform.PlatformUseItem;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class GunItem extends PlatformUseItem
{
    public static Entity actor;

    public GunItem(Properties settings)
    {
        super(settings);
    }

    @Override
    protected boolean onUse(Level world, Player user, InteractionHand hand)
    {
        Entity owner = actor == null ? user : actor;
        ItemStack stack = user.getItemInHand(hand);
        GunProperties properties = this.getProperties(stack);

        /* Launch the player */
        if (properties.launch)
        {
            Vec3 rotationVector = owner.getLookAngle().scale(properties.launchPower);

            if (properties.launchAdditive)
            {
                owner.push(rotationVector.x, rotationVector.y, rotationVector.z);
            }
            else
            {
                owner.setDeltaMovement(rotationVector);
            }

            return true;
        }

        if (!world.isClientSide())
        {
            /* Shoot projectiles */
            int projectiles = Math.max(properties.projectiles, 1);

            for (int i = 0; i < projectiles; i++)
            {
                GunProjectileEntity projectile = new GunProjectileEntity(BBSMod.GUN_PROJECTILE_ENTITY, world);
                float yaw = owner.getYHeadRot() + (float) (properties.scatterY * (Math.random() - 0.5D));
                float pitch = owner.getXRot() + (float) (properties.scatterX * (Math.random() - 0.5D));

                projectile.setProperties(properties);
                projectile.setForm(FormUtils.copy(properties.projectileForm));
                projectile.setPosRaw(owner.getX(), owner.getY() + owner.getEyeHeight(owner.getPose()), owner.getZ());
                projectile.shootFromRotation(owner, pitch, yaw, 0F, properties.speed, 0F);
                projectile.refreshDimensions();

                world.addFreshEntity(projectile);
            }

            if (!properties.cmdFiring.isEmpty())
            {
                owner.level().getServer().getCommands().performPrefixedCommand(EntityActions.commands(owner), properties.cmdFiring);
            }
        }

        return false;
    }

    private GunProperties getProperties(ItemStack stack)
    {
        return GunProperties.get(stack);
    }
}
