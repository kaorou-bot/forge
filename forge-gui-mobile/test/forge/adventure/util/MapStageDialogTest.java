package forge.adventure.util;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Dialog;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.Scaling;
import com.badlogic.gdx.utils.viewport.ScalingViewport;
import com.github.tommyettinger.textra.Font;
import com.github.tommyettinger.textra.TextraButton;
import forge.adventure.data.DialogData;
import org.mockito.MockedConstruction;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

import javax.imageio.ImageIO;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.Mockito.*;
import static org.testng.Assert.*;

/** Real Scene2d stage, skin geometry, CJK font and typing labels; only GPU/platform boundaries are mocked. */
public class MapStageDialogTest {
    private static final String LONG = "村庄守卫告诉你穿过古老森林寻找失落的宝藏并帮助村民完成挑战。".repeat(24);

    private static Path root() {
        Path path = Path.of("").toAbsolutePath();
        while (path != null && !Files.isDirectory(path.resolve("forge-gui/res"))) path = path.getParent();
        if (path == null) throw new IllegalStateException("Missing resource root");
        return path;
    }

    private static final class Fixture implements AutoCloseable {
        final com.badlogic.gdx.Graphics oldGraphics = Gdx.graphics;
        final com.badlogic.gdx.Application oldApp = Gdx.app;
        final com.badlogic.gdx.Files oldFiles = Gdx.files;
        final com.badlogic.gdx.Input oldInput = Gdx.input;
        final GL20 oldGl = Gdx.gl;
        final GL20 oldGl20 = Gdx.gl20;
        final Skin skin;
        final Font font;
        final Stage stage;
        final MockedConstruction<Texture> textures;

        Fixture(float width, float height) throws Exception {
            GdxNativesLoader.load();
            Gdx.graphics = mock(com.badlogic.gdx.Graphics.class);
            Gdx.app = mock(com.badlogic.gdx.Application.class);
            Gdx.files = mock(com.badlogic.gdx.Files.class);
            Gdx.input = mock(com.badlogic.gdx.Input.class);
            Gdx.gl = Gdx.gl20 = mock(GL20.class);
            when(Gdx.graphics.getWidth()).thenReturn((int) width);
            when(Gdx.graphics.getHeight()).thenReturn((int) height);
            when(Gdx.graphics.getBackBufferWidth()).thenReturn((int) width);
            when(Gdx.graphics.getBackBufferHeight()).thenReturn((int) height);
            when(Gdx.files.getFileHandle(anyString(), any())).thenAnswer(c -> new FileHandle((String) c.getArgument(0)));
            when(Gdx.files.internal(anyString())).thenAnswer(c -> new FileHandle((String) c.getArgument(0)));
            textures = mockConstruction(Texture.class, (texture, context) -> {
                FileHandle file = (FileHandle) context.arguments().get(0);
                var image = ImageIO.read(file.file());
                assertNotNull(image, "Decode real texture " + file);
                when(texture.getWidth()).thenReturn(image.getWidth());
                when(texture.getHeight()).thenReturn(image.getHeight());
            });
            Path path = root().resolve("forge-gui/res/adventure/common/skin");
            TextureAtlas atlas = new TextureAtlas(new FileHandle(path.resolve("ui_skin.atlas").toFile()));
            skin = new AdventureSkinLoader("zh-CN").newSkin(atlas);
            skin.load(new FileHandle(path.resolve("ui_skin.json").toFile()));
            font = AdventureText.prepareFont(new Font(skin.getFont("default"), 0f, 2f, 0f, 1f));
            Batch batch = mock(Batch.class);
            when(batch.getColor()).thenReturn(new Color(Color.WHITE));
            when(batch.getPackedColor()).thenReturn(Color.WHITE.toFloatBits());
            when(batch.getProjectionMatrix()).thenReturn(new Matrix4());
            when(batch.getTransformMatrix()).thenReturn(new Matrix4());
            stage = new Stage(new ScalingViewport(Scaling.stretch, width, height), batch);
            stage.getViewport().update((int) width, (int) height, true);
        }

        void frame() {
            stage.act(0.016f);
            stage.draw();
        }

