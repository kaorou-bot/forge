package forge.app;
import java.nio.file.*;
/** Inert process with a game-shaped command line; never opens the real game. */
public final class Main {
    public static void main(String[] args) throws Exception {
        Files.writeString(Path.of(args[0]),"ready");
        System.in.read();
    }
}
