package forge.tools.saveeditor;
import java.nio.channels.FileChannel;
import java.nio.file.*;
/** Standalone non-game child; its classpath contains no product JAR. */
public final class HelperProcess {
    public static void main(String[] args) throws Exception {
        if(args[0].equals("lock")) {
            try(var channel=FileChannel.open(Path.of(args[1]),StandardOpenOption.CREATE,StandardOpenOption.WRITE);var lock=channel.lock()) {
                Files.writeString(Path.of(args[2]),"ready");System.in.read();
            }
        } else {Files.writeString(Path.of(args[2]),"ready");System.in.read();}
    }
}
