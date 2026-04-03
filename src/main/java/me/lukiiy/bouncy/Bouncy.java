package me.lukiiy.bouncy;

import io.papermc.paper.event.entity.EntityKnockbackEvent;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

public final class Bouncy extends JavaPlugin implements Listener {
    public double bounciness = .85;
    public double friction = .9;

    public float knockbackMult = 9;
    private static final double MIN_SPEED = 0.06;

    private static final double COLLISION_THRESHOLD = 1.0E-4;

    public static final Set<EntityType> BOUNCY_TYPES = EnumSet.of(EntityType.MANNEQUIN, EntityType.PLAYER, EntityType.ZOMBIE);

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);

        getServer().getGlobalRegionScheduler().runAtFixedRate(this, (task) -> {
            Set<LivingEntity> bouncyEntities = getServer().getOnlinePlayers().stream().map(Player::getWorld).collect(Collectors.toSet()).stream().flatMap(world -> world.getLivingEntities().stream()).filter(e -> isBouncy(e) && !e.isDead()).collect(Collectors.toSet());

            bouncyEntities.forEach(it -> {
                if (it instanceof Player p && p.isFlying()) return;

                Vector vel = it.getVelocity();
                double vx = vel.getX();
                double vy = vel.getY();
                double vz = vel.getZ();

                if (it.isOnGround() && vy <= 0.0 && Math.pow(vx, 2) + Math.pow(vy, 2) + Math.pow(vz, 2) < Math.pow(MIN_SPEED, 2)) return;

                World world = it.getWorld();
                BoundingBox box = it.getBoundingBox();

                boolean hitX = vx != 0.0 && collides(world, shifted(box, vx, 0, 0));
                boolean hitY = vy > 0.0 && collides(world, shifted(box, 0, vy, 0)); // ceilings only
                boolean hitZ = vz != 0.0 && collides(world, shifted(box, 0, 0, vz));

                if (!hitX && !hitY && !hitZ) return;

                if (hitX) vx = -vx * bounciness;
                if (hitY) vy = -vy * bounciness;
                if (hitZ) vz = -vz * bounciness;

                if (hitX) vx *= friction;
                if (hitY) vy *= friction;
                if (hitZ) vz *= friction;

                it.setVelocity(new Vector(vx, vy, vz));
            });
        }, 1L, 1L);
    }

    private boolean isBouncy(Entity entity) {
        return BOUNCY_TYPES.contains(entity.getType());
    }

    private BoundingBox shifted(BoundingBox box, double x, double y, double z) {
        return new BoundingBox(box.getMinX() + x, box.getMinY() + y, box.getMinZ() + z, box.getMaxX() + x, box.getMaxY() + y, box.getMaxZ() + z);
    }

    private boolean collides(World world, BoundingBox box) {
        int minX = (int) Math.floor(box.getMinX() - COLLISION_THRESHOLD);
        int minY = (int) Math.floor(box.getMinY() - COLLISION_THRESHOLD);
        int minZ = (int) Math.floor(box.getMinZ() - COLLISION_THRESHOLD);
        int maxX = (int) Math.floor(box.getMaxX() + COLLISION_THRESHOLD);
        int maxY = (int) Math.floor(box.getMaxY() + COLLISION_THRESHOLD);
        int maxZ = (int) Math.floor(box.getMaxZ() + COLLISION_THRESHOLD);

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (!block.isSolid()) continue;

                    if (block.getBoundingBox().overlaps(box)) return true;
                }
            }
        }

        return false;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void fall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL) return;

        Entity entity = e.getEntity();
        if (!isBouncy(entity)) return;

        e.setCancelled(true);

        entity.broadcastHurtAnimation(entity.getWorld().getPlayers().stream().filter(p -> !p.equals(entity)).toList());
        entity.getWorld().playSound(entity.getLocation(), Sound.ENTITY_GENERIC_HURT, .5f, .75f);

        float fallDist = entity.getFallDistance();

        getServer().getScheduler().runTask(this, () -> {
            if (!entity.isValid()) return;

            Vector vel = entity.getVelocity();
            double bounceY = Math.sqrt(.16 * Math.max(fallDist, .5)) * bounciness;

            entity.setVelocity(new Vector(vel.getX() * friction, bounceY, vel.getZ() * friction));
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void knock(EntityKnockbackEvent event) {
        if (!isBouncy(event.getEntity())) return;

        Vector kb = event.getKnockback();

        event.setKnockback(new Vector(kb.getX() * knockbackMult, Math.max(1, kb.getY()) * knockbackMult / 2, kb.getZ() * knockbackMult));
    }
}