        @Override public void close() {
            stage.dispose();
            font.dispose();
            skin.dispose();
            textures.close();
            Gdx.graphics = oldGraphics;
            Gdx.app = oldApp;
            Gdx.files = oldFiles;
            Gdx.input = oldInput;
            Gdx.gl = oldGl;
            Gdx.gl20 = oldGl20;
        }
    }

    private static final class Content {
        AdventureTypingLabel body;
        AdventureTypingLabel title;
        Image avatar;
        final List<TextraButton> buttons = new ArrayList<>();
        final AtomicInteger selections = new AtomicInteger();
    }

    private static Content populate(Dialog dialog, Fixture f, String text, int choices, boolean avatar, boolean complete) {
        dialog.getContentTable().clear();
        dialog.getButtonTable().clear();
        dialog.getTitleTable().clear();
        dialog.clearListeners(); // Matches MapDialog.loadDialog's existing integration contract.
        Content c = new Content();
        c.title = new AdventureTypingLabel("村庄守卫", f.font, Color.WHITE);
        c.title.skipToTheEnd();
        dialog.getTitleTable().add(c.title).left().expand();
        if (avatar) {
            c.avatar = new Image(f.skin.getDrawable("scroll2"));
            dialog.getContentTable().add(c.avatar).width(30).height(30).top();
        }
        c.body = new AdventureTypingLabel(text, f.font, Color.WHITE);
        c.body.setWrap(true);
        c.body.setWidth(avatar ? 220 : 250);
        if (dialog instanceof MapStageDialog bounded) {
            bounded.addText(c.body, avatar ? 220 : 250, avatar ? 30 : 0);
        } else {
            dialog.getContentTable().add(c.body).width(MapStageDialog.boundedWidth(dialog, avatar ? 220 : 250, avatar ? 30 : 0));
        }
        if (complete) c.body.skipToTheEnd();
        c.body.act(0.001f);
        for (int i = 0; i < choices; i++) {
            String name = choices == 1 ? "继续" : "选择" + i + "：帮助村民寻找失落的宝藏并继续探索森林。".repeat(2);
            TextraButton button = new TextraButton(AdventureText.wrap(name), f.skin, f.font);
            button.getTextraLabel().setWrap(true);
            button.addListener(new ClickListener() {
                @Override public void clicked(InputEvent event, float x, float y) { c.selections.incrementAndGet(); }
            });
            dialog.getButtonTable().add(button).width(MapStageDialog.boundedWidth(dialog, 240, 0));
            dialog.getButtonTable().row();
            c.buttons.add(button);
        }
        return c;
    }

    private static ScrollPane pane(Dialog dialog, boolean choices) {
        return (ScrollPane) (choices ? dialog.getButtonTable() : dialog.getContentTable()).getParent();
    }

    private static void show(Dialog dialog, Fixture f) {
        dialog.show(f.stage, null);
        for (int i = 0; i < 4; i++) f.frame();
    }

    private static void insideStage(Dialog dialog, Stage stage) {
        assertTrue(dialog.getX() >= -0.01f && dialog.getY() >= -0.01f, "Dialog lower edge");
        assertTrue(dialog.getX() + dialog.getWidth() <= stage.getWidth() + 0.01f, "Dialog right edge");
        assertTrue(dialog.getY() + dialog.getHeight() <= stage.getHeight() + 0.01f, "Dialog top edge");
    }

    private static void visibleInPane(Actor actor, ScrollPane pane) {
        Vector2 p = actor.localToAscendantCoordinates(pane, new Vector2());
        assertTrue(p.y >= -0.1f, "Actor bottom clipped: " + p);
        assertTrue(p.y + actor.getHeight() <= pane.getScrollHeight() + 0.1f,
                "Actor top clipped: " + p + " actor=" + actor.getHeight() + " viewport=" + pane.getScrollHeight());
    }

    private static String tutorial(JsonValue value) {
        if (value.isString() && value.asString().startsWith("旅店会举办一些特殊活动。")) return value.asString();
        for (JsonValue child = value.child; child != null; child = child.next) {
            String found = tutorial(child);
            if (found != null) return found;
        }
        return null;
    }

