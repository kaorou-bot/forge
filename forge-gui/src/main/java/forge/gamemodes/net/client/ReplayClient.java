package forge.gamemodes.net.client;

import forge.gamemodes.net.ProtocolMethod;
import forge.gamemodes.net.event.GuiGameEvent;
import forge.gamemodes.net.event.IdentifiableNetEvent;
import forge.gamemodes.net.event.NetEvent;
import forge.gui.interfaces.IGuiGame;
import io.netty.channel.Channel;
import io.netty.channel.embedded.EmbeddedChannel;

/**
 * The "server connection" of a replay. The real client handler talks to it as it would to a network client, but
 * nothing leaves: what the viewer presses is either a playback control, which {@link ReplayPlayer} acts on, or
 * something that has no meaning in a recording and is dropped.
 */
final class ReplayClient extends FGameClient {
    private final ReplayPlayer player;
    private final EmbeddedChannel playbackChannel;

    ReplayClient(final String title, final IGuiGame gui, final ReplayPlayer player0,
                 final EmbeddedChannel playbackChannel0) {
        super(title, gui, "replay", 0);
        player = player0;
        playbackChannel = playbackChannel0;
    }

    @Override
    boolean isActiveChannel(final Channel candidate) {
        // A replay never connects to a server. Accept only this recording's own, still-open channel.
        return candidate == playbackChannel && playbackChannel.isActive();
    }

    @Override
    public void send(final NetEvent event) {
        if (event instanceof GuiGameEvent action) {
            final ProtocolMethod method = action.getMethod();
            if (method == ProtocolMethod.selectButtonOk || method == ProtocolMethod.selectButtonCancel
                    || method == ProtocolMethod.concede || method == ProtocolMethod.nextGameDecision) {
                player.onControl(method);
            }
        }
    }

    /** Nothing in a recording waits for an answer, so no one is asked. */
    @Override
    public Object sendAndWait(final IdentifiableNetEvent event) {
        send(event);
        return null;
    }

    @Override
    public void close() {
        beginShutdown();
    }
}
