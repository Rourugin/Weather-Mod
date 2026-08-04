package com.makssmef.weatherMod;

import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.io.Console;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;


public class WeatherMod extends JavaPlugin implements CommandExecutor, org.bukkit.event.Listener {
    String API_KEY;
    Map<UUID, String> playerLocations = new HashMap<>();

    @Override
    public void onEnable() {
        if (getCommand("weatherloc") != null) {
            getCommand("weatherloc").setExecutor(this);
        }

        API_KEY = getConfig().getString("api-key");

        long ticks = 12000L;

        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Map.Entity<UUID, String> entry : playerLocations.entrySet()) {
                UUID playerId = entry.getKey();
                String city = entry.getValue();

                Player player = Bukkit.getPlayer(playerId);

                if (player != null && player.isOnline()) {
                    UpdateWeatherForPlayer(player, city);
                }
            }
        }, 0L, ticks);

        getServer().getPluginManager().registerEvents(this, this);

        getLogger().info("Weather Mod works");
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("You can use this command only in game");
            return true;
        }

        if (args.length == 0) {
            player.sendMessage("Please, set the city: /weatherloc <city>");
            return true;
        }

        String city = String.join(" ", args);
        playerLocations.put(player.getUniqueId(), city);

        player.sendMessage("Your city " + city + " is saved now");

        UpdateWeatherForPlayer(player, city);

        return true;
    }

    @org.bukkit.event.EventHandler
    public void onPlayerQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        playerLocations.remove(event.getPlayer().getUniqueId());
    }

    void UpdateWeatherForPlayer(Player player, String city) {
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            try {
                String encodedCity = URLEncoder.encode(city, StandardCharsets.UTF_8);
                String url = "https://api.openweathermap.org/data/2.5/weather?q=" + encodedCity + "&appid=" + API_KEY;

                HttpClient client = HttpClient.newHttpClient();
                HttpRequest request = HttpRequest.newBuilder().uri(URI.create(url)).build();

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                JsonObject json = com.google.gson.JsonParser.parseString(response.body()).getAsJsonObject();
                String weatherStatus = json.getAsJsonArray("weather").get(0).getAsJsonObject().get("main").getAsString();

                boolean isRaining = weatherStatus.equals("Rain") || weatherStatus.equals("Thunderstorm") || weatherStatus.equals("Drizzle");
                boolean isThunderstorm = weatherStatus.equals("Thunderstorm");

                Bukkit.getScheduler().runTask(this, () -> {
                    if (player.isOnline()) {
                        if (isRaining) {
                            player.setPlayerWeather(org.bukkit.WeatherType.DOWNFALL);
                            if (isThunderstorm) {
                                player.sendMessage("It's a thunderstorm in " + city + "!");
                                player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.0f, 1.0f);

                                player.getWorld().strikeLightningEffect(player.getLocation());
                            } else {
                                player.sendMessage("It's raining in " + city + "! Changing in-game weather.");
                            }
                        } else {
                            player.setPlayerWeather(org.bukkit.WeatherType.CLEAR);
                            player.sendMessage("It's clear in " + city + "!");
                        }
                    }
                });
            } catch (Exception e) {
                getLogger().warning("Weather HTTP Error: " + e.getMessage());
                player.sendMessage("Can't find the city or service is unavailable");
            }
        });
    }
}
