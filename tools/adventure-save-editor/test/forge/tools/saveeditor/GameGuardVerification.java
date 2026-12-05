package forge.tools.saveeditor;
import java.io.IOException;
import java.nio.file.*;
/** Probe for a system-Java game command line, separate from bundled-runtime detection. */
public final class GameGuardVerification {
    public static void main(String[] args) throws Exception {
        if(args.length>2) {
            var info=ProcessHandle.of(Long.parseLong(args[2])).orElseThrow().info();
            System.out.println("CHILD command="+info.command());
            System.out.println("CHILD commandLine="+info.commandLine());
            System.out.println("CHILD arguments="+info.arguments().map(java.util.Arrays::toString));
        }
        boolean rejected=false;
        try{SaveEditor.requireGameClosed(Path.of(args[0]));}catch(IOException expected){rejected=true;System.out.println("QUERY REJECT "+expected.getMessage());}
        if(args.length>3) {
            byte[] before=Files.readAllBytes(Path.of(args[3]));
            boolean writeRejected=false;
            try(var document=SaveEditor.open(Path.of(args[3]))) {
                try {SaveEditor.apply(document,98765,java.util.List.of(),null,Path.of(args[0]));}
                catch(IOException expected){writeRejected=true;System.out.println("SAVE REJECT "+expected.getMessage());}
            }
            if(writeRejected!=Boolean.parseBoolean(args[1]))throw new AssertionError("apply rejected="+writeRejected);
            if(writeRejected&&!java.util.Arrays.equals(before,Files.readAllBytes(Path.of(args[3]))))throw new AssertionError("rejected save changed");
            System.out.println("SAVE rejection and file preservation verified="+writeRejected);
        }
        if(rejected!=Boolean.parseBoolean(args[1]))throw new AssertionError("game command-line detection="+rejected);
        for(int i=0;i<20&&Thread.getAllStackTraces().keySet().stream().anyMatch(t->t.isAlive()&&t.getName().equals("forge-editor-process-query"));i++)Thread.sleep(50);
        if(Thread.getAllStackTraces().keySet().stream().anyMatch(t->t.isAlive()&&t.getName().equals("forge-editor-process-query")))throw new AssertionError("query reader thread leaked");
        System.out.println("PASS command-line guard rejected="+rejected);
    }
}
