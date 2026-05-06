package com.helloyu.mythicdamageranking.config;

import com.helloyu.mythicdamageranking.MythicDamageRanking;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;

public class ConfigManager {

    private final MythicDamageRanking plugin;

    // 浮字設定
    private boolean hologramEnabled;
    private int hologramDuration;
    private String hologramHeader;
    private String hologramFormat;
    private int hologramMaxDisplay;
    private double hologramYOffset;

    // 預設傷害門檻
    private Map<String, ThresholdConfig> defaultThresholds;

    // 啟用傷害排行的怪物列表
    private Set<String> enabledMobs;

    // 各怪物自訂門檻
    private Map<String, Map<String, ThresholdConfig>> mobCustomThresholds;

    // 第一名獎勵
    private boolean topDamagerBonusEnabled;
    private int topDamagerBonusItems;
    private boolean topDamagerGuaranteedDrop;

    // 掉落物設定
    private boolean cancelVanillaDrops;
    private boolean directToInventory;
    private boolean pickupPriority;
    private int pickupDuration;
    private boolean dropGlowEnabled;
    private boolean dropNameEnabled;

    // 訊息
    private String messagePrefix;
    private Map<String, String> messages;

    public ConfigManager(MythicDamageRanking plugin) {
        this.plugin = plugin;
        this.defaultThresholds = new HashMap<>();
        this.enabledMobs = new HashSet<>();
        this.mobCustomThresholds = new HashMap<>();
        this.messages = new HashMap<>();
    }