    @Test public void keyboardPagingYieldsToChoicesAtTextBoundaries() throws Exception {
        try (Fixture f = new Fixture(480, 270)) {
            MapStageDialog dialog = new MapStageDialog(f.skin);
            populate(dialog, f, LONG, 3, true, true);
            show(dialog, f);
            ScrollPane body = pane(dialog, false);
            assertTrue(body.getMaxY() > 0, "Long text must actually overflow");
            assertFalse(dialog.scrollText(false), "Up at the top permits choice navigation");
            int pages = 0;
            while (dialog.scrollText(true)) {
                f.frame();
                assertTrue(++pages < 200, "Paging must reach the bottom");
            }
            assertTrue(pages > 0);
            assertEquals(body.getScrollY(), body.getMaxY(), 0.01f);
            assertFalse(dialog.scrollText(true), "Down at the bottom permits choice navigation");
            assertTrue(dialog.scrollText(false));
            insideStage(dialog, f.stage);
            assertTrue(body.getMaxX() < 0.1f, "Portrait and text must share the width budget");
        }
    }

    @Test public void actualTutorialResourceReproducesOversizeAndFitsNewDialog() throws Exception {
        String text = tutorial(new JsonReader().parse(Files.readString(root()
                .resolve("forge-gui/res/adventure/Shandalar/languages/quest-text-zh-CN.json"))));
        assertNotNull(text, "Actual reported town tutorial must remain in resources");
        try (Fixture f = new Fixture(480, 270)) {
            Dialog old = new Dialog("", f.skin);
            populate(old, f, text, 1, false, true);
            show(old, f);
            System.out.println("TUTORIAL oldActualHeight=" + old.getHeight() + " worldHeight=270 text=" + text);
            assertTrue(old.getHeight() > f.stage.getHeight(), "Actual tutorial reproduces the reported baseline");
            old.remove();
            MapStageDialog dialog = new MapStageDialog(f.skin);
            populate(dialog, f, text, 1, false, true);
            show(dialog, f);
            insideStage(dialog, f.stage);
            assertTrue(pane(dialog, false).getMaxY() > 0);
            assertEquals(pane(dialog, false).getMaxX(), 0f, 0.01f, "Actual tutorial must not need sideways scrolling");
        }
    }

    @DataProvider public Object[][] normalViewports() {
        return new Object[][] {{480f, 270f, false}, {480f, 270f, true}, {270f, 480f, false}, {270f, 480f, true}};
    }

    @Test(dataProvider = "normalViewports")
    public void longChineseFitsAndScrollsOnlyVertically(float width, float height, boolean avatar) throws Exception {
        try (Fixture f = new Fixture(width, height)) {
            Dialog old = new Dialog("", f.skin);
            populate(old, f, LONG, 1, avatar, true);
            show(old, f);
            float oldHeight = old.getHeight();
            assertTrue(oldHeight > height, "Old dialog must reproduce actual oversized bounds");
            old.remove();
            MapStageDialog fixed = new MapStageDialog(f.skin);
            Content c = populate(fixed, f, LONG, 1, avatar, true);
            show(fixed, f);
            ScrollPane text = pane(fixed, false);
            ScrollPane choices = pane(fixed, true);
            System.out.println("DIALOG world=" + width + "x" + height + " avatar=" + avatar + " oldHeight=" + oldHeight
                    + " actual=" + fixed.getWidth() + "x" + fixed.getHeight() + " textViewport=" + text.getScrollWidth()
                    + " maxX=" + text.getMaxX() + " maxY=" + text.getMaxY());
            insideStage(fixed, f.stage);
            assertEquals(text.getMaxX(), 0f, 0.01f, "Normal viewport must not crop text behind a horizontal scroll range");
            assertEquals(choices.getMaxX(), 0f, 0.01f, "Normal choices must remain fully visible horizontally");
            assertTrue(text.getMaxY() > 0, "Body must have a real vertical scroll range");
            visibleInPane(c.buttons.get(0), choices);
            assertEquals(choices.getMaxY(), 0f, 0.01f, "Single Continue row remains fixed");
            text.setScrollY(text.getMaxY());
            text.updateVisualScroll();
            f.frame();
            Vector2 bottom = c.body.localToAscendantCoordinates(text, new Vector2());
            assertTrue(bottom.y >= -0.1f && bottom.y < text.getScrollHeight(), "Last text line must be reachable at bottom");
            StringBuilder visible = new StringBuilder();
            for (int line = 0; line < c.body.getWorkingLayout().lines(); line++) {
                var glyphs = c.body.getWorkingLayout().getLine(line).glyphs;
                for (int i = 0; i < glyphs.size; i++) {
                    long glyph = glyphs.get(i);
                    if ((glyph >>> 33 & 127) != 0 && (char) glyph != '\u200B') visible.append((char) glyph);
                }
            }
            assertEquals(visible.toString(), LONG);
            assertSame(c.title.getParent(), fixed.getTitleTable());
            assertSame(fixed.getTitleTable().getParent(), fixed);
            if (avatar) assertSame(c.avatar.getParent(), fixed.getContentTable());
        }
    }

