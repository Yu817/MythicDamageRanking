package com.helloyu.mythicdamageranking;

import com.helloyu.mythicdamageranking.commands.MainCommand;
import com.helloyu.mythicdamageranking.config.ConfigManager;
import com.helloyu.mythicdamageranking.damage.DamageTracker;
import com.helloyu.mythicdamageranking.hologram.RankingHologramManager;
import com.helloyu.mythicdamageranking.listeners.ItemPickupListener;
import com.helloyu.mythicdamageranking.listeners.MythicMobDamageListener;
import com.helloyu.mythicdamageranking.listeners.MythicMobDeathListener;
import com.helloyu.mythicdamageranking.loot.LootDistributor;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public class MythicDamageRanking extends JavaPlugin {

    private static MythicDamageRanking instance;

    private ConfigManager configManager;
    private DamageTracker damageTracker;
    private RankingHologramManager hologramManager;
    private com.helloyu.mythicdamageranking.hologram.RespawnTimerManager respawnTimerManager;
    private LootDistributor lootDistributor;

    private boolean mythicMobsEnabled = false;
    private boolean decentHologramsEnabled = false;

    @Override
    public void onEnable() {
        instance = this;

        // 檢查依賴插件
        if (!checkDependencies()) {
            getLogger().severe("缺少必要的依賴插件！插件已停用。");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // 載入設定
        saveDefaultConfig();
        configManager = new ConfigManager(this);
        configManager.load();

        // 初始化核心組件
        damageTracker = new DamageTracker(this);
        hologramManager = new RankingHologramManager(this);
        lootDistributor = new LootDistributor(this);

        // 初始化並啟動重生倒數管理器
        if (decentHologramsEnabled) {
            respawnTimerManager = new com.helloyu.mythicdamageranking.hologram.RespawnTimerManager(this);
            // 延遲啟動以確保 MythicMobs 已完全載入生怪點
            Bukkit.getScheduler().runTaskLater(this, () -> {
                respawnTimerManager.start();
            }, 60L);
        }

        // 註冊事件監聽器
        getServer().getPluginManager().registerEvents(new MythicMobDamageListener(this), this);
        getServer().getPluginManager().registerEvents(new MythicMobDeathListener(this), this);
        getServer().getPluginManager().registerEvents(new ItemPickupListener(this), this);
        getServer().getPluginManager()
                .registerEvents(new com.helloyu.mythicdamageranking.listeners.MythicMobSpawnListener(this), this);

        // 註冊指令
        MainCommand mainCommand = new MainCommand(this);
        getCommand("mythicdamageranking").setExecutor(mainCommand);
        getCommand("mythicdamageranking").setTabCompleter(mainCommand);

        getLogger().info("MythicDamageRanking 已啟動！版本 " + getDescription().getVersion());

        if (decentHologramsEnabled) {
            getLogger().info("已掛鉤 DecentHolograms - 浮字功能已啟用");
        } else {
            getLogger().warning("未偵測到 DecentHolograms - 將使用原生 Text Display");
        }
    }

    @Override
    public void onDisable() {
        // 清除所有浮字
        if (hologramManager != null) {
            hologramManager.removeAllHolograms();
        }

        // 停止倒數計時管理器
        if (respawnTimerManager != null) {
            respawnTimerManager.stop();
        }

        // 清除傷害追蹤數據
        if (damageTracker != null) {
            damageTracker.clearAll();
        }

        getLogger().info("MythicDamageRanking 已關閉");
    }

    private boolean checkDependencies() {
        // 檢查 MythicMobs
        if (Bukkit.getPluginManager().getPlugin("MythicMobs") != null) {
            mythicMobsEnabled = true;
            getLogger().info("已掛鉤 MythicMobs");
        } else {
            getLogger().severe("未偵測到 MythicMobs！此插件需要 MythicMobs 才能運作。");
            return false;
        }

        // 檢查 DecentHolograms（可選）
        if (Bukkit.getPluginManager().getPlugin("DecentHolograms") != null) {
            decentHologramsEnabled = true;
        }

        return true;
    }

    public void reload() {
        reloadConfig();
        configManager.load();

        // 重啟計時器
        if (respawnTimerManager != null) {
            respawnTimerManager.stop();
            // 確保設定有啟用
            if (configManager.isRespawnTimerEnabled()) {
                respawnTimerManager.start();
            }
        }

        getLogger().info("設定檔已重新載入");
    }

    // Getters
    public static MythicDamageRanking getInstance() {
        return instance;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public DamageTracker getDamageTracker() {
        return damageTracker;
    }

    public RankingHologramManager getHologramManager() {
        return hologramManager;
    }

    public LootDistributor getLootDistributor() {
        return lootDistributor;
    }

    public com.helloyu.mythicdamageranking.hologram.RespawnTimerManager getRespawnTimerManager() {
        return respawnTimerManager;
    }

    public boolean isMythicMobsEnabled() {
        return mythicMobsEnabled;
    }

    public boolean isDecentHologramsEnabled() {
        return decentHologramsEnabled;
    }

    public boolean isDebug() {
        return getConfig().getBoolean("debug", false);
    }

    public void debug(String message) {
        if (isDebug()) {
            getLogger().info("[DEBUG] " + message);
        }
    }
}
