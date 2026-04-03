package me.lukiiy.bouncy;

import io.papermc.paper.event.entity.EntityKnockbackEvent;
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
import org.bukkit.util.Vector;

import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

public final class Bouncy extends JavaPlugin implements Listener {
    public double bounciness = .85;
    public double friction = .9;

    public float knockbackMult = 9;
    private final double probeDistance = 0.45;
    private static final double MIN_SPEED = 0.06;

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
                double vz = vel.getZ();

                double speed = Math.sqrt(Math.pow(vx, 2) + Math.pow(vz, 2));
                if (speed < MIN_SPEED) return;

                double nx = vx / speed; // normalized
                double nz = vz / speed; // normalized
                double aheadCheck = probeDistance;

                if (it instanceof Player p) aheadCheck += (p.getPing() / 1000.0) * speed; // no way this isn't good enough

                World world = it.getWorld();
                double px = it.getLocation().getX();
                double py = it.getLocation().getY();
                double pz = it.getLocation().getZ();

                double height = it.getBoundingBox().getHeight();
                double[] offsets = { 0.1, height / 2.0, height - 0.1 };

                for (double dy : offsets) {
                    Block ahead = world.getBlockAt((int) Math.floor(px + nx * aheadCheck), (int) Math.floor(py + dy), (int) Math.floor(pz + nz * aheadCheck));

                    if (ahead.isSolid() && !ahead.isLiquid()) {
                        it.setVelocity(new Vector(-vx * friction, vel.getY(), -vz * friction));
                        break;
                    }
                }
            });
        }, 1L, 1L);
    }

    private boolean isBouncy(Entity entity) {
        return BOUNCY_TYPES.contains(entity.getType());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void fall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL) return;

        e.setCancelled(true);

        Entity entity = e.getEntity();
        if (!isBouncy(entity)) return;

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

        event.setKnockback(new Vector(kb.getX() * knockbackMult, kb.getY() * knockbackMult / 2, kb.getZ() * knockbackMult));
    }
}
