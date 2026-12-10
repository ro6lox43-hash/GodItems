package id.godi;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class GodListener implements Listener {

    private final GodItems pl;
    private final Map<String, Map<UUID, Long>> cooldowns = new HashMap<>();
    private final Set<UUID> noFall = new HashSet<>();

    public GodListener(GodItems pl) {
        this.pl = pl;
        Bukkit.getScheduler().runTaskTimer(pl, () -> setBonus(), 40L, 40L);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null
                && e.getClickedBlock().getType().isInteractable()) return;

        String id = pl.idOf(e.getItem());
        if (id == null) return;
        Player p = e.getPlayer();
        if (id.equals("spear")) {
            e.setCancelled(true);
            dash(p);
        } else if (id.equals("mace")) {
            e.setCancelled(true);
            slam(p);
        }
    }

    private boolean onCooldown(Player p, String ability) {
        int secs = pl.getConfig().getInt("cooldowns." + ability, 8);
        long now = System.currentTimeMillis();
        Map<UUID, Long> m = cooldowns.computeIfAbsent(ability, k -> new HashMap<>());
        Long until = m.get(p.getUniqueId());
        if (until != null && until > now) {
            p.sendMessage("§cAbility on cooldown: " + String.format("%.1f", (until - now) / 1000.0) + "s");
            return true;
        }
        m.put(p.getUniqueId(), now + secs * 1000L);
        return false;
    }

    private void protectFall(Player p, long ticks) {
        noFall.add(p.getUniqueId());
        Bukkit.getScheduler().runTaskLater(pl, () -> noFall.remove(p.getUniqueId()), ticks);
    }

    private void dash(Player p) {
        if (onCooldown(p, "spear")) return;
        Vector v = p.getLocation().getDirection().normalize().multiply(2.2);
        if (v.getY() < 0.3) v.setY(0.3);
        p.setVelocity(v);
        protectFall(p, 80L);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_3, 1f, 1f);

        double dmg = pl.getConfig().getDouble("damage.spear-dash", 9);
        Set<UUID> hit = new HashSet<>();
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || ++t > 12) {
                    cancel();
                    return;
                }
                for (Entity en : p.getNearbyEntities(2, 2, 2)) {
                    if (en instanceof LivingEntity le && hit.add(le.getUniqueId())) {
                        le.damage(dmg, p);
                        p.getWorld().playSound(le.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 1f);
                    }
                }
            }
        }.runTaskTimer(pl, 1L, 1L);
    }

    private void slam(Player p) {
        if (onCooldown(p, "mace")) return;
        p.setVelocity(new Vector(0, 1.3, 0));
        protectFall(p, 200L);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1f, 1f);

        new BukkitRunnable() {
            int t = 0;
            boolean diving = false;

            @Override
            public void run() {
                t++;
                if (!p.isOnline() || t > 100) {
                    cancel();
                    return;
                }
                if (t == 12) {
                    p.setVelocity(new Vector(0, -2.5, 0));
                    diving = true;
                }
                if (diving && t > 14 && p.isOnGround()) {
                    impact(p);
                    cancel();
                }
            }
        }.runTaskTimer(pl, 1L, 1L);
    }

    private void impact(Player p) {
        Location l = p.getLocation();
        p.getWorld().createExplosion(l, 0f, false, false);
        double dmg = pl.getConfig().getDouble("damage.mace-slam", 12);
        for (Entity en : p.getNearbyEntities(6, 3, 6)) {
            if (!(en instanceof LivingEntity le)) continue;
            le.damage(dmg, p);
            Vector dir = le.getLocation().toVector().subtract(l.toVector());
            dir = dir.lengthSquared() < 0.01 ? new Vector(0, 0, 0) : dir.normalize();
            le.setVelocity(dir.multiply(1.2).setY(0.7));
        }
    }

    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL
                && e.getEntity() instanceof Player p && noFall.contains(p.getUniqueId())) {
            e.setCancelled(true);
        }
    }

    private void setBonus() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            ItemStack[] a = p.getInventory().getArmorContents();
            if (a.length < 4) continue;
            if (!"boots".equals(pl.idOf(a[0])) || !"leggings".equals(pl.idOf(a[1]))
                    || !"chestplate".equals(pl.idOf(a[2])) || !"helmet".equals(pl.idOf(a[3]))) continue;
            p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 100, 1, true, false, false));
            p.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 100, 0, true, false, false));
            p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 0, true, false, false));
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 0, true, false, false));
        }
    }

    @EventHandler
    public void onPrepare(PrepareItemCraftEvent e) {
        String id = pl.idOf(e.getInventory().getResult());
        if (id != null && pl.isCrafted(id)) e.getInventory().setResult(null);
    }

    @EventHandler
    public void onCraft(CraftItemEvent e) {
        ItemStack result = e.getRecipe().getResult();
        String id = pl.idOf(result);
        if (id == null) return;

        if (pl.isCrafted(id)) {
            e.setCancelled(true);
            e.getWhoClicked().sendMessage("§cThis God item has already been crafted.");
            return;
        }
        if (e.isShiftClick()) {
            e.setCancelled(true);
            e.getWhoClicked().sendMessage("§cShift-click crafting is disabled for God items.");
            return;
        }
        pl.markCrafted(id, e.getWhoClicked().getName());
        Bukkit.broadcastMessage("§6§l" + e.getWhoClicked().getName() + " §ecrafted the "
                + result.getItemMeta().getDisplayName() + "§e!");
    }

    @EventHandler
    public void onSpawn(ItemSpawnEvent e) {
        if (pl.idOf(e.getEntity().getItemStack()) != null) e.getEntity().setInvulnerable(true);
    }

    @EventHandler
    public void onDespawn(ItemDespawnEvent e) {
        if (pl.idOf(e.getEntity().getItemStack()) != null) e.setCancelled(true);
    }
}
