package me.lukiiy.bouncy;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class Bouncy extends JavaPlugin implements Listener {
    public double bounciness = .85;
    public double friction = .9;
    public float knockbackMult = 9;

    private static final double MIN_SPEED = .06;
    private static final double COLLISION_THRESHOLD = 1.0E-4;

    public static final EnumSet<EntityType> BOUNCY_TYPES = EnumSet.of(EntityType.MANNEQUIN, EntityType.PLAYER, EntityType.ZOMBIE);
    public final Map<UUID, Float> damageMultCache = new HashMap<>(); // lazy?

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);

        getServer().getGlobalRegionScheduler().runAtFixedRate(this, (task) -> Bukkit.getWorlds().stream().filter(it -> it.getPlayerCount() > 0).flatMap(world -> world.getLivingEntities().stream()).filter(e -> isBouncy(e) && !e.isDead()).forEach(it -> {
            if (it instanceof Player p && p.getGameMode().isInvulnerable()) return;

            Vector vel = it.getVelocity();
            double vx = vel.getX();
            double vy = vel.getY();
            double vz = vel.getZ();

            if (it.isOnGround() && vy <= 0 && (vx * vx) + (vy * vy) + (vz * vz) < MIN_SPEED * MIN_SPEED) return;

            World world = it.getWorld();
            BoundingBox box = it.getBoundingBox().clone();

            boolean hitX = vx != 0 && collides(world, box.shift(vx, 0, 0));
            boolean hitY = vy > 0 && collides(world, box.shift(0, vy, 0));
            boolean hitZ = vz != 0 && collides(world, box.shift(0, 0, vz));

            if (!hitX && !hitY && !hitZ) return;

            double fBouncy = bounciness * friction;

            if (hitX) vx = -vx * fBouncy;
            if (hitY) vy = -vy * fBouncy;
            if (hitZ) vz = -vz * fBouncy;

            it.setVelocity(new Vector(vx, vy, vz));
        }), 1L, 1L);
    }

    private boolean isBouncy(Entity entity) {
        return BOUNCY_TYPES.contains(entity.getType());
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

        getServer().getGlobalRegionScheduler().run(this, (task) -> {
            if (!entity.isValid()) return;

            Vector vel = entity.getVelocity();
            double bounceY = Math.sqrt(.16 * Math.max(fallDist, .5)) * bounciness;

            entity.setVelocity(new Vector(vel.getX() * friction, bounceY, vel.getZ() * friction));
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void damage(EntityDamageEvent e) {
        Entity entity = e.getEntity();
        if (!isBouncy(entity)) return;

        float mult = knockbackMult + (float) (e.getFinalDamage() / 10);

        damageMultCache.put(entity.getUniqueId(), mult);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void knock(EntityKnockbackEvent e) {
        Entity entity = e.getEntity();
        if (!isBouncy(entity)) return;

        Float mult = damageMultCache.remove(entity.getUniqueId());
        if (mult == null) mult = knockbackMult;

        Vector kb = e.getKnockback();

        e.setKnockback(new Vector(kb.getX() * mult, Math.max(1, kb.getY()) * mult / 2, kb.getZ() * mult));
    }

    @EventHandler
    public void entityRemove(EntityRemoveFromWorldEvent e) {
        damageMultCache.remove(e.getEntity().getUniqueId());
    }
}
