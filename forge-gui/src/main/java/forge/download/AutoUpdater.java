package forge.download;

import forge.gui.GuiBase;
import forge.gui.download.GuiDownloadZipService;
import forge.gui.util.SOptionPane;
import forge.localinstance.properties.ForgePreferences;
import forge.localinstance.properties.ForgeConstants;
import forge.model.FModel;
import forge.util.*;
import org.apache.commons.lang3.StringUtils;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static forge.localinstance.properties.ForgeConstants.GITHUB_SNAPSHOT_URL;
import static forge.localinstance.properties.ForgeConstants.RELEASE_URL;

public class AutoUpdater {
    private static final boolean VERSION_FROM_METADATA = true;
    private static final Localizer localizer = Localizer.getInstance();

    /** This community localization updates exclusively from its packaged mirror. */
    public static final String COMMUNITY_UPDATE_CHANNEL = CommunityEditionInfo.UPDATE_CHANNEL_NAME;
    public static final String[] updateChannels = new String[]{COMMUNITY_UPDATE_CHANNEL};

    private final boolean isLoading;
    private String updateChannel;
    private String version;
    private final String buildVersion;
    private String versionUrlString;
    private String packageUrl;
    private String packagePath;
    private String packageFilename;
    private long packageSize;
    private String packageSha256 = "";
    private String fullPackageUrl;
    private String fullPackageFilename;
    private long fullPackageSize;
    private String fullPackageSha256 = "";
    private boolean patchSelected;
    private String buildDate = "";
    private Date snapsBuildDate;

    public AutoUpdater(boolean loading) {
        isLoading = loading;
        updateChannel = FModel.getPreferences().getPref(ForgePreferences.FPref.AUTO_UPDATE);
        buildVersion = BuildInfo.getVersionString();
    }

    public Date getSnapsBuildDate() {
        return snapsBuildDate;
    }

    /** @param canExit asks the user whether Forge may close, before an update closes it */
    public boolean attemptToUpdate(CompletableFuture<String> cf, BooleanSupplier canExit) {
        if (!verifyUpdateable()) {
            return false;
        }
        try {
            if (downloadUpdate(cf, canExit)) {
                extractAndRestart();
            }
        } catch (IOException | URISyntaxException | ExecutionException | InterruptedException e) {
            return false;
        }
        return true;
    }

    private void extractAndRestart() {
        extractUpdate();
        restartForge();
    }

    public boolean verifyUpdateable() {
        // This distribution must never fall back to the upstream snapshot or release
        // servers. The packaged mirror manifest is the single source of updates.
        if (!ForgeUpdateConfig.isMirrorEnabled()) {
            System.err.println("Community update mirror is not configured; update check cancelled.");
            return false;
        }
        updateChannel = COMMUNITY_UPDATE_CHANNEL;
        return verifyMirrorUpdate();
    }

    private boolean testNetConnection() {
        // test against the host updates are actually fetched from;
        // releases.cardforge.org is no longer reachable and blocked all updates
        String host;
        try {
            host = new URL(versionUrlString).getHost();
        } catch (MalformedURLException e) {
            host = "github.com";
        }
        try (Socket socket = new Socket()) {
            InetSocketAddress address = new InetSocketAddress(host, 443);
            socket.connect(address, 1000);
            return true;
        } catch (IOException e) {
            return false; // Either timeout or unreachable or failed DNS lookup.
        }
    }

    private boolean compareBuildWithLatestChannelVersion() {
        try {
            retrieveVersion();
            if (buildVersion.contains("SNAPSHOT")) {
                URL url = new URL(GITHUB_SNAPSHOT_URL + "build.txt");
                SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
                snapsBuildDate = simpleDateFormat.parse(FileUtil.readFileToString(url));
                buildDate = BuildInfo.getTimestamp().toString();
                return BuildInfo.verifyTimestamp(snapsBuildDate);
            }
            if (StringUtils.isEmpty(version) ) {
                return false;
            }
            if (buildVersion.equals(version)) {
                return false;
            }
        }
        catch (Exception e) {
            SOptionPane.showOptionDialog(e.getMessage(), localizer.getMessage("lblError"), null, List.of("Ok"));
            return false;
        }
        // If version doesn't match, it's assummably newer.
        return true;
    }

