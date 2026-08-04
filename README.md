# 🌤️ WeatherMod

A lightweight PaperMC Minecraft plugin that synchronizes in-game player weather with real-world weather data using the OpenWeatherMap API.

## ✨ Features

- **Personalized Weather:** Each player can set their own tracked city using a command, experiencing localized weather independently.
- **Asynchronous Requests:** Uses Java's modern `HttpClient` and Bukkit async tasks to fetch weather data without causing server lag.
- **Immersive Effects:** Triggers rainfall/downfall, custom sound effects, and visual lightning flashes for thunderstorms.
- **Auto-Updates:** Automatically refreshes weather conditions for all active players at a regular interval (every 10 minutes).
- **Memory Efficient:** Automatically cleans up player data on logout to prevent memory leaks.
- **Configurable:** API keys and core settings are easily managed via `config.yml`.

---

## 📋 Commands & Permissions

| Command | Description | Permission |
| :--- | :--- | :--- |
| `/weatherloc <city>` | Sets your real-world city for weather synchronization. | Default (All players) |

---

## ⚙️ Configuration (`config.yml`)

When you first run the plugin, it will generate a `config.yml` file in the `plugins/WeatherMod/` directory. You can insert your OpenWeatherMap API key here:

```yaml
# OpenWeatherMap API Key
api-key: "YOUR_API_KEY_HERE"
```
 ## 🛠️ Requirements & Tech Stack 
 - **Server Software:** PaperMC (tested on version 1.21.11)
 - **Language:** Java 21
 - **Build Tool:** Gradle
 - **Dependencies:** Gson (bundled with Paper)
 
 ## 🚀 Installation 
 1. Download the latest `.jar` release of the plugin.
 2. Drop the file into your server's `plugins/` folder.
 3. Start or restart the server to generate the default configuration file.
 4. Open `plugins/WeatherMod/config.yml`, insert your OpenWeatherMap API key, and run `/reload` or restart the server.
 5. Join the game and type `/weatherloc London` (or your preferred city) to test it out!
