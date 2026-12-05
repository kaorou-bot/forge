package forge.assets;

import forge.Forge;
import forge.GuiMobile;
import forge.gui.FThreads;
import forge.gui.GuiBase;
import forge.localinstance.properties.ForgeConstants;
import forge.screens.SplashScreen;
import forge.util.Localizer;
import org.mockito.MockedStatic;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.Mockito.*;
import static org.testng.Assert.*;

/** Each child JVM starts with real, uninitialized language bundles; only UI/thread boundaries are mocked. */
public class AssetsDownloaderColdStartTest {
    @DataProvider(name = "coldStarts")
    public Object[][] coldStarts() {
        return new Object[][] {{"standalone-zh"}, {"standalone-en"}, {"exited"},
                {"android-flag"}, {"android-no-flag"}, {"desktop-false"},
                {"desktop-unset"}, {"standalone-null"}};
    }

    @Test(dataProvider = "coldStarts")
    public void coldStartUsesRealLanguageBundles(String scenario) throws Exception {
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.isDirectory(root.resolve("forge-gui/res"))) {
            root = root.getParent();
        }
        assertNotNull(root, "Resource root must exist");
        String configured = System.getProperty("forge.independent.testRoot");
        Path output = configured == null ? Path.of("target", "cold-start-tests") : Path.of(configured);
        Files.createDirectories(output);
        Path fixture = Files.createTempDirectory(output, "cold-" + scenario + "-").toAbsolutePath();
        Path languages = Files.createDirectories(fixture.resolve("res/languages"));
        for (String file : List.of("en-US.properties", "zh-CN.properties")) {
            Files.copy(root.resolve("forge-gui/res/languages").resolve(file), languages.resolve(file));
        }
        Files.writeString(fixture.resolve("forge.profile.properties"),
                "userDir=./data/\ncacheDir=./cache/\n", StandardCharsets.UTF_8);
        Path log = fixture.resolve("probe.log");
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        String javaCommand = System.getProperty("os.name", "").startsWith("Windows") ? "java.exe" : "java";
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", javaCommand).toString(),
                "-Djava.awt.headless=true", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8",
                "-Dstderr.encoding=UTF-8",
                "-Duser.home=" + fixture.resolve("home"), "-Djava.io.tmpdir=" + fixture,
                "-cp", classpath, ColdStartProbe.class.getName(), scenario);
        builder.directory(fixture.toFile()).redirectErrorStream(true).redirectOutput(log.toFile());
        builder.environment().put("APPDATA", fixture.resolve("home/roaming").toString());
        builder.environment().put("LOCALAPPDATA", fixture.resolve("home/local").toString());
        Process process = builder.start();
        try {
            assertTrue(process.waitFor(90, TimeUnit.SECONDS), "Cold probe timeout: " + log);
            assertEquals(process.exitValue(), 0, Files.readString(log, StandardCharsets.UTF_8));
            assertTrue(Files.readString(log, StandardCharsets.UTF_8).contains("PASS " + scenario));
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(10, TimeUnit.SECONDS);
            }
        }
    }

    /** Also executable unchanged against a candidate JAR, without any compiled product classes on its classpath. */
    public static final class ColdStartProbe {
        private static final class LegacyPathReached extends RuntimeException {
            private static final long serialVersionUID = 1L;
        }

        private static void require(boolean condition, String message) {
            if (!condition) {
                throw new AssertionError(message);
            }
        }

        private static boolean hasBundles(Localizer localizer) throws Exception {
            Field primary = Localizer.class.getDeclaredField("resourceBundle");
            Field english = Localizer.class.getDeclaredField("englishBundle");
            primary.setAccessible(true);
            english.setAccessible(true);
            return primary.get(localizer) != null || english.get(localizer) != null;
        }

        public static void main(String[] args) throws Exception {
            String scenario = args[0];
            boolean android = scenario.startsWith("android-");
            boolean legacy = android || scenario.startsWith("desktop-");
            boolean exited = scenario.equals("exited");
            boolean nullCallback = scenario.equals("standalone-null");
            boolean english = scenario.equals("standalone-en");
            GuiBase.setInterface(new GuiMobile("./"));
            GuiBase.setIsAndroid(android);
            System.out.println("Isolated data=" + ForgeConstants.USER_DIR);
            if (scenario.equals("desktop-unset") || scenario.equals("android-no-flag")) {
                System.clearProperty("forge.adventure.standalone");
            } else {
                System.setProperty("forge.adventure.standalone", scenario.equals("desktop-false") ? "false" : "true");
            }
            Forge.locale = english ? "en-US" : "zh-CN";
            Localizer localizer = Forge.getLocalizer();
            require(localizer == Localizer.getInstance(), "Use actual Forge singleton");
            require(!hasBundles(localizer), "Language bundles must be uninitialized before checkForUpdates");
            System.out.println("BEFORE: real Localizer bundles uninitialized");
            String expected = english ? "Loading game resources..." : "正在加载游戏资源";
            SplashScreen splash = mock(SplashScreen.class, RETURNS_DEEP_STUBS);
            AtomicInteger callbacks = new AtomicInteger();
            try (MockedStatic<Forge> forge = mockStatic(Forge.class);
                 MockedStatic<FThreads> threads = mockStatic(FThreads.class)) {
                forge.when(Forge::getLocalizer).thenCallRealMethod();
                forge.when(Forge::getSplashScreen).thenReturn(splash);
                forge.when(Forge::getDeviceAdapter).thenThrow(new LegacyPathReached());
                forge.when(() -> Forge.exitAnimation(false)).thenAnswer(call -> null);
                threads.when(() -> FThreads.invokeInBackgroundThread(any(Runnable.class))).thenAnswer(call -> {
                    ((Runnable) call.getArgument(0)).run();
                    return null;
                });
                Runnable callback = () -> {
                    require(localizer.getMessage("lblLoadingGameResources").equals(expected), "Language ready before callback");
                    callbacks.incrementAndGet();
                };
                Forge.advStartup = true;
                Forge.isMobileAdventureMode = false;
                if (legacy) {
                    boolean reached = false;
                    try {
                        AssetsDownloader.checkForUpdates(false, callback);
                    } catch (LegacyPathReached expectedStop) {
                        reached = true;
                    }
                    require(reached, "Must enter original update path before any network");
                    require(hasBundles(localizer) == android, "Only Android initializes in legacy path");
                    if (android) {
                        require(localizer.getMessage("lblLoadingGameResources").equals(expected), "Android initialization preserved");
                    }
                } else {
                    AssetsDownloader.checkForUpdates(exited, nullCallback ? null : callback);
                    require(hasBundles(localizer) != exited, "Initialization must respect exited guard");
                    if (!exited) {
                        require(localizer.getMessage("lblLoadingGameResources").equals(expected), "Actual loading message");
                        if (nullCallback) {
                            require(Forge.isMobileAdventureMode, "Null callback preserves Adventure state");
                            forge.verify(() -> Forge.exitAnimation(false), times(1));
                        } else {
                            verify(splash.getProgressBar(), times(1)).setDescription(expected);
                            threads.verify(() -> FThreads.invokeInBackgroundThread(any(Runnable.class)), times(1));
                            System.out.println("MESSAGE=" + localizer.getMessage("lblLoadingGameResources"));
                        }
                    }
                    forge.verify(Forge::getDeviceAdapter, never());
                }
                require(callbacks.get() == (!legacy && !exited && !nullCallback ? 1 : 0), "Callback count");
                System.out.println("CALLBACKS=" + callbacks.get());
            }
            System.out.println("PASS " + scenario);
        }
    }
}
