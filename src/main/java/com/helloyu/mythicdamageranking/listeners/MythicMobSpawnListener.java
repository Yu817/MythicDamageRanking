package com.helloyu.mythicdamageranking.listeners;

import com.helloyu.mythicdamageranking.MythicDamageRanking;
import com.helloyu.mythicdamageranking.config.ConfigManager;
import io.lumine.mythic.bukkit.events.MythicMobSpawnEvent;
import org.bukkit.Bukkit;

import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * MythicMobs 生怪監聽器
 * 用於處理 Boss 重生公告
 */
public class MythicMobSpawnListener implements Listener {

    private final MythicDamageRanking plugin;

    public MythicMobSpawnListener(MythicDamageRanking plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMythicMobSpawn(MythicMobSpawnEvent event) {
        ConfigManager cm = plugin.getConfigManager();

        // 檢查是否啟用重生公告
        if (!cm.isRespawnAnnouncementEnabled()) {
            return;
        }

        // 檢查是否為已啟用的生怪點 (Boss)
        // 注意：這裡我們假設只有從 spawner 生成的怪物才需要公告
        // 如果是指令生成或自然生成，通常沒有 Spawner 物件
        if (event.getMythicSpawner() == null) {
            return;
        }

        String spawnerName = event.getMythicSpawner().getName();
        if (!cm.isSpawnerEnabled(spawnerName)) {
            return;
        }

        // 獲取怪物顯示名稱和位置
        String mobName = event.getMobType().getDisplayName().get();
        Location loc = event.getLocation();
        String locationStr = loc.getWorld().getName() + " (" + loc.getBlockX() + ", " + loc.getBlockY() + ", "
                + loc.getBlockZ() + ")";

        // 替換變數
        String message = cm.getRespawnAnnouncementMessage()
                .replace("{name}", mobName)
                .replace("{location}", locationStr);

        String title = cm.getRespawnAnnouncementTitle().replace("{name}", mobName);
        String subtitle = cm.getRespawnAnnouncementSubtitle().replace("{name}", mobName);

        // 廣播給所有玩家
        for (Player player : Bukkit.getOnlinePlayers()) {
            // 發送訊息
            if (!message.isEmpty()) {
                player.sendMessage(message);
            }

            // 發送標題
            if (!title.isEmpty() || !subtitle.isEmpty()) {
                player.sendTitle(title, subtitle, 10, 70, 20);
            }

            // 播放音效
            String soundConfig = cm.getRespawnAnnouncementSound();
            if (soundConfig != null && !soundConfig.isEmpty()) {
                try {
                    String[] parts = soundConfig.split(",");
                    Sound sound = Sound.valueOf(parts[0].trim().toUpperCase());
                    float volume = parts.length > 1 ? Float.parseFloat(parts[1]) : 1.0f;
                    float pitch = parts.length > 2 ? Float.parseFloat(parts[2]) : 1.0f;

                    player.playSound(player.getLocation(), sound, volume, pitch);
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("無效的音效設定: " + soundConfig);
                }
            }
        }

        // ★ 新增：標記該生怪點有活著的怪物
        if (plugin.getRespawnTimerManager() != null) {
            plugin.getRespawnTimerManager().markMobAlive(spawnerName);
        }

        plugin.debug("已發送 Boss 重生公告: " + mobName + " 來自生怪點 " + spawnerName);
    }
}