    public void load() {
        FileConfiguration config = plugin.getConfig();

        // 載入浮字設定
        hologramEnabled = config.getBoolean("hologram.enabled", true);
        hologramDuration = config.getInt("hologram.duration", 30);
        hologramHeader = colorize(config.getString("hologram.header", "&6&l⚔ 傷害排行榜 ⚔"));
        hologramFormat = colorize(
                config.getString("hologram.format", "&e#{rank} &f{player} &7- &c{damage} &7({percent}%)"));
        hologramMaxDisplay = config.getInt("hologram.max-display", 10);
        hologramYOffset = config.getDouble("hologram.y-offset", 2.0);

        // 載入預設傷害門檻
        defaultThresholds.clear();
        ConfigurationSection thresholdSection = config.getConfigurationSection("damage-thresholds");
        if (thresholdSection != null) {
            for (String tier : thresholdSection.getKeys(false)) {
                ConfigurationSection tierSection = thresholdSection.getConfigurationSection(tier);
                if (tierSection != null) {
                    ThresholdConfig tc = new ThresholdConfig(
                            tierSection.getDouble("min-damage-percent", 10),
                            tierSection.getDouble("drop-chance", 50),
                            tierSection.getInt("max-items", 2));
                    defaultThresholds.put(tier, tc);
                }
            }
        }

        // 載入啟用傷害排行的生怪點列表
        enabledMobs.clear();
        List<String> spawnerList = config.getStringList("enabled-spawners");
        enabledMobs.addAll(spawnerList);

        // 載入怪物自訂門檻
        mobCustomThresholds.clear();
        ConfigurationSection mobThresholdsSection = config.getConfigurationSection("mob-custom-thresholds");
        if (mobThresholdsSection != null) {
            for (String mobName : mobThresholdsSection.getKeys(false)) {
                ConfigurationSection mobSection = mobThresholdsSection.getConfigurationSection(mobName);
                if (mobSection != null) {
                    Map<String, ThresholdConfig> thresholds = new HashMap<>();
                    for (String tier : mobSection.getKeys(false)) {
                        ConfigurationSection tierSection = mobSection.getConfigurationSection(tier);
                        if (tierSection != null) {
                            ThresholdConfig tc = new ThresholdConfig(
                                    tierSection.getDouble("min-damage-percent", 10),
                                    tierSection.getDouble("drop-chance", 50),
                                    tierSection.getInt("max-items", 2));
                            thresholds.put(tier, tc);
                        }
                    }
                    mobCustomThresholds.put(mobName, thresholds);
                }
            }
        }

        // 載入第一名獎勵
        topDamagerBonusEnabled = config.getBoolean("top-damager-bonus.enabled", true);
        topDamagerBonusItems = config.getInt("top-damager-bonus.bonus-items", 2);
        topDamagerGuaranteedDrop = config.getBoolean("top-damager-bonus.guaranteed-drop", true);

        // 載入掉落物設定
        cancelVanillaDrops = config.getBoolean("loot.cancel-vanilla-drops", true);
        directToInventory = config.getBoolean("loot.direct-to-inventory", false);
        pickupPriority = config.getBoolean("loot.pickup-priority", true);
        pickupDuration = config.getInt("loot.pickup-duration", 10);
        dropGlowEnabled = config.getBoolean("loot.drop-glow", true);
        dropNameEnabled = config.getBoolean("loot.drop-name-display", true);

        // 載入訊息
        messagePrefix = colorize(config.getString("messages.prefix", "&8[&6傷害排行&8] "));
        messages.clear();
        ConfigurationSection msgSection = config.getConfigurationSection("messages");
        if (msgSection != null) {
            for (String key : msgSection.getKeys(false)) {
                if (!key.equals("prefix")) {
                    messages.put(key, colorize(msgSection.getString(key, "")));
                }
            }
        }

        // 載入重生公告設定
        respawnAnnouncementEnabled = config.getBoolean("respawn-announcement.enabled", true);
        respawnAnnouncementMessage = colorize(
                config.getString("respawn-announcement.message", "&6[公告] &c{name} &e已經在 &f{location} &e重生了！"));
        respawnAnnouncementTitle = colorize(config.getString("respawn-announcement.title", ""));
        respawnAnnouncementSubtitle = colorize(config.getString("respawn-announcement.subtitle", ""));
        respawnAnnouncementSound = config.getString("respawn-announcement.sound", "");

        // 載入重生倒數計時設定
        respawnTimerEnabled = config.getBoolean("respawn-timer.enabled", true);
        respawnTimerUpdateInterval = config.getInt("respawn-timer.update-interval", 20);
        respawnTimerYOffset = config.getDouble("respawn-timer.y-offset", 2.5);
        respawnTimerLineCooldown = colorize(config.getString("respawn-timer.line-cooldown", "&c下次重生: &e{time}"));
        respawnTimerLineAvailable = colorize(config.getString("respawn-timer.line-available", "&aBOSS 目前可挑戰！"));
        respawnTimerLineLoading = colorize(config.getString("respawn-timer.line-loading", "&7正在計算..."));
        respawnTimerLineAlive = colorize(config.getString("respawn-timer.line-alive", "&6{name} &c戰鬥中..."));
        respawnTimerForceSpawn = config.getBoolean("respawn-timer.force-spawn", true);
        respawnTimerLoadChunk = config.getBoolean("respawn-timer.load-chunk", true);
        respawnTimerCooldownAfterDeath = config.getBoolean("respawn-timer.cooldown-after-death", true);

        plugin.getLogger().info("設定檔載入完成 - " + enabledMobs.size() + " 個啟用怪物、" + defaultThresholds.size() + " 個傷害門檻");
    }

    // 重生公告設定欄位
    private boolean respawnAnnouncementEnabled;
    private String respawnAnnouncementMessage;
    private String respawnAnnouncementTitle;
    private String respawnAnnouncementSubtitle;
    private String respawnAnnouncementSound;

    // 重生倒數計時設定欄位
    private boolean respawnTimerEnabled;
    private int respawnTimerUpdateInterval;
    private double respawnTimerYOffset;
    private String respawnTimerLineCooldown;
    private String respawnTimerLineAvailable;
    private String respawnTimerLineLoading;
    private String respawnTimerLineAlive;
    private boolean respawnTimerForceSpawn;
    private boolean respawnTimerLoadChunk;
    private boolean respawnTimerCooldownAfterDeath;

    // Getters for Respawn Announcement
    public boolean isRespawnAnnouncementEnabled() {
        return respawnAnnouncementEnabled;
    }

