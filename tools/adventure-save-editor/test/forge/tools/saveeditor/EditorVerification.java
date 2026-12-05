package forge.tools.saveeditor;

import forge.StaticData;
import forge.card.CardDb;
import forge.deck.CardPool;
import forge.item.PaperCard;
import forge.adventure.util.SaveFileData;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.zip.*;

/** Headless integration checks against the packaged editor and actual game serialization/card data. */
public final class EditorVerification {
    private static Path out, game, original, guard;
    private static CardCatalog catalog;
    private static int passed;
    private interface Work { void run() throws Exception; }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    private static void test(String name, Work work) throws Exception {
        work.run(); passed++; System.out.println("PASS " + name); System.out.flush();
    }
    private static Path copy(String name) throws Exception {
        Path path=out.resolve("fixtures").resolve(name+".sav").normalize();
        check(path.startsWith(out),"fixture containment");
        return Files.copy(original,path);
    }
    private static void sameFields(SaveFileData a, SaveFileData b, Set<String> exceptions) {
        check(a.keySet().equals(b.keySet()),"field names preserved");
        for(String key:a.keySet()) if(!exceptions.contains(key)) check(Arrays.equals(a.get(key),b.get(key)),"field bytes preserved: "+key);
    }
    private static void unchangedExcept(SaveEditor.Document a,SaveEditor.Document b,boolean gold,boolean cards) {
        sameFields(a.main,b.main,Set.of("player"));
        Set<String> allowed=new HashSet<>();if(gold)allowed.add("gold");if(cards)allowed.add("cards");
        sameFields(a.player,b.player,allowed);
        check(Objects.equals(a.header.name,b.header.name),"header name");
        check(Objects.equals(a.header.saveDate,b.header.saveDate),"header date");
        check(a.header.preview.getWidth()==b.header.preview.getWidth()&&a.header.preview.getHeight()==b.header.preview.getHeight(),"header preview dimensions");
        check(a.header.preview.getPixels().duplicate().clear().equals(b.header.preview.getPixels().duplicate().clear()),"header PNG decoded pixels");
    }
    private static void noTemp() throws Exception {
        try(var paths=Files.list(out.resolve("fixtures"))) { check(paths.noneMatch(p->p.getFileName().toString().startsWith(".editor-")&&p.toString().endsWith(".tmp")),"temporary files cleaned"); }
    }
    private static void reject(SaveEditor.Document doc,Integer gold,List<SaveEditor.Addition> additions,Path checkGame) throws Exception {
        byte[] before=Files.readAllBytes(doc.path);boolean refused=false;
        try { SaveEditor.apply(doc,gold,additions,catalog,checkGame); }
        catch(IOException expected) { refused=true;System.out.println("REJECT "+expected.getMessage()); }
        check(refused,"invalid operation must be refused");check(Arrays.equals(before,Files.readAllBytes(doc.path)),"rejection leaves save untouched");noTemp();
    }
    private static void writeVariant(Path path,SaveEditor.Document doc,String[] cards) throws Exception {
        SaveFileData player=new SaveFileData();player.putAll(doc.player);player.put("cards",SaveEditor.serialize(cards));
        SaveFileData main=new SaveFileData();main.putAll(doc.main);main.put("player",SaveEditor.serialize(player));
        try(var stream=new ObjectOutputStream(new DeflaterOutputStream(Files.newOutputStream(path)))) { stream.writeObject(doc.header);stream.writeObject(main); }
    }
    private static CardCatalog.Card exact(String name) {
        return catalog.search(name,200).stream().filter(c->c.english().equals(name)).findFirst().orElseThrow(()->new AssertionError("missing catalog card "+name));
    }
    private static Process child(String mode,Path subject,Path ready,boolean bundled) throws Exception {
        String java=bundled?game.resolve("runtime/bin/java.exe").toString():"C:/Program Files/Java/jdk-21.0.10/bin/java.exe";
        String helpers=Path.of(EditorVerification.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        Process p=new ProcessBuilder(java,"-Djava.awt.headless=true","-cp",helpers,HelperProcess.class.getName(),mode,subject.toString(),ready.toString()).redirectErrorStream(true).redirectOutput(out.resolve("child-"+ready.getFileName()+".log").toFile()).start();
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);
        while(!Files.exists(ready)&&p.isAlive()&&System.nanoTime()<deadline) Thread.sleep(25);
        if(!Files.exists(ready)) {p.destroyForcibly();throw new AssertionError("child not ready: "+mode);}
        return p;
    }
    private static void stop(Process p) throws Exception { p.destroy();if(!p.waitFor(5,TimeUnit.SECONDS)){p.destroyForcibly();check(p.waitFor(5,TimeUnit.SECONDS),"child stopped");} }
    public static void main(String[] args) throws Exception {
        if(args[0].equals("lock")) {
            try(var channel=FileChannel.open(Path.of(args[1]),StandardOpenOption.CREATE,StandardOpenOption.WRITE);var lock=channel.lock()) {Files.writeString(Path.of(args[2]),"ready");System.in.read();}return;
        }
        if(args[0].equals("hold")){Files.writeString(Path.of(args[2]),"ready");System.in.read();return;}
        try {
            out=Path.of(args[0]).toRealPath();game=Path.of(args[1]).toRealPath();original=out.resolve("fixtures/original.sav");guard=Files.createDirectories(out.resolve("empty-game-guard"));
            String images=Files.createDirectories(out.resolve("empty-images")).toString()+File.separator;
            forge.ImageKeys.initializeDirs(images,Map.of(),images,images,images,images,images,images,images);
            check(System.getProperty("os.arch").equals("amd64"),"bundled runtime x64");check(Runtime.version().feature()==21,"bundled Java21");
            SaveEditor.requireGameClosed(game); // Current test process uses bundled runtime and must be excluded.
            test("catalog real card database and Chinese/English search",()->{
                catalog=new CardCatalog(game);check(catalog.size()>20000,"catalog contains actual cards");
                var lotus=exact("Black Lotus");check(!lotus.chinese().equals(lotus.english()),"Chinese translation loaded");
                check(catalog.search("黑莲花",200).stream().anyMatch(c->c.request().equals(lotus.request())),"Chinese name finds same printing");
                check(catalog.search("  bLaCk LoTuS  ",200).stream().anyMatch(c->c.request().equals(lotus.request())),"trimmed case insensitive English");
                check(catalog.search("",3).size()==3,"result limit");check(catalog.search("NO_SUCH_CARD_926011",200).isEmpty(),"unknown search empty");
                for(var c:catalog.search("",Integer.MAX_VALUE)) {
                    PaperCard resolved=StaticData.instance().getCommonCards().getCard(c.request());
                    check(resolved!=null&&CardDb.CardRequest.compose(resolved).equals(c.request()),"request and printing resolve: "+c.request());
                }
                System.out.println("CATALOG size="+catalog.size()+" lotus="+lotus.request());
            });
            var lotus=exact("Black Lotus");var delver=exact("Delver of Secrets");var split=exact("Fire // Ice");
            test("real save open and defensively copied card lines",()->{try(var doc=SaveEditor.open(original)){check(doc.header.preview.getWidth()>0,"PNG preview");check(doc.main.size()>1&&doc.player.size()>2,"real save maps");String[] lines=doc.cardLines();if(lines.length>0){String first=lines[0];lines[0]="mutated";check(doc.cardLines()[0].equals(first),"cardLines clone");}System.out.println("SAVE fields main="+doc.main.size()+" player="+doc.player.size()+" cards="+doc.cardRecords());}});
            test("gold+normal/double-faced/split cards, repeated selection, real CardPool",()->{
                Path p=copy("combined");byte[] before=Files.readAllBytes(p);
                var adds=List.of(new SaveEditor.Addition(lotus.request(),2),new SaveEditor.Addition(lotus.request(),3),new SaveEditor.Addition(delver.request(),1),new SaveEditor.Addition(split.request(),2));
                try(var doc=SaveEditor.open(p)) {
                    int count=CardPool.fromCardList(Arrays.asList(doc.cards)).countAll();
                    Path backup=SaveEditor.apply(doc,123456,adds,catalog,game);check(Arrays.equals(before,Files.readAllBytes(backup)),"backup exact original compressed bytes");
                    try(var saved=SaveEditor.open(p)) {
                        check(saved.gold==123456&&saved.cards.length==doc.cards.length+4,"new gold and appended records");
                        check(Arrays.equals(doc.cards,Arrays.copyOf(saved.cards,doc.cards.length)),"old cards untouched and not merged");
                        check(CardPool.fromCardList(Arrays.asList(saved.cards)).countAll()==count+8,"real game card pool sees added count");
                        unchangedExcept(doc,saved,true,true);
                    }
                }
            });
            test("only gold boundaries, multiple backups unique",()->{
                Path p=copy("gold-only");Set<Path> backups=new HashSet<>();
                for(int target:new int[]{0,SaveEditor.MAX_GOLD,42}) {
                    byte[] before=Files.readAllBytes(p);
                    try(var doc=SaveEditor.open(p)) {Path backup=SaveEditor.apply(doc,target,List.of(),catalog,game);check(backups.add(backup),"unique backup");check(Arrays.equals(before,Files.readAllBytes(backup)),"backup bytes");try(var saved=SaveEditor.open(p)){check(saved.gold==target,"gold boundary saved");unchangedExcept(doc,saved,true,false);}}
                }
                check(backups.size()==3&&backups.stream().allMatch(Files::isRegularFile),"all backups retained");
            });
            test("only cards boundaries and 1000 request entries",()->{
                Path p=copy("cards-only");var adds=new ArrayList<SaveEditor.Addition>();adds.add(new SaveEditor.Addition(lotus.request(),10000));for(int i=1;i<1000;i++)adds.add(new SaveEditor.Addition(delver.request(),1));
                try(var doc=SaveEditor.open(p)){SaveEditor.apply(doc,null,adds,catalog,game);try(var saved=SaveEditor.open(p)){check(saved.gold==doc.gold,"gold preserved");check(saved.cards.length==doc.cards.length+1000,"1000 requests append");unchangedExcept(doc,saved,false,true);}}
            });
            test("invalid gold, amount, unknown request, 1001 items, no-op",()->{
                Path p=copy("invalid");try(var doc=SaveEditor.open(p)) {
                    for(int value:new int[]{-1,SaveEditor.MAX_GOLD+1,Integer.MIN_VALUE,Integer.MAX_VALUE})reject(doc,value,List.of(),game);
                    for(int value:new int[]{0,-1,10001,Integer.MAX_VALUE})reject(doc,null,List.of(new SaveEditor.Addition(lotus.request(),value)),game);
                    reject(doc,null,List.of(new SaveEditor.Addition("NO_SUCH_CARD|ZZZ|1",1)),game);
                    reject(doc,null,Collections.nCopies(1001,new SaveEditor.Addition(lotus.request(),1)),game);
                    reject(doc,null,List.of(),game);reject(doc,null,Arrays.asList((SaveEditor.Addition)null),game);
                }
            });
            test("total int overflow and malformed numeric cards refused",()->{
                try(var doc=SaveEditor.open(original)) {
                    Path p=out.resolve("fixtures/overflow.sav");writeVariant(p,doc,new String[]{Integer.MAX_VALUE+" "+lotus.request()});
                    try(var huge=SaveEditor.open(p)){reject(huge,null,List.of(new SaveEditor.Addition(lotus.request(),1)),game);}
                    p=out.resolve("fixtures/malformed-count.sav");writeVariant(p,doc,new String[]{"99999999999999999999 "+lotus.request()});
                    try(var bad=SaveEditor.open(p)){reject(bad,1,List.of(),game);}
                }
            });
            test("stale snapshot rejected without losing latest save",()->{
                Path p=copy("stale");try(var stale=SaveEditor.open(p)){try(var current=SaveEditor.open(p)){SaveEditor.apply(current,555,List.of(),catalog,game);}reject(stale,666,List.of(),game);try(var latest=SaveEditor.open(p)){check(latest.gold==555,"latest save retained");}}
            });
            test("same-process side lock",()->{
                Path p=copy("same-lock");try(var doc=SaveEditor.open(p);var ch=FileChannel.open(p.resolveSibling("."+p.getFileName()+".editor.lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE);var lock=ch.lock()){reject(doc,10,List.of(),guard);}
            });
            test("cross-process side lock and retry after release",()->{
                Path p=copy("cross-lock");Process child=child("lock",p.resolveSibling("."+p.getFileName()+".editor.lock"),out.resolve("lock-ready"),false);
                try{try(var doc=SaveEditor.open(p)){reject(doc,10,List.of(),guard);}}finally{stop(child);}
                try(var doc=SaveEditor.open(p)){SaveEditor.apply(doc,10,List.of(),catalog,guard);}
            });
            test("bundled-runtime other process blocks save; self does not",()->{
                Path p=copy("runtime-guard");Process child=child("hold",out,out.resolve("runtime-ready"),true);
                try{try(var doc=SaveEditor.open(p)){reject(doc,10,List.of(),game);}}finally{stop(child);}
                SaveEditor.requireGameClosed(game);
            });
            test("unknown type and truncated files rejected unchanged",()->{
                byte[] bytes=Files.readAllBytes(original);
                for(int length:new int[]{0,5,bytes.length/2,bytes.length-1}) {
                    Path p=out.resolve("fixtures/truncated-"+length+".sav");Files.write(p,Arrays.copyOf(bytes,length));boolean refused=false;
                    try(var doc=SaveEditor.open(p)){}catch(IOException expected){refused=true;}
                    check(refused,"truncation rejected at "+length);check(Arrays.equals(Arrays.copyOf(bytes,length),Files.readAllBytes(p)),"truncation not modified");
                }
                Path p=out.resolve("fixtures/wrong-type.sav");try(var stream=new ObjectOutputStream(new DeflaterOutputStream(Files.newOutputStream(p)))){stream.writeObject(new ArrayList<>());}
                byte[] before=Files.readAllBytes(p);boolean refused=false;try(var doc=SaveEditor.open(p)){}catch(IOException expected){refused=true;}check(refused&&Arrays.equals(before,Files.readAllBytes(p)),"unknown serialized type blocked");
            });
            test("current modifier fields and unknown future bytes survive edits",()->{
                Path p=out.resolve("fixtures/current-fields.sav");
                try(var old=SaveEditor.open(original)) {
                    SaveFileData player=new SaveFileData();player.putAll(old.player);
                    player.storeObject("modifierNames",new String[]{"Rarity limit","Permadeath"});
                    player.storeObject("modifierValues",new String[]{"Common","5"});
                    player.put("future-player-field",new byte[]{0,1,-1,42,17});
                    SaveFileData main=new SaveFileData();main.putAll(old.main);
                    main.put("player",SaveEditor.serialize(player));main.put("future-world-field",new byte[]{6,0,-128,99});
                    try(var stream=new ObjectOutputStream(new DeflaterOutputStream(Files.newOutputStream(p)))){stream.writeObject(old.header);stream.writeObject(main);}
                }
                try(var current=SaveEditor.open(p)) {
                    SaveEditor.apply(current,54321,List.of(new SaveEditor.Addition(lotus.request(),2)),catalog,game);
                    try(var saved=SaveEditor.open(p)) {
                        unchangedExcept(current,saved,true,true);
                        check(Arrays.equals((String[])saved.player.readObject("modifierNames"),new String[]{"Rarity limit","Permadeath"}),"canonical modifier names retained");
                        check(Arrays.equals((String[])saved.player.readObject("modifierValues"),new String[]{"Common","5"}),"canonical modifier values retained");
                        check(saved.gold==54321&&saved.cards.length==current.cards.length+1,"current-version serialized save reopens");
                    }
                }
            });
            noTemp();System.out.println("RESULT passed="+passed+" failed=0");System.exit(0);
        } catch(Throwable failure) {failure.printStackTrace();System.out.println("RESULT passed="+passed+" failed=1");System.exit(1);}
    }
}