    private boolean verifyMirrorUpdate() {
        versionUrlString = ForgeUpdateConfig.getManifestUrl();
        if (!testNetConnection()) {
            return false;
        }
        try {
            final UpdateManifest manifest = UpdateManifest.load(versionUrlString);
            final UpdateManifest.Artifact artifact = manifest.desktop();
            if (!artifact.isPresent()) {
                return false;
            }
            version = artifact.version().isEmpty() ? manifest.version() : artifact.version();
            fullPackageUrl = manifest.resolveUrl(artifact);
            fullPackageFilename = new File(new URL(fullPackageUrl).getPath()).getName();
            fullPackageSize = artifact.size();
            fullPackageSha256 = artifact.sha256();
            UpdateManifest.Artifact selected = artifact;
            final UpdateManifest.Artifact patch = manifest.desktopPatch();
            final Path marker = Path.of(ForgeConstants.ASSETS_DIR, "forge-community-version.txt");
            final Path uninstaller = Path.of(ForgeConstants.ASSETS_DIR, "unins000.exe");
            if (System.getProperty("os.name", "").toLowerCase().contains("windows")
                    && patch.isPresent() && buildVersion.equals(manifest.desktopPatchFrom())
                    && Files.isRegularFile(marker) && Files.isRegularFile(uninstaller)
                    && Files.isWritable(marker.toAbsolutePath().getParent())
                    && buildVersion.equals(Files.readString(marker).trim())) {
                selected = patch;
            }
            patchSelected = selected == patch;
            packageUrl = manifest.resolveUrl(selected);
            packageFilename = new File(new URL(packageUrl).getPath()).getName();
            packageSize = selected.size();
            packageSha256 = selected.sha256();
            return !buildVersion.equals(version);
        } catch (IOException e) {
            SOptionPane.showOptionDialog(e.getMessage(), localizer.getMessage("lblError"), null, List.of("Ok"));
            return false;
        }
    }

    private void retrieveVersion() throws MalformedURLException {
        if (VERSION_FROM_METADATA && updateChannel.equalsIgnoreCase(localizer.getMessageorUseDefault("lblRelease", "Release"))) {
            extractVersionFromMavenRelease();
        } else {
            URL versionUrl = new URL(versionUrlString);
            version = FileUtil.readFileToString(versionUrl);
        }
        if (updateChannel.equalsIgnoreCase(localizer.getMessageorUseDefault("lblRelease", "Release"))) {
            packageUrl = RELEASE_URL + "forge/forge-gui-desktop/" + version + "/forge-gui-desktop-" + version + ".tar.bz2";
        } else {
            packageUrl = GITHUB_SNAPSHOT_URL + "forge-installer-" + version + ".jar";
        }
        packageFilename = new File(URI.create(packageUrl).getPath()).getName();
    }

    private void extractVersionFromMavenRelease() throws MalformedURLException {
        String RELEASE_MAVEN_METADATA = RELEASE_URL + "forge/forge-gui-desktop/maven-metadata.xml";
        URL metadataUrl = new URL(RELEASE_MAVEN_METADATA);
        String xml = FileUtil.readFileToString(metadataUrl);

        Pattern p = Pattern.compile("<release>(.*)</release>");
        Matcher m = p.matcher(xml);
        while (m.find()) {
            version = m.group(1);
        }
    }