    public String getRespawnAnnouncementMessage() {
        return respawnAnnouncementMessage;
    }

    public String getRespawnAnnouncementTitle() {
        return respawnAnnouncementTitle;
    }

    public String getRespawnAnnouncementSubtitle() {
        return respawnAnnouncementSubtitle;
    }

    public String getRespawnAnnouncementSound() {
        return respawnAnnouncementSound;
    }

    // Getters for Respawn Timer
    public boolean isRespawnTimerEnabled() {
        return respawnTimerEnabled;
    }

    public int getRespawnTimerUpdateInterval() {
        return respawnTimerUpdateInterval;
    }

    public double getRespawnTimerYOffset() {
        return respawnTimerYOffset;
    }

    public String getRespawnTimerLineCooldown() {
        return respawnTimerLineCooldown;
    }

    public String getRespawnTimerLineAvailable() {
        return respawnTimerLineAvailable;
    }

    public String getRespawnTimerLineLoading() {
        return respawnTimerLineLoading;
    }

    public String getRespawnTimerLineAlive() {
        return respawnTimerLineAlive;
    }

    public boolean isRespawnTimerForceSpawn() {
        return respawnTimerForceSpawn;
    }

    public boolean isRespawnTimerLoadChunk() {
        return respawnTimerLoadChunk;
    }

    public boolean isRespawnTimerCooldownAfterDeath() {
        return respawnTimerCooldownAfterDeath;
    }

    private String colorize(String text) {
        if (text == null)
            return "";
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    /**
     * 檢查指定生怪點是否啟用完整功能（傷害追蹤+排行榜+掉落分配）
     */
    public boolean isSpawnerEnabled(String spawnerName) {
        return enabledMobs.contains(spawnerName);
    }

    public String getMessage(String key) {
        return messagePrefix + messages.getOrDefault(key, "");
    }

    public String getMessageRaw(String key) {
        return messages.getOrDefault(key, "");
    }

    /**
     * 獲取指定怪物的傷害門檻設定
     * 如果有自訂設定則使用自訂，否則使用預設
     */
    public Map<String, ThresholdConfig> getThresholdsForMob(String mobInternalName) {
        if (mobCustomThresholds.containsKey(mobInternalName)) {
            return mobCustomThresholds.get(mobInternalName);
        }
        return defaultThresholds;
    }

    // Getters
    public boolean isHologramEnabled() {
        return hologramEnabled;
    }

    public int getHologramDuration() {
        return hologramDuration;
    }

    public String getHologramHeader() {
        return hologramHeader;
    }

    public String getHologramFormat() {
        return hologramFormat;
    }

    public int getHologramMaxDisplay() {
        return hologramMaxDisplay;
    }

    public double getHologramYOffset() {
        return hologramYOffset;
    }

    public boolean isTopDamagerBonusEnabled() {
        return topDamagerBonusEnabled;
    }

    public int getTopDamagerBonusItems() {
        return topDamagerBonusItems;
    }

    public boolean isTopDamagerGuaranteedDrop() {
        return topDamagerGuaranteedDrop;
    }

    public boolean isCancelVanillaDrops() {
        return cancelVanillaDrops;
    }

    public boolean isDirectToInventory() {
        return directToInventory;
    }

    public boolean isPickupPriority() {
        return pickupPriority;
    }

    public int getPickupDuration() {
        return pickupDuration;
    }

    public boolean isDropGlowEnabled() {
        return dropGlowEnabled;
    }

    public boolean isDropNameEnabled() {
        return dropNameEnabled;
    }

    /**
     * 傷害門檻配置類
     */
    public static class ThresholdConfig {
        private final double minDamagePercent;
        private final double dropChance;
        private final int maxItems;

        public ThresholdConfig(double minDamagePercent, double dropChance, int maxItems) {
            this.minDamagePercent = minDamagePercent;
            this.dropChance = dropChance;
            this.maxItems = maxItems;
        }

        public double getMinDamagePercent() {
            return minDamagePercent;
        }

        public double getDropChance() {
            return dropChance;
        }

        public int getMaxItems() {
            return maxItems;
        }
    }
}
