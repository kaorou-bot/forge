package forge.adventure.util;

import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Dialog;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Value;
import com.github.tommyettinger.textra.TypingLabel;

/** Keeps map dialogue and its choices accessible inside the HUD's virtual viewport. */
public class MapStageDialog extends Dialog {
    private static final float MARGIN = 8f;
    private final ScrollPane textScroll;
    private final ScrollPane choiceScroll;
    private float viewportWidth;
    private float viewportHeight;
    private Actor lastFocus;

    /** Use the outer scroll area, keeping portraits and choices within the same viewport budget. */
    public void addText(TypingLabel label, float width, float reserved) {
        label.setWrap(true);
        getContentTable().add(label).width(boundedWidth(this, width, reserved));
    }

    /** Allow up/down to reach the choices once the text's scroll boundary is reached. */
    public boolean scrollText(boolean down) {
        textScroll.validate();
        float previous = textScroll.getScrollY();
        float next = Math.max(0, Math.min(textScroll.getMaxY(),
                previous + (down ? 0.5f : -0.5f) * textScroll.getScrollHeight()));
        if (Math.abs(next - previous) < 0.01f) return false;
        textScroll.setScrollY(next);
        textScroll.updateVisualScroll();
        return true;
    }

    /** Width budget for one wrapped cell, with space reserved for a neighbouring portrait. */
    public static Value boundedWidth(Dialog dialog, float preferred, float reserved) {
        return new Value() {
            @Override
            public float get(Actor context) {
                if (!(dialog instanceof MapStageDialog) || dialog.getStage() == null) return preferred;
                MapStageDialog mapDialog = (MapStageDialog) dialog;
                float scrollbar = mapDialog.textScroll.getStyle().vScrollKnob.getMinWidth();
                // Include the tables' default cell spacing as well as window padding.
                float available = dialog.getStage().getWidth() - 2 * MARGIN
                        - dialog.getPadLeft() - dialog.getPadRight() - scrollbar - 12f - reserved;
                return Math.max(1, Math.min(preferred, available));
            }
        };
    }

    public MapStageDialog(Skin skin) {
        super("", skin);
        setMovable(false);
        // Retain the original tables: callers populate them and use their children
        // for typing-skip listeners and keyboard/controller choice navigation.
        getContentTable().remove();
        getButtonTable().remove();
        clearChildren();
        addActor(getTitleTable());
        final ScrollPane.ScrollPaneStyle scrollStyle = new ScrollPane.ScrollPaneStyle();
        scrollStyle.vScrollKnob = skin.getDrawable("scroll2");
        scrollStyle.hScrollKnob = skin.getDrawable("scroll2");
        textScroll = new ScrollPane(getContentTable(), scrollStyle);
        choiceScroll = new ScrollPane(getButtonTable(), scrollStyle);
        configure(textScroll);
        configure(choiceScroll);
        add(textScroll).grow().minSize(0);
        row();
        add(choiceScroll).growX().minWidth(0).height(new Value() {
            @Override
            public float get(Actor context) {
                // A normal Continue/OK row remains fixed; unusually many choices
                // get their own scroll area instead of pushing the text offscreen.
                float available = heightLimit() - getPadTop() - getPadBottom();
                return Math.min(choiceScroll.getPrefHeight(), Math.max(0, available * 0.4f));
            }
        });
    }

    private static void configure(ScrollPane pane) {
        pane.setFadeScrollBars(false);
        pane.setOverscroll(false, false);
        pane.setSmoothScrolling(false);
        pane.addListener(new InputListener() {
            private void focus() {
                if (pane.getStage() != null) pane.getStage().setScrollFocus(pane);
            }

            @Override
            public void enter(InputEvent event, float x, float y, int pointer, Actor fromActor) {
                if (pointer == -1) focus();
            }

            @Override
            public boolean mouseMoved(InputEvent event, float x, float y) {
                focus();
                return false;
            }
        });
    }

    private float heightLimit() {
        return getStage() == null ? Float.MAX_VALUE : Math.max(1, getStage().getHeight() - 2 * MARGIN);
    }

    @Override
    public float getPrefHeight() {
        return Math.min(super.getPrefHeight(), heightLimit());
    }

    @Override
    public float getPrefWidth() {
        float preferred = super.getPrefWidth();
        return getStage() == null ? preferred : Math.min(preferred, Math.max(1, getStage().getWidth() - 2 * MARGIN));
    }

    @Override
    public Dialog show(Stage stage, Action action) {
        invalidateHierarchy();
        super.show(stage, action);
        textScroll.setScrollX(0);
        textScroll.setScrollY(0);
        choiceScroll.setScrollX(0);
        choiceScroll.setScrollY(0);
        textScroll.updateVisualScroll();
        choiceScroll.updateVisualScroll();
        stage.setScrollFocus(textScroll);
        lastFocus = null;
        viewportWidth = stage.getWidth();
        viewportHeight = stage.getHeight();
        return this;
    }

    @Override
    public void act(float delta) {
        Stage stage = getStage();
        if (stage == null) {
            super.act(delta);
            return;
        }
        if (viewportWidth != stage.getWidth() || viewportHeight != stage.getHeight()) {
            viewportWidth = stage.getWidth();
            viewportHeight = stage.getHeight();
            invalidateHierarchy();
            pack();
            setPosition((viewportWidth - getWidth()) / 2, (viewportHeight - getHeight()) / 2);
        }
        Actor focus = stage.getKeyboardFocus();
        if (focus != lastFocus) {
            lastFocus = focus;
            if (focus != null && focus.getParent() == getButtonTable()) {
                choiceScroll.validate();
                float top = getButtonTable().getHeight() - focus.getY() - focus.getHeight();
                float bottom = top + focus.getHeight();
                float visibleHeight = choiceScroll.getScrollHeight();
                // Use top-based scroll coordinates explicitly. This also keeps
                // the beginning of an exceptionally tall choice readable.
                if (top < choiceScroll.getScrollY() || focus.getHeight() > visibleHeight) {
                    choiceScroll.setScrollY(top);
                } else if (bottom > choiceScroll.getScrollY() + visibleHeight) {
                    choiceScroll.setScrollY(bottom - visibleHeight);
                }
                choiceScroll.fling(0, 0, 0);
                choiceScroll.updateVisualScroll();
            }
        }
        // Let ScrollPane update its widget position after the focus scroll above,
        // so the newly selected choice is visible in this same frame.
        super.act(delta);
    }
}
