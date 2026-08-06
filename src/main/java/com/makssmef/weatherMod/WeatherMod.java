package com.makssmef.weatherMod;

import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Core plugin class that handles real-world weather and time synchronization
 * for individual players using the OpenWeatherMap API.
 */
public class WeatherMod extends JavaPlugin implements CommandExecutor, Listener {

    private String API_KEY;

    // Maps a player's UUID to their tracked real-world city
    private final Map<UUID, String> playerLocations = new HashMap<>();

    // Tracks players who are currently experiencing a thunderstorm in their tracked city
    private final Set<UUID> thunderstormPlayers = new HashSet<>();

    // Files used for persistent data storage (saving cities across server restarts)
    private File dataFile;
    private FileConfiguration dataConfig;

    @Override
    public void onEnable() {
        // Generate config.yml if it doesn't exist and load the API key
        saveDefaultConfig();
        API_KEY = getConfig().getString("api-key");

        // Load saved player cities from data.yml
        loadData();

        // Register event listeners (e.g., PlayerQuitEvent)
        getServer().getPluginManager().registerEvents(this, this);

        // Register the /weatherloc command
        if (getCommand("weatherloc") != null) {
            getCommand("weatherloc").setExecutor(this);
        }

        // -------------------------------------------------------------------
        // TASK 1: Global Weather & Time Updater (Runs every 10 minutes)
        // 12000 ticks = 10 minutes in Minecraft time
        // -------------------------------------------------------------------
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Map.Entry<UUID, String> entry : playerLocations.entrySet()) {
                Player player = Bukkit.getPlayer(entry.getKey());

                // Only process if the player is currently online
                if (player != null && player.isOnline()) {
                    updateWeatherForPlayer(player, entry.getValue());
                }
            }
        }, 0L, 12000L);

        // -------------------------------------------------------------------
        // TASK 2: Ambient Thunder Generator (Runs every 2 seconds)
        // 40 ticks = 2 seconds. Adds random thunder sounds for storming cities.
        // -------------------------------------------------------------------
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (UUID playerId : thunderstormPlayers) {
                Player player = Bukkit.getPlayer(playerId);

                // 15% chance to strike thunder every 2 seconds for active storm victims
                if (player != null && player.isOnline() && Math.random() < 0.15) {
                    // Play sound locally so only this specific player hears it
                    player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.0f, (float) (0.8 + Math.random() * 0.4));
                    // Strike thunder near specific player
                    player.getWorld().strikeLightningEffect(player.getLocation());
                }
            }
        }, 0L, 40L);

        getLogger().info("WeatherMod has been successfully enabled!");
    }

    /**
     * Cleans up tracking data when a player disconnects to prevent memory leaks.
     * Note: We do NOT remove them from playerLocations so their city is saved for their next session.
     */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        thunderstormPlayers.remove(uuid);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        // Prevent console from running this player-only command
        if (!(sender instanceof Player player)) {
            sender.sendMessage("You can use this command only in-game.");
            return true;
        }

        // Validate command arguments
        if (args.length == 0) {
            player.sendMessage("Please, set the city: /weatherloc <city>");
            return true;
        }

        // Combine arguments to support multi-word city names (e.g., "New York")
        String city = String.join(" ", args);

        // Save to memory and write to disk immediately
        playerLocations.put(player.getUniqueId(), city);
        savePlayerCity(player.getUniqueId(), city);

        player.sendMessage("Your city " + city + " is now saved!");

        // Trigger an immediate update so the player doesn't have to wait 10 minutes
        updateWeatherForPlayer(player, city);

        return true;
    }

    /**
     * Initializes and loads the data.yml file which stores player-city pairings.
     */
    private void loadData() {
        dataFile = new File(getDataFolder(), "data.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                getLogger().severe("Could not create data.yml!");
                e.printStackTrace();
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);

        // Populate the HashMap with saved UUIDs and cities
        if (dataConfig.contains("locations")) {
            for (String key : dataConfig.getConfigurationSection("locations").getKeys(false)) {
                playerLocations.put(UUID.fromString(key), dataConfig.getString("locations." + key));
            }
        }
    }

    /**
     * Saves a specific player's city choice to data.yml.
     */
    private void savePlayerCity(UUID uuid, String city) {
        dataConfig.set("locations." + uuid.toString(), city);
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            getLogger().severe("Could not save data to data.yml!");
            e.printStackTrace();
        }
    }

    /**
     * Fetches weather and time data from OpenWeatherMap asynchronously,
     * then safely applies it to the player back on the main server thread.
     */
    private void updateWeatherForPlayer(Player player, String city) {
        // Step 1: Run network request off the main thread to prevent server lag/freezes
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                String encodedCity = URLEncoder.encode(city, StandardCharsets.UTF_8);
                String url = "https://api.openweathermap.org/data/2.5/weather?q=" + encodedCity + "&appid=" + API_KEY;

                HttpClient client = HttpClient.newHttpClient();
                HttpRequest request = HttpRequest.newBuilder().uri(URI.create(url)).build();
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

                JsonObject json = com.google.gson.JsonParser.parseString(response.body()).getAsJsonObject();

                // Parse Weather Conditions
                String weatherStatus = json.getAsJsonArray("weather").get(0).getAsJsonObject().get("main").getAsString();
                boolean isRaining = weatherStatus.equals("Rain") || weatherStatus.equals("Thunderstorm") || weatherStatus.equals("Drizzle");
                boolean isThunderstorm = weatherStatus.equals("Thunderstorm");

                // Parse Timezone (Offset in seconds from UTC)
                int timezoneOffset = json.get("timezone").getAsInt();
                Instant now = Instant.now();
                ZonedDateTime localTime = now.atZone(ZoneOffset.ofTotalSeconds(timezoneOffset));

                int hour = localTime.getHour();
                int minute = localTime.getMinute();

                // Convert real-world 24h time to Minecraft's 24000-tick system.
                // Formula shifts MC time so that 0 ticks = 06:00 AM (Sunrise).
                long mcTime = ((hour * 1000) + (minute * 1000 / 60) - 6000 + 24000) % 24000;

                // Step 2: Return to the main thread to safely modify the game world
                Bukkit.getScheduler().runTask(this, () -> {
                    // Double check if player is still online after the HTTP request finishes
                    if (player.isOnline()) {

                        // Apply time globally for the player and freeze the sun in place (false flag)
                        player.setPlayerTime(mcTime, false);

                        // Update thunderstorm tracking set
                        if (isThunderstorm) {
                            thunderstormPlayers.add(player.getUniqueId());
                        } else {
                            thunderstormPlayers.remove(player.getUniqueId());
                        }

                        // Apply weather visuals
                        if (isRaining) {
                            player.setPlayerWeather(org.bukkit.WeatherType.DOWNFALL);
                            // Avoid spamming the chat if it's a thunderstorm, let the lightning speak for itself
                            if (!isThunderstorm) {
                                player.sendMessage("It's raining in " + city + "!");
                            }
                        } else {
                            player.setPlayerWeather(org.bukkit.WeatherType.CLEAR);
                            player.sendMessage("It's clear in " + city + "!");
                        }
                    }
                });
            } catch (Exception e) {
                getLogger().warning("Weather HTTP Error for city " + city + ": " + e.getMessage());
            }
        });
    }
}