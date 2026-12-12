package forge.assets;

import com.badlogic.gdx.graphics.g2d.BitmapFont.BitmapFontData;
import com.badlogic.gdx.graphics.g2d.BitmapFont.Glyph;
import org.testng.Assert;
import org.testng.annotations.Test;

/** The arithmetic behind the bold and italic styles of FSkinFont, which needs no GL context. */
public class FSkinFontStyleTest {
    private static final float EPS = 0.0001f;

    @Test
    public void flagsMatchStyle() {
        Assert.assertFalse(FSkinFontStyle.REGULAR.isBold());
        Assert.assertFalse(FSkinFontStyle.REGULAR.isItalic());
        Assert.assertTrue(FSkinFontStyle.BOLD.isBold());
        Assert.assertFalse(FSkinFontStyle.BOLD.isItalic());
        Assert.assertFalse(FSkinFontStyle.ITALIC.isBold());
        Assert.assertTrue(FSkinFontStyle.ITALIC.isItalic());
        Assert.assertTrue(FSkinFontStyle.BOLD_ITALIC.isBold());
        Assert.assertTrue(FSkinFontStyle.BOLD_ITALIC.isItalic());
    }

    @Test
    public void ofCombinesFlags() {
        Assert.assertSame(FSkinFontStyle.of(false, false), FSkinFontStyle.REGULAR);
        Assert.assertSame(FSkinFontStyle.of(true, false), FSkinFontStyle.BOLD);
        Assert.assertSame(FSkinFontStyle.of(false, true), FSkinFontStyle.ITALIC);
        Assert.assertSame(FSkinFontStyle.of(true, true), FSkinFontStyle.BOLD_ITALIC);
    }

    @Test
    public void boldOffsetGrowsWithSizeButNeverVanishes() {
        Assert.assertEquals(FSkinFontStyle.boldOffset(8), 0.6f, EPS);
        Assert.assertEquals(FSkinFontStyle.boldOffset(40), 1.4f, EPS);
        Assert.assertTrue(FSkinFontStyle.boldOffset(60) > FSkinFontStyle.boldOffset(30));
    }

    @Test
    public void regularHasNoExtraWidth() {
        Assert.assertEquals(FSkinFontStyle.REGULAR.extraWidth(20, 7, 3), 0f, EPS);
    }

    @Test
    public void extraWidthAddsBoldAndItalic() {
        final float bold = FSkinFontStyle.boldOffset(20);
        final float italic = FSkinFontStyle.ITALIC_SKEW * (7 + 3);
        Assert.assertEquals(FSkinFontStyle.ITALIC.leftOverhang(3), 0.6f, EPS);
        Assert.assertEquals(FSkinFontStyle.ITALIC.rightOverhang(7), 1.4f, EPS);
        Assert.assertEquals(FSkinFontStyle.BOLD.extraWidth(20, 7, 3), bold, EPS);
        Assert.assertEquals(FSkinFontStyle.ITALIC.extraWidth(20, 7, 3), italic, EPS);
        Assert.assertEquals(FSkinFontStyle.BOLD_ITALIC.extraWidth(20, 7, 3), bold + italic, EPS);
    }

    @Test
    public void inkRangeUsesScaledGlyphQuadsAcrossTheBaseline() {
        final BitmapFontData data = new BitmapFontData();
        data.ascent = 2;
        data.capHeight = 8;
        data.scaleY = 1.5f;
        final Glyph ascender = new Glyph();
        ascender.width = 3;
        ascender.height = 8;
        ascender.yoffset = -2;
        data.setGlyph('A', ascender);
        final Glyph descender = new Glyph();
        descender.width = 3;
        descender.height = 6;
        descender.yoffset = 4;
        data.setGlyph('g', descender);

        final float[] range = {0, 0};
        FSkinFontStyle.accumulateInk(data, true, "Ag", 0, 2, range);
        Assert.assertEquals(range[0], 9f, EPS);
        Assert.assertEquals(range[1], 9f, EPS);
    }

    @Test
    public void glyphsWithoutInkLeaveTheRangeUnchanged() {
        final BitmapFontData data = new BitmapFontData();
        final float[] range = {0, 0};
        FSkinFontStyle.accumulateInk(data, true, " ", 0, 1, range);
        Assert.assertEquals(range, new float[] {0, 0});
    }

    @Test
    public void shearLeansTopRightAroundCenterWhenYPointsDown() {
        //a corner above the center (smaller y) moves right, below it moves left, on the center stays
        final float[] v = new float[15];
        v[0] = 5; v[1] = 0;  //top
        v[5] = 5; v[6] = 10; //center
        v[10] = 5; v[11] = 20; //bottom
        FSkinFontStyle.shearVertices(v, 0, 15, 10, FSkinFontStyle.ITALIC_SKEW);
        Assert.assertEquals(v[0], 5 + 2f, EPS);
        Assert.assertEquals(v[5], 5f, EPS);
        Assert.assertEquals(v[10], 5 - 2f, EPS);
        //y, color and texture coordinates are not touched
        Assert.assertEquals(v[1], 0f, EPS);
        Assert.assertEquals(v[11], 20f, EPS);
    }

    @Test
    public void shearWithNegativeSkewLeansTopRightWhenYPointsUp() {
        final float[] v = new float[10];
        v[0] = 5; v[1] = 20; //top when y points up
        v[5] = 5; v[6] = 0;  //bottom
        FSkinFontStyle.shearVertices(v, 0, 10, 10, -FSkinFontStyle.ITALIC_SKEW);
        Assert.assertEquals(v[0], 5 + 2f, EPS);
        Assert.assertEquals(v[5], 5 - 2f, EPS);
    }

    @Test
    public void shearOnlyTouchesTheGivenSlice() {
        final float[] v = new float[15];
        v[0] = 5; v[1] = 0;
        v[5] = 5; v[6] = 0;
        v[10] = 5; v[11] = 0;
        FSkinFontStyle.shearVertices(v, 5, 5, 10, FSkinFontStyle.ITALIC_SKEW);
        Assert.assertEquals(v[0], 5f, EPS);
        Assert.assertEquals(v[5], 7f, EPS);
        Assert.assertEquals(v[10], 5f, EPS);
    }
}