    private boolean downloadUpdate(CompletableFuture<String> cf, BooleanSupplier canExit) throws URISyntaxException, IOException, ExecutionException, InterruptedException {
        // TODO Change the "auto" to be more auto.
        if (isLoading) {
            // We need to preload enough of a Skins to show a dialog and a button if we're in loading
            // splashScreen.prepareForDialogs();
            return downloadFromBrowser();
        }
        String logs = snapsBuildDate == null ? "" : cf.get();
        String v = snapsBuildDate == null ? version : version + TextUtil.enclosedParen(snapsBuildDate.toString());
        String b = buildDate.isEmpty() ? buildVersion : buildVersion + TextUtil.enclosedParen(buildDate);
        String message = localizer.getMessage("lblNewVersionForgeAvailableUpdateConfirm", v, b) + logs;
        final List<String> options = List.of(localizer.getMessage("lblUpdateNow"), localizer.getMessage("lblUpdateLater"));
        if (SOptionPane.showOptionDialog(message, localizer.getMessage("lblNewVersionAvailable"), null, options, 0) == 0) {
            return canExit.getAsBoolean() && downloadFromForge();
        }

        return false;
    }

    private boolean downloadFromBrowser() throws URISyntaxException, IOException {
        final Desktop desktop = Desktop.isDesktopSupported() ? Desktop.getDesktop() : null;
        if (desktop != null && desktop.isSupported(Desktop.Action.BROWSE)) {
            // Linking directly there will auto download, but won't auto-update
            desktop.browse(new URI(packageUrl));
            return true;
        } else {
            System.out.println("Download latest version: " + packageUrl);
            return false;
        }
    }

    private boolean downloadFromForge() {
        System.out.println("Downloading update from " + packageUrl + " to Downloads folder");
        WaitCallback<Boolean> callback = new WaitCallback<Boolean>() {
            @Override
            public void run() {
                GuiBase.getInterface().download(new GuiDownloadZipService("Auto Updater", localizer.getMessage("lblNewVersionDownloading"), packageUrl, System.getProperty("user.home") + "/Downloads/", null, null, true, packageSize, packageSha256) {
                    @Override
                    public void downloadAndUnzip() {
                        packagePath = download(packageFilename);
                        if (packagePath == null && patchSelected) {
                            // A missing or corrupted delta is not a release blocker.
                            packagePath = new GuiDownloadZipService("Auto Updater",
                                    localizer.getMessage("lblNewVersionDownloading"), fullPackageUrl,
                                    System.getProperty("user.home") + "/Downloads/", null, progressBar,
                                    true, fullPackageSize, fullPackageSha256).download(fullPackageFilename);
                        }
                        if (packagePath != null) {
                            restartAndUpdate(packagePath);
                        }
                    }
                }, this);
            }
        };

        SwingUtilities.invokeLater(callback);

        return false;
    }
    private void restartAndUpdate(String packagePath) {
        if (SOptionPane.showOptionDialog(localizer.getMessage("lblForgeUpdateMessage", packagePath), localizer.getMessage("lblRestart"), null, List.of(localizer.getMessage("lblOK")), 0) == 0) {
            final Desktop desktop = Desktop.isDesktopSupported() ? Desktop.getDesktop() : null;
            if (desktop != null) {
                try {
                    File installer = new File(packagePath);
                    if (installer.exists()) {
                        if (packagePath.endsWith(".jar")) {
                            installer.setExecutable(true, false);
                            desktop.open(installer);
                        } else if (packagePath.toLowerCase().endsWith(".exe")) {
                            desktop.open(installer);
                        } else {
                            desktop.open(installer.getParentFile());
                        }
                    }
                } catch (IOException e) {
                    e.printStackTrace();
                }
            } else {
                System.out.println(packagePath);
            }
            System.exit(0);
        }
    }
    private void extractUpdate() {
        // TODO Something like https://stackoverflow.com/questions/315618/how-do-i-extract-a-tar-file-in-java
        final Desktop desktop = Desktop.isDesktopSupported() ? Desktop.getDesktop() : null;
        if (desktop != null) {
            try {
                desktop.open(new File(packagePath).getParentFile());
            } catch (IOException e) {
                e.printStackTrace();
            }
        } else {
            System.out.println(packagePath);
        }
    }

    private void restartForge() {
        if (isLoading || SOptionPane.showConfirmDialog(localizer.getMessage("lblForgeHasBeenUpdateRestartForgeToUseNewVersion"), localizer.getMessage("lblExitNowConfirm"))) {
            System.exit(0);
        }
    }
}