    @Test public void choicesScrollToKeyboardFocusAndNextPageResets() throws Exception {
        try (Fixture f = new Fixture(480, 270)) {
            MapStageDialog dialog = new MapStageDialog(f.skin);
            Content c = populate(dialog, f, LONG, 10, false, true);
            show(dialog, f);
            ScrollPane choices = pane(dialog, true);
            assertTrue(choices.getMaxY() > 0);
            TextraButton last = c.buttons.get(c.buttons.size() - 1);
            f.stage.setKeyboardFocus(last);
            f.frame();
            visibleInPane(last, choices);
            f.stage.setKeyboardFocus(c.buttons.get(0));
            f.frame();
            visibleInPane(c.buttons.get(0), choices);
            pane(dialog, false).setScrollY(pane(dialog, false).getMaxY());
            choices.setScrollY(choices.getMaxY());
            dialog.remove();
            Content next = populate(dialog, f, "新一页短文字", 1, true, true);
            show(dialog, f);
            assertEquals(pane(dialog, false).getScrollY(), 0f);
            assertEquals(choices.getScrollY(), 0f);
            insideStage(dialog, f.stage);
            visibleInPane(next.buttons.get(0), choices);
        }
    }

    @Test public void resizingAndNarrowFallbackKeepControlsReachable() throws Exception {
        try (Fixture f = new Fixture(480, 270)) {
            MapStageDialog dialog = new MapStageDialog(f.skin);
            Content c = populate(dialog, f, LONG, 1, true, true);
            show(dialog, f);
            for (float[] size : new float[][] {{270, 480}, {220, 320}, {480, 270}}) {
                f.stage.getViewport().setWorldSize(size[0], size[1]);
                f.stage.getViewport().update(480, 270, true);
                for (int i = 0; i < 4; i++) f.frame();
                insideStage(dialog, f.stage);
                visibleInPane(c.buttons.get(0), pane(dialog, true));
                if (size[0] >= 270) assertEquals(pane(dialog, false).getMaxX(), 0f, 0.01f);
            }
        }
    }

