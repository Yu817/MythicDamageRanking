package com.helloyu.mythicdamageranking.listeners;

import com.helloyu.mythicdamageranking.MythicDamageRanking;
import io.lumine.mythic.api.mobs.MythicMob;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.projectiles.ProjectileSource;

import java.util.Optional;

/**
 * MythicMobs 傷害事件監聽器
 * 記錄玩家對 MythicMobs 怪物的傷害
 */
public class MythicMobDamageListener implements Listener {

    private final MythicDamageRanking plugin;

    public MythicMobDamageListener(MythicDamageRanking plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        // 確認被攻擊的是 LivingEntity
        if (!(event.getEntity() instanceof LivingEntity victim)) {
            return;
        }

        // 確認被攻擊的是 MythicMobs 怪物
        Optional<ActiveMob> activeMobOpt = MythicBukkit.inst().getMobManager().getActiveMob(victim.getUniqueId());
        if (activeMobOpt.isEmpty()) {
            return;
        }

        ActiveMob activeMob = activeMobOpt.get();
        MythicMob mythicMob = activeMob.getType();
        String mobInternalName = mythicMob.getInternalName();

        // 獲取生怪點名稱並檢查是否啟用
        String spawnerName = activeMob.getSpawner() != null ? activeMob.getSpawner().getName() : null;
        if (spawnerName == null || !plugin.getConfigManager().isSpawnerEnabled(spawnerName)) {
            return;
        }

        // 獲取攻擊者（玩家）
        Player attacker = getPlayerAttacker(event.getDamager());
        if (attacker == null) {
            return;
        }

        // 計算最終傷害值
        double finalDamage = event.getFinalDamage();

        // 確保傷害值不超過怪物當前血量
        if (victim instanceof LivingEntity living) {
            finalDamage = Math.min(finalDamage, living.getHealth());
        }

        // 記錄傷害
        plugin.getDamageTracker().addDamage(
                victim.getUniqueId(),
                mobInternalName,
                attacker.getUniqueId(),
                attacker.getName(),
                finalDamage);
    }

    /**
     * 從傷害來源獲取玩家
     * 處理直接攻擊和投射物攻擊
     */
    private Player getPlayerAttacker(Entity damager) {
        // 直接攻擊
        if (damager instanceof Player player) {
            return player;
        }

        // 投射物攻擊（箭、火球、三叉戟等）
        if (damager instanceof Projectile projectile) {
            ProjectileSource source = projectile.getShooter();
            if (source instanceof Player player) {
                return player;
            }
        }

        // 其他情況（如狼、鐵乙鐵等召喚物）
        // 可以在這裡擴展處理擁有者

        return null;
    }
}
