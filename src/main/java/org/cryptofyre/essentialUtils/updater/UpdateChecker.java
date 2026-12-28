package org.cryptofyre.essentialUtils.updater;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.cryptofyre.essentialUtils.util.TextUtil;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.regex.Pattern;

/**
 * Checks for plugin updates via GitHub Releases API using Java's modern HttpClient.
 * Includes strict input/URL/path validation, download size limits, atomic writes,
 * and Folia-safe async execution.
 */
public class UpdateChecker {

    private static final String GITHUB_API_URL = "https://api.github.com/repos/%s/%s/releases/latest";
    private static final String USER_AGENT = "EssentialUtils-UpdateChecker";
    private static final long MAX_DOWNLOAD_BYTES = 50L * 1024L * 1024L; // 50 MB

    private static final Pattern SAFE_IDENTIFIER = Pattern.compile("^[a-zA-Z0-9._-]+$");
    private static final Pattern SAFE_VERSION = Pattern.compile("^[a-zA-Z0-9._-]+$");
    private static final Set<String> ALLOWED_DOWNLOAD_HOSTS = Set.of(
        "github.com",
        "objects.githubusercontent.com"
    );

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();

    private final JavaPlugin plugin;
    private final String owner;
    private final String repo;
    private final boolean enabled;
    private final boolean checkOnStartup;
    private final boolean notifyAdmins;
    private final boolean autoDownload;
    private final String downloadPath;

    private volatile String latestVersion = null;
    private volatile String downloadUrl = null;
    private volatile boolean updateAvailable = false;

    public UpdateChecker(
        JavaPlugin plugin,
        String owner,
        String repo,
        boolean enabled,
        boolean checkOnStartup,
        boolean notifyAdmins,
        boolean autoDownload,
        String downloadPath
    ) {
        this.plugin = plugin;
        this.owner = owner;
        this.repo = repo;
        this.enabled = enabled;
        this.checkOnStartup = checkOnStartup;
        this.notifyAdmins = notifyAdmins;
        this.autoDownload = autoDownload;
        this.downloadPath = downloadPath;
    }

