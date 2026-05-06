package com.helloyu.mythicdamageranking.hologram;

import com.helloyu.mythicdamageranking.MythicDamageRanking;
import com.helloyu.mythicdamageranking.config.ConfigManager;
import eu.decentsoftware.holograms.api.DHAPI;
import eu.decentsoftware.holograms.api.holograms.Hologram;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import io.lumine.mythic.core.spawning.spawners.MythicSpawner;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;

/**
 * 生怪點重生倒數計時管理器
 */
public class RespawnTimerManager {

    private final MythicDamageRanking plugin;
    private final Map<String, Hologram> activeHolograms;
    private BukkitTask updateTask;

    // 追蹤最近生成過的生怪點，防止重複生成（短期鎖定）
    private final Set<String> recentlySpawned = new HashSet<>();

    // ★ 新增：獨立追蹤哪些生怪點目前有活著的怪物（不依賴 MythicMobs 的追蹤）
    private final Set<String> spawnersWithActiveMob = new HashSet<>();

    public RespawnTimerManager(MythicDamageRanking plugin) {
        this.plugin = plugin;
        this.activeHolograms = new HashMap<>();
    }

    /**
     * 標記生怪點有活著的怪物
     */
    public void markMobAlive(String spawnerName) {
        spawnersWithActiveMob.add(spawnerName);
        plugin.debug("標記生怪點有活著的怪物: " + spawnerName);
    }

    /**
     * 標記生怪點的怪物已死亡
     */
    public void markMobDead(String spawnerName) {
        spawnersWithActiveMob.remove(spawnerName);
        plugin.debug("標記生怪點的怪物已死亡: " + spawnerName);
    }

    /**
     * 檢查生怪點是否有活著的怪物（根據我們的追蹤）
     */
    public boolean hasActiveMob(String spawnerName) {
        return spawnersWithActiveMob.contains(spawnerName);
    }

    /**
     * 啟動倒數計時系統
     */
    public void start() {
        ConfigManager cm = plugin.getConfigManager();
        if (!cm.isRespawnTimerEnabled() || !plugin.isDecentHologramsEnabled()) {
            return;
        }

        // 初始建立浮字
        initializeHolograms();

        // 啟動更新任務
        updateTask = Bukkit.getScheduler().runTaskTimer(plugin, this::updateHolograms,
                20L, cm.getRespawnTimerUpdateInterval());

        plugin.debug("RespawnTimerManager 已啟動，監控 " + activeHolograms.size() + " 個生怪點");
    }

    /**
     * 停止系統並移除所有浮字
     */
    public void stop() {
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }

