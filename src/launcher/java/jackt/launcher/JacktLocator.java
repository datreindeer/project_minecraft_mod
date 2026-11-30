package jackt.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.loading.progress.StartupNotificationManager;
import net.neoforged.neoforgespi.ILaunchContext;
import net.neoforged.neoforgespi.locating.IDiscoveryPipeline;
import net.neoforged.neoforgespi.locating.IModFileCandidateLocator;
import net.neoforged.neoforgespi.locating.IncompatibleFileReporting;
import net.neoforged.neoforgespi.locating.ModFileDiscoveryAttributes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * JacktLauncher.jar, the only file a player puts in mods: before NeoForge looks for mods it fetches the latest GitHub
 * release into &lt;game dir&gt;/jackt and hands that jar to the loader, so an update applies without a restart. Offline
 * (or on a bad download) the last fetched jar is used. An older jackt jar left in mods is harmless: the loader picks the
 * newest version of a mod id, so a newer local build there still wins.
 */
public final class JacktLocator implements IModFileCandidateLocator {
    private static final Logger LOGGER = LoggerFactory.getLogger("JacktLauncher");
    private static final String LATEST = "https://api.github.com/repos/datreindeer/project_minecraft_mod/releases/latest";
    private static final String DOWNLOADS = "https://github.com/datreindeer/project_minecraft_mod/releases/download/";

    record Release(String name, String url, String sha256) {}

    @Override
    public void findCandidates(ILaunchContext context, IDiscoveryPipeline pipeline) {
        Path dir = FMLPaths.GAMEDIR.get().resolve("jackt");
        try {
            Files.createDirectories(dir);
            update(dir);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not check for a Jackt update, using the last downloaded version: {}", e.toString());
        }
        Path jar = installed(dir);
        if (jar != null) pipeline.addPath(jar, ModFileDiscoveryAttributes.DEFAULT, IncompatibleFileReporting.ERROR);
        else LOGGER.error("No Jackt jar has been downloaded yet; start once with an internet connection");
    }

    private static void update(Path dir) throws IOException, InterruptedException {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL).build();
        HttpResponse<String> answer = http.send(request(LATEST, 10), HttpResponse.BodyHandlers.ofString());
        if (answer.statusCode() != 200) throw new IOException("GitHub answered " + answer.statusCode());
        Release release = parse(answer.body());
        Path target = dir.resolve(release.name());
        if (Files.exists(target) && release.sha256().equals(sha256(target))) return;

        StartupNotificationManager.addModMessage("Downloading " + release.name() + "...");
        LOGGER.info("Downloading {}", release.name());
        Path part = dir.resolve(release.name() + ".part");
        HttpResponse<Path> download = http.send(request(release.url(), 300), HttpResponse.BodyHandlers.ofFile(part));
        if (download.statusCode() != 200 || !release.sha256().equals(sha256(part))) {
            Files.deleteIfExists(part);
            throw new IOException("Bad download of " + release.name() + " (status " + download.statusCode() + ")");
        }
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        try (var old = Files.newDirectoryStream(dir, "jackt-*.jar")) {
            for (Path jar : old) if (!jar.equals(target)) jar.toFile().delete();
        }
    }

    private static HttpRequest request(String url, int seconds) {
        return HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "jackt-launcher")
                .timeout(Duration.ofSeconds(seconds)).build();
    }

    /** The release's mod jar; only a plain file name, from this repo's downloads, with GitHub's checksum is accepted. */
    static Release parse(String json) throws IOException {
        for (JsonElement element : JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("assets")) {
            JsonObject asset = element.getAsJsonObject();
            String name = asset.get("name").getAsString();
            if (!name.matches("jackt-[0-9.]+\\.jar")) continue;
            String url = asset.get("browser_download_url").getAsString();
            JsonElement digest = asset.get("digest");
            if (!url.startsWith(DOWNLOADS) || digest == null || digest.isJsonNull() || !digest.getAsString().startsWith("sha256:"))
                throw new IOException("Release asset " + name + " has an unexpected address or no checksum");
            return new Release(name, url, digest.getAsString().substring("sha256:".length()));
        }
        throw new IOException("The latest release has no Jackt jar");
    }

    /** Self-check of what {@link #parse} accepts (gradlew checkLauncher, part of check). */
    public static void main(String[] args) throws IOException {
        String good = DOWNLOADS + "v1.2.3/jackt-1.2.3.jar";
        if (!parse(asset("jackt-1.2.3.jar", good, "\"sha256:ab\"")).sha256().equals("ab")) throw new AssertionError("good release");
        for (String bad : new String[] {asset("jackt-1.2.3.jar", "https://example.com/jackt-1.2.3.jar", "\"sha256:ab\""),
                asset("jackt-1.2.3.jar", good, "null"), asset("jackt-../1.jar", good, "\"sha256:ab\""),
                asset("JacktLauncher.jar", good, "\"sha256:ab\"")}) {
            try {
                parse(bad);
            } catch (IOException expected) {
                continue;
            }
            throw new AssertionError("accepted " + bad);
        }
    }

    private static String asset(String name, String url, String digest) {
        return "{\"assets\":[{\"name\":\"" + name + "\",\"browser_download_url\":\"" + url + "\",\"digest\":" + digest + "}]}";
    }

    private static String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[65536];
            for (int read; (read = in.read(buffer)) > 0; ) digest.update(buffer, 0, read);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The downloaded jar (a successful update leaves only one; if an old one could not be removed, the loader gets the newest file). */
    private static Path installed(Path dir) {
        try (var files = Files.list(dir)) {
            List<Path> jars = files.filter(p -> p.getFileName().toString().matches("jackt-[0-9.]+\\.jar")).toList();
            return jars.stream().max((a, b) -> Long.compare(a.toFile().lastModified(), b.toFile().lastModified())).orElse(null);
        } catch (IOException e) {
            LOGGER.error("Could not read {}", dir, e);
            return null;
        }
    }
}
