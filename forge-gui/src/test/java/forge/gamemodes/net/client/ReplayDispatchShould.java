package forge.gamemodes.net.client;

import forge.game.player.PlayerView;
import forge.gamemodes.net.ProtocolMethod;
import forge.gamemodes.net.event.GuiGameEvent;
import forge.gui.GuiBase;
import forge.gui.interfaces.IGuiBase;
import forge.gui.interfaces.IGuiGame;
import forge.trackable.TrackableCollection;
import io.netty.channel.embedded.EmbeddedChannel;
import org.testng.annotations.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

public class ReplayDispatchShould {
    @Test
    public void openTheBoardOnlyOnItsOwnLiveChannel() {
        IGuiBase previous = GuiBase.getInterface();
        IGuiBase platform = mock(IGuiBase.class);
        doAnswer(call -> { call.<Runnable>getArgument(0).run(); return null; })
                .when(platform).invokeInEdtLater(any());
        IGuiGame gui = mock(IGuiGame.class);
        EmbeddedChannel owned = new EmbeddedChannel();
        EmbeddedChannel other = new EmbeddedChannel();
        ReplayClient client = new ReplayClient("test", gui, null, owned);
        try {
            GuiBase.setInterface(platform);
            owned.pipeline().addLast(new GameClientHandler(client));
            other.pipeline().addLast(new GameClientHandler(client));
            TrackableCollection<PlayerView> players = new TrackableCollection<>();
            other.writeInbound(new GuiGameEvent(ProtocolMethod.openView, players));
            verifyNoInteractions(gui);
            owned.writeInbound(new GuiGameEvent(ProtocolMethod.openView, players));
            verify(gui).openView(players);
            owned.close();
            assertThat(client.isActiveChannel(owned)).isFalse();
        } finally {
            owned.finishAndReleaseAll();
            other.finishAndReleaseAll();
            GuiBase.setInterface(previous);
        }
    }
}
