package forge.tools.saveeditor;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
/** Stand-in used only to verify the unmodified CMD; never opens Swing or edits a save. */
public final class EditorMain {
    public static void main(String[] args) throws Exception {
        StringBuilder result=new StringBuilder("cwd="+Path.of("").toAbsolutePath()+"\n");
        result.append("java.home=").append(System.getProperty("java.home")).append('\n');
        result.append("tmp=").append(System.getProperty("java.io.tmpdir")).append('\n');
        for(int i=0;i<args.length;i++)result.append(i).append('=').append(args[i]).append('\n');
        Files.writeString(Path.of("launcher-result.txt"),result,StandardCharsets.UTF_8);
    }
}