    /**
     * Check for updates asynchronously using Paper/Folia's AsyncScheduler.
     */
    public CompletableFuture<Boolean> checkForUpdates() {
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        if (!enabled) {
            future.complete(false);
            return future;
        }

        if (!isSafeIdentifier(owner) || !isSafeIdentifier(repo)) {
            plugin.getLogger().warning("Updater disabled due to invalid GitHub owner/repo configuration.");
            future.complete(false);
            return future;
        }

        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try {
                URI apiUri = URI.create(String.format(GITHUB_API_URL, owner, repo));
                HttpRequest request = HttpRequest.newBuilder(apiUri)
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/vnd.github.v3+json")
                    .GET()
                    .build();

                HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) {
                    plugin.getLogger().warning("Failed to check for updates: HTTP " + response.statusCode());
                    future.complete(false);
                    return;
                }

                JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
                JsonElement tagElement = json.get("tag_name");
                if (tagElement == null || !tagElement.isJsonPrimitive()) {
                    plugin.getLogger().warning("Update check response missing valid tag_name.");
                    future.complete(false);
                    return;
                }

                String tagName = tagElement.getAsString();
                String parsedVersion = tagName.startsWith("v") ? tagName.substring(1) : tagName;
                if (!isSafeVersion(parsedVersion)) {
                    plugin.getLogger().warning("Rejected unsafe version string from update API: " + parsedVersion);
                    future.complete(false);
                    return;
                }

                String foundDownloadUrl = null;
                if (json.has("assets") && json.get("assets").isJsonArray()) {
                    JsonArray assets = json.getAsJsonArray("assets");
                    for (JsonElement asset : assets) {
                        if (!asset.isJsonObject()) continue;
                        JsonObject assetObj = asset.getAsJsonObject();
                        JsonElement nameEl = assetObj.get("name");
                        JsonElement urlEl = assetObj.get("browser_download_url");
                        if (nameEl == null || urlEl == null) continue;
                        String name = nameEl.getAsString();
                        String candidateUrl = urlEl.getAsString();
                        if (name.endsWith(".jar") && isAllowedDownloadUrl(candidateUrl)) {
                            foundDownloadUrl = candidateUrl;
                            break;
                        }
                    }
                }

                latestVersion = parsedVersion;
                downloadUrl = foundDownloadUrl;
                String currentVersion = plugin.getPluginMeta().getVersion();
                updateAvailable = isNewerVersion(currentVersion, parsedVersion);

                future.complete(updateAvailable);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to check for updates", e);
                future.complete(false);
            }
        });

        return future;
    }

    /**
     * Download the latest release JAR with strict URL, path, and size checks.
     */
    public CompletableFuture<Path> downloadUpdate() {
        CompletableFuture<Path> future = new CompletableFuture<>();
        String url = this.downloadUrl;
        String version = this.latestVersion;

        if (url == null || version == null) {
            future.complete(null);
            return future;
        }

        if (!isSafeVersion(version)) {
            plugin.getLogger().warning("Refusing to download unsafe version: " + version);
            future.complete(null);
            return future;
        }

        if (!isAllowedDownloadUrl(url)) {
            plugin.getLogger().warning("Refusing to download from untrusted URL: " + url);
            future.complete(null);
            return future;
        }

        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            Path tmpPath = null;
            try {
                Path pluginsDir = plugin.getDataFolder().toPath().toAbsolutePath().normalize().getParent();
                if (pluginsDir == null) {
                    plugin.getLogger().warning("Could not resolve plugins directory.");
                    future.complete(null);
                    return;
                }

                Path downloadDir = pluginsDir.resolve(downloadPath).normalize();
                if (!downloadDir.startsWith(pluginsDir)) {
                    plugin.getLogger().warning("Refusing to download outside plugins directory: " + downloadPath);
                    future.complete(null);
                    return;
                }

                String fileName = "EssentialUtils-" + version + ".jar";
                Path targetPath = downloadDir.resolve(fileName).normalize();
                if (!targetPath.startsWith(downloadDir)) {
                    plugin.getLogger().warning("Refusing unsafe target path: " + fileName);
                    future.complete(null);
                    return;
                }

                Files.createDirectories(downloadDir);
                tmpPath = downloadDir.resolve(fileName + ".tmp").normalize();

                plugin.getLogger().info("Downloading update to: " + targetPath);

                HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(60))
                    .header("User-Agent", USER_AGENT)
                    .GET()
                    .build();

                HttpResponse<InputStream> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofInputStream());
                if (response.statusCode() != 200) {
                    plugin.getLogger().warning("Failed to download update: HTTP " + response.statusCode());
                    future.complete(null);
                    return;
                }

                // Verify final URI after redirects is still an allowed HTTPS GitHub host
                if (!isAllowedDownloadUrl(response.uri().toString())) {
                    plugin.getLogger().warning("Refusing download redirected to untrusted URI: " + response.uri());
                    future.complete(null);
                    return;
                }

                long contentLength = response.headers().firstValueAsLong("content-length").orElse(-1L);
                if (contentLength > MAX_DOWNLOAD_BYTES) {
                    plugin.getLogger().warning("Update artifact exceeds maximum allowed size (" + contentLength + " bytes).");
                    future.complete(null);
                    return;
                }

                try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(tmpPath)) {
                    byte[] buffer = new byte[8192];
                    long total = 0;
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        total += read;
                        if (total > MAX_DOWNLOAD_BYTES) {
                            throw new IOException("Update artifact exceeded maximum allowed size of " + MAX_DOWNLOAD_BYTES + " bytes");
                        }
                        out.write(buffer, 0, read);
                    }
                }

                try {
                    Files.move(tmpPath, targetPath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmpPath, targetPath, StandardCopyOption.REPLACE_EXISTING);
                }
                tmpPath = null;

                plugin.getLogger().info("Update downloaded successfully: " + fileName);
                plugin.getLogger().info("Restart the server to apply the update.");

                future.complete(targetPath);
            } catch (Exception e) {
                if (tmpPath != null) {
                    try {
                        Files.deleteIfExists(tmpPath);
                    } catch (IOException ignored) {}
                }
                plugin.getLogger().log(Level.WARNING, "Failed to download update", e);
                future.complete(null);
            }
        });

        return future;
    }

    /**
     * Run the update check on startup if enabled.
     */
    public void runStartupCheck() {
        if (!enabled || !checkOnStartup) {
            return;
        }

        checkForUpdates().thenAccept(hasUpdate -> {
            if (hasUpdate) {
                plugin.getLogger().info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
                plugin.getLogger().info("A new version of EssentialUtils is available!");
                plugin.getLogger().info("Current: " + plugin.getPluginMeta().getVersion());
                plugin.getLogger().info("Latest:  " + latestVersion);
                plugin.getLogger().info("Download: https://github.com/" + owner + "/" + repo + "/releases/latest");
                plugin.getLogger().info("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");

                if (autoDownload && downloadUrl != null) {
                    downloadUpdate();
                }
            } else {
                plugin.getLogger().info("EssentialUtils is up to date.");
            }
        });
    }

    /**
     * Notify an admin player about an available update using their entity scheduler.
     */
    public void notifyPlayer(Player player) {
        if (!enabled || !notifyAdmins || !updateAvailable) {
            return;
        }

        if (!player.hasPermission("essentialutils.admin")) {
            return;
        }

        String releaseUrl = "https://github.com/" + owner + "/" + repo + "/releases/latest";

        Component message = Component.text()
            .append(TextUtil.prefix())
            .append(Component.text("A new version is available! ", NamedTextColor.YELLOW))
            .append(Component.text("v" + latestVersion, NamedTextColor.GREEN))
            .append(Component.text(" - ", NamedTextColor.GRAY))
            .append(Component.text("[Download]", NamedTextColor.AQUA, TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.openUrl(releaseUrl)))
            .build();

        player.getScheduler().run(plugin, task -> player.sendMessage(message), null);
    }

    // ==================== VALIDATION & VERSION COMPARISON ====================

    static boolean isSafeIdentifier(String value) {
        return value != null
            && !value.isEmpty()
            && !value.equals(".")
            && !value.equals("..")
            && SAFE_IDENTIFIER.matcher(value).matches();
    }

    static boolean isSafeVersion(String version) {
        return version != null
            && !version.isEmpty()
            && !version.contains("..")
            && SAFE_VERSION.matcher(version).matches();
    }

    static boolean isAllowedDownloadUrl(String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        try {
            URI uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme())) {
                return false;
            }
            String host = uri.getHost();
            return host != null && ALLOWED_DOWNLOAD_HOSTS.contains(host.toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Compare semantic base versions (major.minor.patch) FIRST;
     * compare "-build.N" suffixes only when base versions are equal.
     */
    static boolean isNewerVersion(String current, String remote) {
        if (current == null || remote == null) return false;

        if (current.endsWith("-dev") && !remote.endsWith("-dev")) {
            return true;
        }

        try {
            String currentBase = current.split("-", 2)[0];
            String remoteBase = remote.split("-", 2)[0];

            String[] currentParts = currentBase.split("\\.");
            String[] remoteParts = remoteBase.split("\\.");

            int maxLen = Math.max(currentParts.length, remoteParts.length);
            for (int i = 0; i < maxLen; i++) {
                int currentPart = i < currentParts.length ? Integer.parseInt(currentParts[i]) : 0;
                int remotePart = i < remoteParts.length ? Integer.parseInt(remoteParts[i]) : 0;

                if (remotePart > currentPart) return true;
                if (remotePart < currentPart) return false;
            }

            // Base versions are equal: compare build numbers if both present
            int currentBuild = extractBuildNumber(current);
            int remoteBuild = extractBuildNumber(remote);
            if (currentBuild >= 0 && remoteBuild >= 0) {
                return remoteBuild > currentBuild;
            }
            return remoteBuild >= 0 && currentBuild < 0;
        } catch (NumberFormatException e) {
            return !current.equals(remote);
        }
    }

    private static int extractBuildNumber(String version) {
        int idx = version.indexOf("-build.");
        if (idx < 0) return -1;
        try {
            return Integer.parseInt(version.substring(idx + 7));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // Getters
    public boolean isUpdateAvailable() { return updateAvailable; }
    public String getLatestVersion() { return latestVersion; }
    public String getDownloadUrl() { return downloadUrl; }
    public boolean isEnabled() { return enabled; }
    public boolean shouldNotifyAdmins() { return notifyAdmins; }
}