    @Test public void mouseWheelScrollsHoveredPaneWithoutSkippingOrSelecting() throws Exception {
        try (Fixture f = new Fixture(480, 270)) {
            when(Gdx.app.getType()).thenReturn(com.badlogic.gdx.Application.ApplicationType.Desktop);
            MapStageDialog dialog = new MapStageDialog(f.skin);
            Content c = populate(dialog, f, LONG, 10, false, false);
            MapDialog mapDialog = new MapDialog(new DialogData(), null, -1, null);
            Field field = MapDialog.class.getDeclaredField("skipClickListener");
            field.setAccessible(true);
            dialog.addListener((ClickListener) field.get(mapDialog));
            show(dialog, f);
            ScrollPane text = pane(dialog, false);
            ScrollPane choices = pane(dialog, true);
            for (ScrollPane target : new ScrollPane[] {text, choices, text}) {
                Vector2 point = target.localToStageCoordinates(new Vector2(target.getScrollWidth() / 2,
                        target.getScrollHeight() / 2));
                Vector2 screen = f.stage.stageToScreenCoordinates(new Vector2(point));
                f.stage.mouseMoved(Math.round(screen.x), Math.round(screen.y));
                f.frame();
                float before = target.getScrollY();
                float bodyBefore = text.getScrollY();
                ScrollPane other = target == text ? choices : text;
                float otherBefore = other.getScrollY();
                assertTrue(f.stage.scrolled(0, 1), "Real Stage wheel event must be consumed");
                f.frame();
                System.out.println("WHEEL target=" + (target == text ? "body" : "choices")
                        + " hit=" + f.stage.hit(point.x, point.y, true).getClass().getSimpleName()
                        + " targetY=" + before + "->" + target.getScrollY()
                        + " bodyY=" + bodyBefore + "->" + text.getScrollY());
                assertSame(f.stage.getScrollFocus(), target, "Hover must route wheel input to its pane");
                assertTrue(target.getScrollY() > before, "Wheel must move hovered pane downward");
                assertEquals(other.getScrollY(), otherBefore, 0.01f, "Wheel must not move the other pane");
                float afterDown = target.getScrollY();
                assertTrue(f.stage.scrolled(0, -1));
                f.frame();
                assertTrue(target.getScrollY() < afterDown, "Reverse wheel must move upward");
                assertEquals(other.getScrollY(), otherBefore, 0.01f, "Reverse wheel must not move the other pane");
                assertFalse(c.body.hasEnded(), "Wheel must not skip typing");
                assertEquals(c.selections.get(), 0, "Wheel must not select a choice");
            }
        }
    }

    private static void pointer(Fixture f, Vector2 point, boolean drag) {
        Vector2 screen = f.stage.stageToScreenCoordinates(new Vector2(point));
        f.stage.touchDown(Math.round(screen.x), Math.round(screen.y), 0, 0);
        if (drag) {
            screen.y -= 55;
            f.stage.touchDragged(Math.round(screen.x), Math.round(screen.y), 0);
        }
        f.stage.touchUp(Math.round(screen.x), Math.round(screen.y), 0, 0);
        f.frame();
    }

    @Test public void actualSkipListenerSurvivesScrollingAndDragDoesNotSelect() throws Exception {
        try (Fixture f = new Fixture(480, 270)) {
            MapStageDialog dialog = new MapStageDialog(f.skin);
            Content c = populate(dialog, f, LONG, 10, false, false);
            MapDialog mapDialog = new MapDialog(new DialogData(), null, -1, null);
            Field field = MapDialog.class.getDeclaredField("skipClickListener");
            field.setAccessible(true);
            dialog.addListener((ClickListener) field.get(mapDialog));
            show(dialog, f);
            ScrollPane text = pane(dialog, false);
            Vector2 bodyPoint = text.localToStageCoordinates(new Vector2(text.getScrollWidth() / 2, text.getScrollHeight() / 2));
            assertFalse(c.body.hasEnded());
            System.out.println("DRAG hit=" + f.stage.hit(bodyPoint.x, bodyPoint.y, true).getClass().getName()
                    + " range=" + text.getMaxY() + " before=" + text.getScrollY());
            pointer(f, bodyPoint, true);
            System.out.println("DRAG after=" + text.getScrollY() + " ended=" + c.body.hasEnded());
            assertFalse(c.body.hasEnded(), "Dragging must not be mistaken for typing skip");
            assertEquals(c.selections.get(), 0);
            pointer(f, bodyPoint, false);
            assertTrue(c.body.hasEnded(), "Real MapDialog skip listener must still see the original content table");
            ScrollPane choices = pane(dialog, true);
            Vector2 choicePoint = choices.localToStageCoordinates(new Vector2(choices.getScrollWidth() / 2, choices.getScrollHeight() / 2));
            pointer(f, choicePoint, true);
            assertEquals(c.selections.get(), 0, "Dragging choices must cancel their click focus");
            TextraButton last = c.buttons.get(c.buttons.size() - 1);
            f.stage.setKeyboardFocus(last);
            f.frame();
            visibleInPane(last, choices);
            pointer(f, last.localToStageCoordinates(new Vector2(last.getWidth() / 2, last.getHeight() / 2)), false);
            assertEquals(c.selections.get(), 1, "Visible option must be selectable once");
        }
    }
}