        for (String holoId : activeHolograms.keySet()) {
            try {
                DHAPI.removeHologram(holoId);
            } catch (Exception ignored) {
            }
        }
        activeHolograms.clear();
        plugin.debug("RespawnTimerManager 已停止");
    }

    private void initializeHolograms() {
        ConfigManager cm = plugin.getConfigManager();

        // 遍歷所有啟用的生怪點
        for (MythicSpawner spawner : MythicBukkit.inst().getSpawnerManager().getSpawners()) {
            if (cm.isSpawnerEnabled(spawner.getName())) {
                createHologramForSpawner(spawner);
            }
        }
    }

    private void createHologramForSpawner(MythicSpawner spawner) {
        ConfigManager cm = plugin.getConfigManager();
        String holoId = "mdr_timer_" + spawner.getName();

        // 如果已經存在先移除
        if (activeHolograms.containsKey(holoId)) {
            try {
                DHAPI.removeHologram(holoId);
            } catch (Exception ignored) {
            }
        }

        try {
            Location loc = BukkitAdapter.adapt(spawner.getLocation()).add(0, cm.getRespawnTimerYOffset(), 0);

            // 獲取怪物顯示名稱
            String mobName = spawner.getTypeName(); // 預設使用內部名稱
            try {
                var mob = MythicBukkit.inst().getMobManager().getMythicMob(spawner.getTypeName());
                if (mob.isPresent()) {
                    mobName = mob.get().getDisplayName().get();
                }
            } catch (Exception ignored) {
            }

            String loadingText = cm.getRespawnTimerLineLoading().replace("{name}", mobName);
            List<String> lines = Collections.singletonList(loadingText);

            Hologram hologram = DHAPI.createHologram(holoId, loc, false, lines);
            activeHolograms.put(holoId, hologram);
        } catch (Exception e) {
            plugin.getLogger().warning("無法為生怪點 " + spawner.getName() + " 創建計時浮字: " + e.getMessage());
        }
    }

    private void updateHolograms() {
        ConfigManager cm = plugin.getConfigManager();

        for (Map.Entry<String, Hologram> entry : activeHolograms.entrySet()) {
            String holoId = entry.getKey();
            // 從 holoId 解析出 spawnerName: mdr_timer_SPAWNERNAME
            String spawnerName = holoId.replace("mdr_timer_", "");

            MythicSpawner spawner = MythicBukkit.inst().getSpawnerManager().getSpawnerByName(spawnerName);
            if (spawner == null) {
                continue;
            }

            updateHologramContent(entry.getValue(), spawner, cm);
        }
    }

    private void updateHologramContent(Hologram hologram, MythicSpawner spawner, ConfigManager cm) {
        long cooldownSeconds = spawner.getRemainingCooldownSeconds();
        int mobCount = spawner.getNumberOfMobs();

        // 調試：顯示每個生怪點的狀態
        plugin.debug("檢查生怪點: " + spawner.getName() + " 冷卻: " + cooldownSeconds + "秒, 怪物數量: " + mobCount);

        // 獲取怪物顯示名稱
        String mobName = spawner.getTypeName(); // 預設使用內部名稱
        try {
            var mob = MythicBukkit.inst().getMobManager().getMythicMob(spawner.getTypeName());
            if (mob.isPresent()) {
                // 使用 MythicMobs 的顯示名稱 (解析 PlaceholderString)
                mobName = mob.get().getDisplayName().get();
            }
        } catch (Exception ignored) {
        }

        // 檢查怪物是否還活著（優先檢查）
        boolean hasValidMob = checkAndCleanInvalidMobs(spawner, mobCount, cm);

        if (hasValidMob) {
            // 怪物還活著，顯示「怪物存活中」的訊息
            String line = cm.getRespawnTimerLineAlive()
                    .replace("{name}", mobName);
            DHAPI.setHologramLine(hologram, 0, line);
            plugin.debug("怪物還活著，不顯示倒數計時");

            // 如果設定為「死亡後才開始倒數」，則重置冷卻時間
            if (cm.isRespawnTimerCooldownAfterDeath()) {
                // 獲取設定的冷卻時間
                int maxCooldown = spawner.getCooldownSeconds();
                plugin.debug("檢查冷卻設定: 當前=" + cooldownSeconds + ", 最大=" + maxCooldown);

                // 只有當當前剩餘時間小於最大時間時才重置，避免不必要的寫入
                if (cooldownSeconds < maxCooldown) {
                    try {
                        // ★ 修復：應該使用 setRemainingCooldownSeconds 而不是 setCooldownSeconds
                        spawner.setRemainingCooldownSeconds(maxCooldown);
                        plugin.debug("已重置剩餘冷卻時間為 " + maxCooldown + " 秒 (因為怪物還活著)");
                    } catch (Exception e) {
                        plugin.getLogger().warning("無法重置冷卻時間: " + e.getMessage());
                    }
                }
            } else {
                plugin.debug("未啟用死亡後冷卻設定 (cooldown-after-death=false)");
            }
        } else if (cooldownSeconds > 0) {
            // 怪物已死亡，顯示倒數計時
            String timeStr = formatTime(cooldownSeconds);
            String line = cm.getRespawnTimerLineCooldown()
                    .replace("{name}", mobName)
                    .replace("{time}", timeStr);
            DHAPI.setHologramLine(hologram, 0, line);
        } else {
            // 沒有冷卻且沒有怪物，顯示可生成 + 觸發強制生成
            String line = cm.getRespawnTimerLineAvailable()
                    .replace("{name}", mobName);
            DHAPI.setHologramLine(hologram, 0, line);

            // 強制生成機制
            boolean forceSpawnEnabled = cm.isRespawnTimerForceSpawn();
            plugin.debug("強制生成設定: " + forceSpawnEnabled);

            if (forceSpawnEnabled) {
                String spawnerName = spawner.getName();

                // ★ 防重生保護：檢查是否最近已經生成過
                if (recentlySpawned.contains(spawnerName)) {
                    plugin.debug("生怪點 " + spawnerName + " 最近已生成過，跳過本次生成");
                    return;
                }

                // ★ 標記為正在生成，防止重複觸發
                recentlySpawned.add(spawnerName);
                plugin.debug("已鎖定生怪點: " + spawnerName);

                try {
                    Location loc = BukkitAdapter.adapt(spawner.getLocation());
                    plugin.debug("準備強制生成 Boss: " + spawnerName + " 位置: " + loc);

                    // 先確保區塊已加載
                    if (cm.isRespawnTimerLoadChunk()) {
                        if (!loc.getChunk().isLoaded()) {
                            loc.getChunk().load();
                            plugin.debug("已強制加載區塊: " + spawnerName);
                        }
                    }

                    // 檢查區塊是否已加載
                    plugin.debug("區塊加載狀態: " + loc.getChunk().isLoaded() + " 區塊: " + loc.getChunk().getX() + ", "
                            + loc.getChunk().getZ());

                    // 嘗試使用 Spawner.Spawn() - 這可能因為附近沒有玩家而失敗
                    var spawnedMobs = spawner.Spawn();
                    plugin.debug("Spawner.Spawn() 結果: " + (spawnedMobs == null ? "null" : spawnedMobs.size() + " 個怪物"));

                    boolean spawnSuccess = false;

                    // 如果 Spawn() 失敗 (通常是因為沒有玩家在附近)，嘗試手動強制生成
                    if (spawnedMobs == null || spawnedMobs.isEmpty()) {
                        plugin.debug("Spawner.Spawn() 失敗 (可能因無玩家在激活範圍內)，嘗試手動強制生成: " + spawnerName);

                        var mobType = MythicBukkit.inst().getMobManager().getMythicMob(spawner.getTypeName())
                                .orElse(null);

                        if (mobType == null) {
                            plugin.getLogger().warning("找不到怪物類型: " + spawner.getTypeName());
                            // 解除鎖定
                            recentlySpawned.remove(spawnerName);
                            return;
                        }

                        plugin.debug("正在手動生成怪物類型: " + mobType.getInternalName());
                        var am = mobType.spawn(BukkitAdapter.adapt(loc), 1.0);

                        if (am != null) {
                            plugin.debug("手動生成成功，怪物 UUID: " + am.getUniqueId());

                            // 將手動生成的怪物註冊到生怪點，以便計算數量和處理事件
                            spawner.trackMob(am);
                            plugin.debug("已將怪物註冊到生怪點");

                            // 因為手動生成時 MythicMobSpawnEvent 的 spawner 是空的，所以需要手動發送公告
                            plugin.debug("準備發送生成公告...");
                            sendSpawnAnnouncement(spawner, am);

                            // 設定永久存在
                            if (am.getEntity() != null) {
                                BukkitAdapter.adapt(am.getEntity()).setPersistent(true);
                            }
                            plugin.debug("已強制手動生成 Boss: " + spawnerName + " 並設定為永久存在");
                            spawnSuccess = true;
                        } else {
                            plugin.getLogger().warning("手動生成失敗，mobType.spawn() 返回 null: " + spawnerName);
                        }
                    } else {
                        // Spawner.Spawn() 成功，設定永久存在
                        for (ActiveMob am : spawnedMobs) {
                            if (am.getEntity() != null) {
                                BukkitAdapter.adapt(am.getEntity()).setPersistent(true);
                            }
                        }
                        plugin.debug("Spawner.Spawn() 成功生成 Boss: " + spawnerName + " 並設定為永久存在");
                        spawnSuccess = true;
                    }

                    // ★ 關鍵修復：生成成功後重置冷卻時間，防止立即再次生成
                    if (spawnSuccess) {
                        int cooldownTime = spawner.getCooldownSeconds();
                        spawner.setRemainingCooldownSeconds(cooldownTime);
                        plugin.debug("已重置生怪點 " + spawnerName + " 的冷卻時間: " + cooldownTime + " 秒");

                        // ★ 新增：標記該生怪點有活著的怪物
                        markMobAlive(spawnerName);
                    }

                } catch (Exception e) {
                    plugin.getLogger().warning("強制生成失敗 " + spawnerName + ": " + e.getMessage());
                    e.printStackTrace();
                } finally {
                    // ★ 延遲解除鎖定，給予足夠時間讓怪物被正確追蹤
                    final String finalSpawnerName = spawnerName;
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        recentlySpawned.remove(finalSpawnerName);
                        plugin.debug("已解除生怪點鎖定: " + finalSpawnerName);
                    }, 600L); // 30秒後解除鎖定 (600 ticks = 30 seconds)
                }
            }
        }
    }

    /**
     * 檢查生怪點追蹤的怪物是否真的有效存在，並清理無效的追蹤
     * 
     * @return true 如果有至少一個有效的怪物存在
     */
    private boolean checkAndCleanInvalidMobs(MythicSpawner spawner, int mobCount, ConfigManager cm) {
        String spawnerName = spawner.getName();
        Location spawnerLoc = BukkitAdapter.adapt(spawner.getLocation());

        // ★ 第一步：檢查區塊是否已加載
        boolean chunkLoaded = spawnerLoc.getChunk().isLoaded();

        // ★ 第二步：如果區塊未加載，檢查我們的獨立追蹤
        if (!chunkLoaded) {
            // 區塊未加載時，使用我們的獨立追蹤來判斷
            if (spawnersWithActiveMob.contains(spawnerName)) {
                plugin.debug("生怪點 " + spawnerName + " 區塊未加載，但我們追蹤顯示有怪物存在");
                return true;
            }
            plugin.debug("生怪點 " + spawnerName + " 區塊未加載，且我們追蹤顯示無怪物");
            return false;
        }

        // ★ 第三步：區塊已加載，檢查 MythicMobs 追蹤
        if (mobCount <= 0) {
            // MythicMobs 說沒有怪物，同步更新我們的追蹤
            if (spawnersWithActiveMob.contains(spawnerName)) {
                plugin.debug("生怪點 " + spawnerName + " MythicMobs 顯示無怪物，清除我們的追蹤");
                spawnersWithActiveMob.remove(spawnerName);
            }
            return false;
        }

        plugin.debug("檢查被追蹤的怪物是否真的存在...");
        var trackedMobUUIDs = spawner.getAssociatedMobs();
        boolean hasValidMob = false;
        java.util.List<java.util.UUID> invalidMobs = new java.util.ArrayList<>();

        for (var uuid : trackedMobUUIDs) {
            // 透過 MobManager 獲取 ActiveMob
            var amOpt = MythicBukkit.inst().getMobManager().getActiveMob(uuid);
            if (amOpt.isPresent()) {
                ActiveMob am = amOpt.get();
                if (am.getEntity() != null && am.getEntity().isLiving()) {
                    var entity = BukkitAdapter.adapt(am.getEntity());
                    if (entity != null && entity.isValid() && !entity.isDead()) {
                        plugin.debug("找到有效的怪物: " + uuid);
                        hasValidMob = true;
                        // 繼續檢查以便清理無效的
                    } else {
                        plugin.debug("怪物實體無效或已死亡: " + uuid);
                        invalidMobs.add(uuid);
                    }
                } else {
                    plugin.debug("怪物實體為 null 或非 Living: " + uuid);
                    invalidMobs.add(uuid);
                }
            } else {
                plugin.debug("MobManager 找不到 ActiveMob: " + uuid);
                invalidMobs.add(uuid);
            }
        }

        // 清理無效的追蹤
        if (!invalidMobs.isEmpty()) {
            plugin.debug("清理 " + invalidMobs.size() + " 個無效的追蹤");
            for (var uuid : invalidMobs) {
                try {
                    MythicBukkit.inst().getMobManager().unregisterActiveMob(uuid);
                } catch (Exception e) {
                    plugin.debug("清除追蹤失敗: " + e.getMessage());
                }
            }
        }

        // ★ 同步我們的追蹤
        if (hasValidMob) {
            spawnersWithActiveMob.add(spawnerName);
        } else {
            spawnersWithActiveMob.remove(spawnerName);
        }

        return hasValidMob;
    }

    private String formatTime(long totalSeconds) {
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return String.format("%02d:%02d", minutes, seconds);
    }

    private void sendSpawnAnnouncement(MythicSpawner spawner, ActiveMob mob) {
        ConfigManager cm = plugin.getConfigManager();

        // 檢查是否啟用重生公告
        if (!cm.isRespawnAnnouncementEnabled()) {
            return;
        }

        String spawnerName = spawner.getName();
        if (!cm.isSpawnerEnabled(spawnerName)) {
            return;
        }

        // 獲取怪物顯示名稱和位置
        String mobName = mob.getDisplayName();
        // 如果沒有顯示名稱，嘗試從類型獲取
        if (mobName == null || mobName.isEmpty()) {
            mobName = spawner.getTypeName();
            try {
                var mType = MythicBukkit.inst().getMobManager().getMythicMob(spawner.getTypeName());
                if (mType.isPresent()) {
                    mobName = mType.get().getDisplayName().get();
                }
            } catch (Exception ignored) {
            }
        }

        Location loc = BukkitAdapter.adapt(mob.getLocation());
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
                } catch (Exception e) {
                    plugin.getLogger().warning("無效的音效設定: " + soundConfig);
                }
            }
        }

        plugin.debug("已手動發送 Boss 重生公告: " + mobName + " 來自生怪點 " + spawnerName);
    }
}
