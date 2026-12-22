package forge.screens.online;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.Align;

import forge.Forge;
import forge.assets.FSkinColor;
import forge.assets.FSkinFont;
import forge.deck.Deck;
import forge.deck.DeckProxy;
import forge.deck.FDeckEditor;
import forge.gamemodes.limited.BoosterDraft;
import forge.gamemodes.limited.LimitedPoolType;
import forge.gamemodes.match.GameLobby;
import forge.gamemodes.match.LobbySlot;
import forge.gamemodes.net.ChatMessage;
import forge.gamemodes.net.EventFormat;
import forge.gamemodes.net.IOnlineChatInterface;
import forge.gamemodes.net.IOnlineLobby;
import forge.gamemodes.net.NetConnectUtil;
import forge.gamemodes.net.NetworkConnectionSettings;
import forge.localinstance.properties.ForgeNetPreferences.FNetPref;
import forge.gamemodes.net.EventParticipant;
import forge.gamemodes.net.NetworkEvent;
import forge.gamemodes.net.NetworkEventView;
import forge.gamemodes.net.OfflineLobby;
import forge.gamemodes.net.client.FGameClient;
import forge.gamemodes.net.event.DraftPickEvent;
import forge.gamemodes.net.server.FServerManager;
import forge.gamemodes.net.server.ServerGameLobby;
import forge.gui.FThreads;
import forge.gui.interfaces.IDraftEventHandler;
import forge.gui.interfaces.ILobbyView;
import forge.gui.util.SGuiChoose;
import forge.gui.util.SOptionPane;
import forge.item.PaperCard;
import forge.localinstance.properties.ForgeConstants;
import forge.model.FModel;
import forge.screens.constructed.LobbyScreen;
import forge.screens.limited.NetworkDraftingProcessScreen;
import forge.screens.match.MatchController;
import forge.screens.online.OnlineMenu.OnlineScreen;
import forge.toolbox.FButton;
import forge.toolbox.FCheckBox;
import forge.toolbox.FComboBox;
import forge.toolbox.FLabel;
import forge.toolbox.FOptionPane;
import forge.toolbox.FTextField;
import forge.toolbox.FOverlay;
import forge.util.Utils;
import forge.util.StreamUtil;
import forge.relay.RelayProtocol;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class OnlineLobbyScreen extends LobbyScreen implements IOnlineLobby, IDraftEventHandler {

    private final FLabel lblTitle;
    private final FLabel lblWarning;
    private final FLabel lblGuideText;
    private final FLabel lblGuideLink;
    private final FButton btnHost;
    private final FButton btnJoin;
    private final FComboBox<NetworkConnectionSettings.Mode> cmbConnection = new FComboBox<>();
    private final FButton btnRelayAddress;
    private final FComboBox<String> cmbMode = new FComboBox<>();
    private final FButton btnSetUpEvent;
    private final FButton btnStartEvent;
    private final FButton btnStartMatch;
    private final FButton btnDismissEvent;
    private final FLabel lblEventPanel;
    private final FCheckBox cbDeckConformance;

    private boolean isHost;
    private boolean activeConformance = true;
    // "Constructed" or "Limited" — matches the localised string
    private String currentMode;
    private String activeEventId; // non-null after receiveEventPool; used for deck filter
    private NetworkEvent currentEvent;
    private NetworkEventView lastEventView;
    private boolean eventDrafted; // true after receiveEventPool marks draft done
    private NetworkDraftingProcessScreen activeDraftScreen;
    private final NetworkEventDeckFilter eventDeckFilter = new NetworkEventDeckFilter();

    public OnlineLobbyScreen() {
        super(null, OnlineMenu.getMenu(), new OfflineLobby());

        lblTitle = new FLabel.Builder()
                .text("- = *  H E R E   B E   E L D R A Z I  * = -")
                .font(FSkinFont.get(18)).align(Align.center).build();
        add(lblTitle);

        lblWarning = new FLabel.Builder()
                .text(Forge.getLocalizer().getMessage("lblOnlineWarning"))
                .font(FSkinFont.get(14)).align(Align.center).build();
        add(lblWarning);

        lblGuideText = new FLabel.Builder()
                .text(Forge.getLocalizer().getMessage("lblOnlineGuideText"))
                .font(FSkinFont.get(14)).align(Align.center).build();
        add(lblGuideText);

        lblGuideLink = new FLabel.Builder()
                .text(Forge.getLocalizer().getMessage("lblNetworkPlayGuide"))
                .font(FSkinFont.get(14)).align(Align.center)
                .textColor(FSkinColor.get(FSkinColor.Colors.CLR_ACTIVE))
                .command(e -> Gdx.net.openURI(ForgeConstants.NETWORK_PLAY_WIKI_URL)).build();
        add(lblGuideLink);

        btnHost = new FButton(Forge.getLocalizer().getMessageorUseDefault(
                "lblCreateRelayRoom", "Create Lobby Room"));
        btnHost.setCommand(e -> activateHost());
        add(btnHost);

        btnJoin = new FButton(Forge.getLocalizer().getMessageorUseDefault(
                "lblBrowseRelayRooms", "Browse Lobby"));
        btnJoin.setCommand(e -> activateJoin());
        add(btnJoin);

        for (NetworkConnectionSettings.Mode mode : NetworkConnectionSettings.Mode.values()) cmbConnection.addItem(mode);
        cmbConnection.setSelectedItem(NetworkConnectionSettings.mode(FModel.getNetPreferences()));
        cmbConnection.setChangedHandler(e -> {
            NetworkConnectionSettings.saveMode(FModel.getNetPreferences(), cmbConnection.getSelectedItem());
            updateConnectionLabels();
            revalidate();
        });
        add(cmbConnection);
        btnRelayAddress = new FButton("");
        btnRelayAddress.setCommand(e -> FThreads.invokeInBackgroundThread(() -> {
            NetworkConnectionSettings.editServer(FModel.getNetPreferences());
            FThreads.invokeInEdtLater(() -> { updateConnectionLabels(); revalidate(); });
        }));
        add(btnRelayAddress);
        updateConnectionLabels();

        cmbMode.addItem(Forge.getLocalizer().getMessage("lblConstructed"));
        cmbMode.addItem(Forge.getLocalizer().getMessage("lblLimited"));
        currentMode = Forge.getLocalizer().getMessage("lblConstructed");
        cmbMode.setFont(FSkinFont.get(12));
        cmbMode.setChangedHandler(e -> onModeChanged());
        add(cmbMode);

        btnSetUpEvent = new FButton(Forge.getLocalizer().getMessage("lblNetworkNewEventButton"));
        btnSetUpEvent.setCommand(e -> openSetUpEventDialog());
        add(btnSetUpEvent);

        btnStartEvent = new FButton("");
        btnStartEvent.setCommand(e -> startEvent());
        add(btnStartEvent);

        btnStartMatch = new FButton(Forge.getLocalizer().getMessage("lblNetworkStartMatch"));
        btnStartMatch.setCommand(e -> startMatch());
        add(btnStartMatch);

        btnDismissEvent = new FButton("X");
        btnDismissEvent.setCommand(e -> onDismissEvent());
        add(btnDismissEvent);

        lblEventPanel = new FLabel.Builder().align(Align.left).font(FSkinFont.get(12)).build();
        add(lblEventPanel);

        cbDeckConformance = new FCheckBox(Forge.getLocalizer().getMessage("lblNetworkDeckFilter"));
        cbDeckConformance.setFont(FSkinFont.get(12)); // match the event info panel
        cbDeckConformance.setSelected(true);
        cbDeckConformance.setCommand(e -> onConformanceChanged());
        add(cbDeckConformance);
    }

    private boolean isLimitedMode() {
        return Forge.getLocalizer().getMessage("lblLimited").equals(currentMode);
    }

    private boolean useRelay() {
        return NetworkConnectionSettings.mode(FModel.getNetPreferences()) == NetworkConnectionSettings.Mode.SERVER;
    }

    private void updateConnectionLabels() {
        btnHost.setText(Forge.getLocalizer().getMessage(useRelay() ? "lblCreateRelayRoom" : "lblHostGame"));
        btnJoin.setText(Forge.getLocalizer().getMessage(useRelay() ? "lblBrowseRelayRooms" : "lblJoinGame"));
        btnRelayAddress.setText(Forge.getLocalizer().getMessage("lblRelayAddress") + ": "
                + FModel.getNetPreferences().getPref(FNetPref.NET_RELAY_ADDRESS));
        lblGuideText.setText(Forge.getLocalizer().getMessage(useRelay() ? "lblConnectionServerHelp" : "lblConnectionDirectHelp"));
    }

    private void onModeChanged() {
        if (!isHost) return;
        String selected = cmbMode.getSelectedItem();
        if (selected == null || selected.equals(currentMode)) return;
        currentMode = selected;

        ServerGameLobby sgl = serverLobby();
        if (!isLimitedMode()) {
            if (sgl != null) sgl.clearCurrentEvent();
            currentEvent = null;
            activeEventId = null;
            eventDrafted = false;
            refreshEventPanel();
        }
        // Broadcast the mode so clients mirror it (their combo is read-only)
        if (sgl != null) sgl.setLimitedMode(isLimitedMode());

        updateModeVisibility();
        updateDeckListFilter();
        updateActionButtons();
        revalidate();
    }

    private void onDismissEvent() {
        ServerGameLobby sgl = serverLobby();
        if (sgl != null) sgl.clearCurrentEvent();
        currentEvent = null;
        activeEventId = null;
        broadcastEventSelection();
        refreshEventPanel();
        updateDeckListFilter();
        updateActionButtons();
        revalidate();
    }

    private void onConformanceChanged() {
        activeConformance = cbDeckConformance.isSelected();
        updateDeckListFilter();
        broadcastEventSelection();
    }

    private void broadcastEventSelection() {
        ServerGameLobby sgl = serverLobby();
        if (sgl != null) {
            sgl.selectEventForMatch(activeEventId, activeConformance);
        }
    }

    private void updateModeVisibility() {
        setVariantsVisible(!isLimitedMode());
    }

    private void updateActionButtons() {
        if (!isHost) return;
        boolean limited = isLimitedMode();
        if (limited) {
            boolean hasEvent = currentEvent != null;
            boolean hasPool  = eventDrafted;
            String startEventLabel = (hasEvent && currentEvent.getFormat() == EventFormat.SEALED)
                    ? Forge.getLocalizer().getMessage("lblNetworkGeneratePools")
                    : Forge.getLocalizer().getMessage("lblNetworkStartDraft");
            btnStartEvent.setText(startEventLabel);
            btnStartEvent.setEnabled(hasEvent && !hasPool);
            btnStartMatch.setEnabled(hasPool);
        }
    }

    private void openSetUpEventDialog() {
        if (serverLobby() == null) return;
        FThreads.invokeInBackgroundThread(() -> {
            ServerGameLobby sgl = serverLobby();
            if (sgl == null) return;

            List<NetworkEvent.EventChoice> pastEvents = scanPastEvents();
            if (!pastEvents.isEmpty()) {
                String create = Forge.getLocalizer().getMessage("lblNetworkSetUpEventCreate");
                String loadPast = Forge.getLocalizer().getMessage("lblNetworkSetUpEventLoadPast");
                String deletePast = Forge.getLocalizer().getMessage("lblNetworkSetUpEventDeletePast");
                String setupChoice = SGuiChoose.oneOrNone(
                        Forge.getLocalizer().getMessage("lblNetworkSetUpEventPrompt"),
                        Arrays.asList(create, loadPast, deletePast));
                if (setupChoice == null) return;
                if (setupChoice.equals(loadPast)) {
                    loadPastEvent(pastEvents);
                    return;
                }
                if (setupChoice.equals(deletePast)) {
                    deletePastEvent(pastEvents);
                    return;
                }
            }

            String lblDraft  = Forge.getLocalizer().getMessage("lblDraft");
            String lblSealed = Forge.getLocalizer().getMessage("lblSealed");
            String chosen = SGuiChoose.oneOrNone(
                    Forge.getLocalizer().getMessage("lblNetworkChooseEventType"),
                    Arrays.asList(lblDraft, lblSealed));
            if (chosen == null) return;

            boolean isDraft = lblDraft.equals(chosen);
            EventFormat format = isDraft ? EventFormat.BOOSTER_DRAFT : EventFormat.SEALED;
            sgl.createEvent(format);

            LimitedPoolType poolType = SGuiChoose.oneOrNone(
                    Forge.getLocalizer().getMessage("lblNetworkChooseDraftFormat"),
                    Arrays.asList(LimitedPoolType.values(isDraft)));
            if (poolType == null) return;

            // Building the draft fires set/format sub-dialogs
            BoosterDraft draft = null;
            if (isDraft) {
                draft = BoosterDraft.createDraftForNetwork(poolType);
                if (draft == null) return;
            }

            NetworkEvent event = sgl.getCurrentEvent();
            if (event == null) return;
            int timerSeconds = event.getPickTimerSeconds();
            int graceSeconds = event.getDisconnectGraceSeconds();

            if (isDraft) {
                int floor = Math.max(2, sgl.getNumberOfSlots());
                if (floor > BoosterDraft.N_PLAYERS) return;
                int recommendedPod = draft.getPodSize();

                List<Integer> podSizes = new ArrayList<>();
                for (int n = floor; n <= BoosterDraft.N_PLAYERS; n++) {
                    podSizes.add(n);
                }
                Integer chosenPod = SGuiChoose.oneOrNone(
                        Forge.getLocalizer().getMessage("lblNetworkPodSizePrompt"), podSizes,
                        podSizes.contains(recommendedPod) ? recommendedPod : podSizes.get(0),
                        n -> BoosterDraft.markSetDefault(
                                NetworkEvent.podSizeLabel(n), n == recommendedPod));
                if (chosenPod == null) return;
                draft.setPodSize(chosenPod);

                if (!draft.choosePicks()) return;

                String timersTitle = Forge.getLocalizer().getMessage("lblDraftSettingsTitle");
                String pickStr = SOptionPane.showInputDialog(
                        Forge.getLocalizer().getMessage("lblNetworkPickTimerPrompt"),
                        timersTitle, null, String.valueOf(timerSeconds), null, true);
                if (pickStr == null) return;
                String graceStr = SOptionPane.showInputDialog(
                        Forge.getLocalizer().getMessage("lblNetworkGraceTimerPromptLine1") + " "
                                + Forge.getLocalizer().getMessage("lblNetworkGraceTimerPromptLine2"),
                        timersTitle, null, String.valueOf(graceSeconds), null, true);
                if (graceStr == null) return;
                finishConfigureEvent(sgl, poolType, draft,
                        parseSecondsOrDefault(pickStr, timerSeconds),
                        parseSecondsOrDefault(graceStr, graceSeconds));
            } else {
                Integer podSize = NetworkEvent.chooseSealedPodSize(sgl.getNumberOfSlots());
                if (podSize == null) return;
                event.setSealedPodSize(podSize);
                finishConfigureEvent(sgl, poolType, null, timerSeconds, graceSeconds);
            }
        });
    }

    private void finishConfigureEvent(ServerGameLobby sgl, LimitedPoolType poolType,
            BoosterDraft draft, int timerSeconds, int graceSeconds) {
        if (!sgl.configureEvent(poolType, draft, timerSeconds, graceSeconds)) return;
        FThreads.invokeInEdtLater(() -> {
            currentEvent = sgl.getCurrentEvent();
            eventDrafted = false;
            refreshEventPanel();
            updateActionButtons();
            revalidate();
        });
    }

    private static int parseSecondsOrDefault(String text, int fallback) {
        try {
            int n = Integer.parseInt(text.trim());
            return n >= 0 ? n : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private List<NetworkEvent.EventChoice> scanPastEvents() {
        Map<String, String> datesByEventId = new LinkedHashMap<>();
        for (Deck d : FModel.getDecks().getNetworkEventDecks()) {
            String eventId = DeckProxy.getEventTag(d, "eventId");
            if (eventId != null) {
                datesByEventId.putIfAbsent(eventId, DeckProxy.getEventTag(d, "eventDate"));
            }
        }
        List<String> ids = new ArrayList<>(datesByEventId.keySet());
        // eventDate is "yyyy-MM-dd HH:mm", so reverse lexical order lists newest first
        ids.sort(Comparator.comparing(
                (String id) -> datesByEventId.get(id) != null ? datesByEventId.get(id) : "",
                Comparator.reverseOrder()));
        List<NetworkEvent.EventChoice> choices = new ArrayList<>(ids.size());
        for (String id : ids) {
            choices.add(new NetworkEvent.EventChoice(id, NetworkEvent.getEventDisplayLabel(id)));
        }
        return choices;
    }

    private void loadPastEvent(List<NetworkEvent.EventChoice> pastEvents) {
        NetworkEvent.EventChoice chosen = SGuiChoose.oneOrNone(
                Forge.getLocalizer().getMessage("lblNetworkLoadPastEventPrompt"), pastEvents);
        if (chosen == null) return;
        FThreads.invokeInEdtLater(() -> {
            activeEventId = chosen.id();
            activeConformance = true;
            cbDeckConformance.setSelected(true);
            broadcastEventSelection();
            updateDeckListFilter();
            refreshEventPanel();
            updateActionButtons();
            revalidate();
        });
    }

    private void deletePastEvent(List<NetworkEvent.EventChoice> pastEvents) {
        NetworkEvent.EventChoice chosen = SGuiChoose.oneOrNone(
                Forge.getLocalizer().getMessage("lblNetworkDeletePastEventPrompt"), pastEvents);
        if (chosen == null || !NetworkEvent.confirmDeleteEvent(chosen)) return;
        FThreads.invokeInEdtLater(() -> {
            NetworkEvent.deleteEventDecks(chosen.id());
            if (chosen.id().equals(activeEventId)) {
                activeEventId = null;
                broadcastEventSelection();
            }
            updateDeckListFilter();
            refreshEventPanel();
            updateActionButtons();
            revalidate();
        });
    }

    private void startEvent() {
        ServerGameLobby sgl = serverLobby();
        if (sgl == null || currentEvent == null) return;
        LobbySlot unready = sgl.findFirstUnreadySlot();
        if (unready != null) {
            FOptionPane.showMessageDialog(
                    Forge.getLocalizer().getMessage("lblPlayerIsNotReady", unready.getName()));
            return;
        }
        if (currentEvent.getFormat() == EventFormat.BOOSTER_DRAFT) {
            FThreads.invokeInBackgroundThread(() -> {
                ServerGameLobby.DraftStartResult result = sgl.startDraftEvent();
                if (result == null) {
                    FThreads.invokeInEdtLater(() ->
                            FOptionPane.showMessageDialog(Forge.getLocalizer().getMessage("lblNetworkFailedDraft")));
                }
            });
        } else {
            FThreads.invokeInBackgroundThread(sgl::startSealedEvent);
        }
    }

    private ServerGameLobby serverLobby() {
        GameLobby lobby = getLobby();
        return lobby instanceof ServerGameLobby sgl ? sgl : null;
    }

    private static GameLobby gameLobby;

    public static GameLobby getGameLobby() {
        return gameLobby;
    }

    public static void clearGameLobby() {
        gameLobby = null;
    }

    public static void setGameLobby(GameLobby gameLobby) {
        OnlineLobbyScreen.gameLobby = gameLobby;
    }

    private static volatile FGameClient fGameClient;
    private static final AtomicBoolean intentionalDisconnect = new AtomicBoolean(false);

    public static FGameClient getfGameClient() {
        return fGameClient;
    }

    public static void closeClient() {
        final FGameClient client = fGameClient;
        fGameClient = null;
        if (client != null) {
            client.close();
        }
    }

    /**
     * Mark a user-requested disconnect before closing any network channel. The
     * channelInactive callback is asynchronous and must not navigate back a
     * second time after the UI has already left the lobby.
     */
    public static void beginIntentionalDisconnect() {
        intentionalDisconnect.set(true);
        clearGameLobby();
    }

    /**
     * Network shutdown may wait for Netty event loops and the relay transport,
     * so callers must run this method on a background thread.
     */
    public static void shutdownConnection() {
        final FServerManager server = FServerManager.getInstance();
        try {
            if (server != null && server.isHosting()) {
                server.unsetReady();
                server.stopServer();
            }
        } finally {
            closeClient();
        }
    }

    @Override
    public IDraftEventHandler getDraftHandler() {
        return this;
    }

    @Override
    public void draftPackArrived(int seatIndex, List<PaperCard> pack,
            int packNumber, int pickNumber, int timerDurationSeconds) {
        // Host routes picks directly; client sends via network
        Consumer<DraftPickEvent> pickSender;
        if (getLobby() instanceof ServerGameLobby sgl) {
            pickSender = ev -> sgl.handleDraftPick(ev, -1);
        } else {
            pickSender = ev -> {
                if (getfGameClient() != null) {
                    getfGameClient().send(ev);
                }
            };
        }
        final Consumer<DraftPickEvent> finalPickSender = pickSender;

        // This runs on a Netty thread; activeDraftScreen and the event fields are EDT-owned
        FThreads.invokeInEdtNowOrLater(() -> {
            if (activeDraftScreen == null) {
                // Host has the full NetworkEvent; a client only ever has the broadcast view
                List<EventParticipant> participants = currentEvent != null
                        ? currentEvent.getParticipants()
                        : (lastEventView != null ? lastEventView.getParticipants() : List.of());
                activeDraftScreen = new NetworkDraftingProcessScreen(
                        seatIndex, participants,
                        finalPickSender,
                        () -> {
                            activeDraftScreen = null;
                            closeConn("");
                        });
                Forge.openScreen(activeDraftScreen);
            }
            activeDraftScreen.onPackArrived(pack, packNumber, pickNumber, timerDurationSeconds);
        });
    }

    @Override
    public void draftSeatPicked(int seatIndex, int[] seatQueueDepths) {
        FThreads.invokeInEdtNowOrLater(() -> {
            if (activeDraftScreen != null) {
                activeDraftScreen.onSeatPicked(seatIndex, seatQueueDepths);
            }
        });
    }

    @Override
    public void draftAutoPicked(int seatIndex, PaperCard card, int packNumber, int pickInPack) {
        FThreads.invokeInEdtNowOrLater(() -> {
            if (activeDraftScreen != null) {
                activeDraftScreen.onAutoPicked(seatIndex, card, packNumber, pickInPack);
            }
        });
    }

    @Override
    public void receiveEventPool(String eventId, Deck pool) {
        FThreads.invokeInEdtNowOrLater(() -> {
            if (currentEvent != null && DeckProxy.getEventTag(pool, "eventId") == null) {
                NetworkEvent.setEventTags(pool, currentEvent);
            }
            FModel.getDecks().getNetworkEventDecks().add(pool);

            activeEventId = eventId;
            activeConformance = true;
            if (isHost) {
                broadcastEventSelection();
            }
            updateDeckListFilter();

            boolean draftCompletion = activeDraftScreen != null;
            if (draftCompletion) {
                activeDraftScreen.onDraftCompleted();
                activeDraftScreen = null;
                Forge.back();
            }
            eventDrafted = true;
            currentEvent = null;
            updateActionButtons();
            revalidate();

            Forge.openScreen(new FDeckEditor(FDeckEditor.EditorConfigNetworkEventPool, pool));
        });
    }

    @Override
    public void closeConn(String msg) {
        if (getfGameClient() != null) {
            getfGameClient().setDraftHandler(null);
        }
        if (FServerManager.getInstance() != null) {
            FServerManager.getInstance().setDraftHandler(null);
        }
        NetworkDraftingProcessScreen draftScreen = activeDraftScreen;
        activeDraftScreen = null;
        currentEvent = null;
        activeEventId = null;
        activeConformance = true;
        eventDrafted = false;
        lastEventView = null;
        if (draftScreen != null) {
            draftScreen.onDraftCompleted();
        }
        clearGameLobby();
        fGameClient = null;
        if (intentionalDisconnect.get()) {
            return;
        }

        // A host can disappear while this client is still on the match screen
        // or while a win/lose/loading overlay is active. Those overlays keep
        // intercepting touches after a blind Forge.back(), making the lobby
        // menu appear dead. Reset the transient UI first, then put the client
        // on the known online-lobby screen.
        FOverlay.hideAll();
        if (Forge.getCurrentScreen() == MatchController.getView()) {
            Forge.back(true);
        }
        if (Forge.getCurrentScreen() != this) {
            Forge.openScreen(this, true);
        }
        revalidate();
        OnlineScreen.Lobby.update();

        if (msg != null && !msg.isEmpty()) {
            FOptionPane.showMessageDialog(msg,
                    Forge.getLocalizer().getMessage("lblError"),
                    FOptionPane.WARNING_ICON);
        }
    }

    @Override
    public ILobbyView setLobby(GameLobby lobby0) {
        initLobby(lobby0);
        return this;
    }

    @Override
    public void setClient(FGameClient client) {
        fGameClient = client;
        if (client != null) {
            intentionalDisconnect.set(false);
        }
    }

    @Override
    public void update(boolean fullUpdate) {
        super.update(fullUpdate);
        // The base constructor calls update() before our fields initialize; skip until ready
        if (cmbMode == null || !cmbMode.isVisible()) {
            return;
        }
        if (!isHost && getLobby() != null && getLobby().getData() != null) {
            GameLobby.GameLobbyData data = getLobby().getData();

            // The combo is read-only on a client; mirror the host's declared mode
            String hostMode = Forge.getLocalizer().getMessage(data.isLimitedMode() ? "lblLimited" : "lblConstructed");
            boolean modeChanged = !hostMode.equals(currentMode);
            if (modeChanged) {
                currentMode = hostMode;
                cmbMode.setSelectedItem(currentMode);
            }

            NetworkEventView view = data.getEventView();
            boolean viewChanged = view != lastEventView;
            if (viewChanged) {
                lastEventView = view;
                activeEventId = view != null ? view.getEventId() : null;
            }

            boolean newConformance = data.isActiveConformance();
            if (newConformance != activeConformance) {
                activeConformance = newConformance;
                updateDeckListFilter();
            }

            if (modeChanged || viewChanged) {
                updateModeVisibility();
                updateDeckListFilter();
                refreshEventPanel();
                revalidate();
            }
        }
    }

    @Override
    public void onActivate() {
        if (getGameLobby() == null) {
            revalidate();
        } else {
            super.onActivate();
            updateDeckListFilter();
        }
    }

    @Override
    protected void onPlayerPanelInitialized(final int index) {
        // The base constructor may finish a selector before our fields exist.
        if (eventDeckFilter != null && cmbMode != null) updateDeckListFilter();
    }

    @Override
    public void setStartButtonAvailability() {
        // In Limited the action-button row replaces btnStart; keep it hidden so the base
        // host-visibility rule (called from update()) doesn't draw it over those buttons.
        if (isHost && isLimitedMode()) {
            btnStart.setVisible(false);
            return;
        }
        super.setStartButtonAvailability();
    }

    @Override
    protected void doLayoutAboveBtnStart(float startY, float width, float height) {
        if (getGameLobby() == null) {
            btnStart.setVisible(false);
            setLobbyControlsVisible(false);
            cmbMode.setVisible(false);
            btnSetUpEvent.setVisible(false);
            btnStartEvent.setVisible(false);
            btnStartMatch.setVisible(false);
            btnDismissEvent.setVisible(false);
            lblEventPanel.setVisible(false);
            cbDeckConformance.setVisible(false);

            float padding = Utils.scale(10);
            float y = startY + padding;

            float labelHeight = lblTitle.getAutoSizeBounds().height + padding;
            lblTitle.setBounds(padding, y, width - 2 * padding, labelHeight);
            lblTitle.setVisible(false);

            labelHeight = lblWarning.getAutoSizeBounds().height + padding;
            lblWarning.setBounds(padding, y, width - 2 * padding, labelHeight);
            lblWarning.setVisible(false);

            labelHeight = lblGuideText.getAutoSizeBounds().height + padding;
            lblGuideText.setBounds(padding, y, width - 2 * padding, labelHeight);
            lblGuideText.setVisible(true);
            y += labelHeight;

            labelHeight = lblGuideLink.getAutoSizeBounds().height + padding;
            lblGuideLink.setBounds(padding, y, width - 2 * padding, labelHeight);
            lblGuideLink.setVisible(true);
            y += labelHeight + padding;

            cmbConnection.setVisible(true);
            cmbConnection.setBounds(padding, y, width - 2 * padding, Utils.AVG_FINGER_HEIGHT);
            y += Utils.AVG_FINGER_HEIGHT + padding;
            btnRelayAddress.setVisible(useRelay());
            if (useRelay()) {
                btnRelayAddress.setBounds(padding, y, width - 2 * padding, Utils.AVG_FINGER_HEIGHT);
                y += Utils.AVG_FINGER_HEIGHT + padding;
            }

            float buttonGap = padding * 2;
            float buttonWidth = width * 0.35f;
            float totalButtonWidth = buttonWidth * 2 + buttonGap;
            float buttonX = (width - totalButtonWidth) / 2;
            float buttonHeight = Utils.AVG_FINGER_HEIGHT;
            btnHost.setBounds(buttonX, y, buttonWidth, buttonHeight);
            btnHost.setVisible(true);
            btnJoin.setBounds(buttonX + buttonWidth + buttonGap, y, buttonWidth, buttonHeight);
            btnJoin.setVisible(true);
        } else {
            cmbConnection.setVisible(false);
            btnRelayAddress.setVisible(false);
            lblTitle.setVisible(false);
            lblWarning.setVisible(false);
            lblGuideText.setVisible(false);
            lblGuideLink.setVisible(false);
            btnHost.setVisible(false);
            btnJoin.setVisible(false);
            setLobbyControlsVisible(true);
            // Variants are hidden in Limited mode (host and client alike)
            if (isLimitedMode()) {
                setVariantsVisible(false);
            }

            float padding = Utils.scale(10);

            boolean limited = isLimitedMode();
            float fieldH = FTextField.getDefaultHeight(FSkinFont.get(12));
            float comboW = Utils.AVG_FINGER_WIDTH * 3;
            // The mode combo shows for host and client alike; read-only (disabled) for a
            // client, whose selection is synced from the host in update().
            cmbMode.setVisible(true);
            cmbMode.setEnabled(isHost);
            cmbMode.setBounds(padding, startY + padding, comboW, fieldH);
            // Give the combo its own row in both modes so the player list starts at the
            // same height; in Limited the hidden variants row leaves that slot blank
            float superStartY = startY + padding + fieldH;

            if (isHost && limited) {
                btnStart.setVisible(false);
                updateActionButtons();
            } else {
                btnSetUpEvent.setVisible(false);
                btnStartEvent.setVisible(false);
                btnStartMatch.setVisible(false);
                if (isHost) {
                    btnStart.setVisible(true); // Constructed host; clients have no start button
                }
            }

            // Event info and the deck-filter toggle sit in a band at the bottom of the
            // lobby, just above the action buttons; shrink the player list to fit above it.
            boolean hasEvent = currentEvent != null || lastEventView != null || activeEventId != null;
            boolean showConformance = isLimitedMode() && (currentEvent != null || activeEventId != null);
            float panelH = hasEvent ? lblEventPanel.getAutoSizeBounds().height : 0;
            float checkH = showConformance ? Utils.AVG_FINGER_HEIGHT * 0.75f : 0;
            float bottomBandH = (hasEvent ? panelH + padding : 0) + (showConformance ? checkH + padding : 0);

            // In Limited the action buttons sit centred in btnStart's (taller) band, so
            // anchor the event band just above that row rather than to the band's top —
            // otherwise the centring slack leaves a gap below the conformance checkbox.
            float rowH = Utils.AVG_FINGER_HEIGHT;
            float actionRowTop = btnStart.getTop() + (btnStart.getHeight() - rowH) / 2f;
            // A client has no start button, so its lobby also takes the button's band
            float bandBottom = !isHost ? btnStart.getBottom() : limited ? actionRowTop : height;
            float by = bandBottom - bottomBandH;

            super.doLayoutAboveBtnStart(superStartY, width, by);

            if (hasEvent) {
                float dismissW = Utils.AVG_FINGER_WIDTH;
                boolean showDismiss = isHost && currentEvent != null;
                float panelW = showDismiss ? width - dismissW - padding : width;
                lblEventPanel.setBounds(0, by, panelW, panelH);
                lblEventPanel.setVisible(true);
                if (showDismiss) {
                    btnDismissEvent.setBounds(panelW + padding, by, dismissW, panelH);
                    btnDismissEvent.setVisible(true);
                } else {
                    btnDismissEvent.setVisible(false);
                }
                by += panelH + padding;
            } else {
                lblEventPanel.setVisible(false);
                btnDismissEvent.setVisible(false);
            }

            if (showConformance) {
                cbDeckConformance.setBounds(0, by, width, checkH);
                cbDeckConformance.setEnabled(isHost);
                cbDeckConformance.setVisible(true);
            } else {
                cbDeckConformance.setVisible(false);
            }

            if (isHost && limited) {
                // The three Limited action buttons replace btnStart, laid across its band
                float btnW = width / 3 - padding;
                btnSetUpEvent.setBounds(0, actionRowTop, btnW, rowH);
                btnStartEvent.setBounds(btnW + padding, actionRowTop, btnW, rowH);
                btnStartMatch.setBounds((btnW + padding) * 2, actionRowTop, btnW, rowH);
                btnSetUpEvent.setVisible(true);
                btnStartEvent.setVisible(true);
                btnStartMatch.setVisible(true);
            }
        }
    }

    void refreshEventPanel() {
        if (currentEvent == null && lastEventView == null && activeEventId == null) {
            lblEventPanel.setText("");
            revalidate();
            return;
        }
        NetworkEvent.EventPanelText text = NetworkEvent.computeEventPanelText(
                isHost, activeEventId, currentEvent, lastEventView);
        StringBuilder sb = new StringBuilder();
        if (!text.formatText().isEmpty()) sb.append(text.formatText()).append('\n');
        if (!text.productText().isEmpty()) sb.append(text.productText()).append('\n');
        if (!text.podText().isEmpty()) sb.append(text.podText()).append('\n');
        if (!text.timerText().isEmpty()) sb.append(text.timerText()).append('\n');
        if (!text.dateText().isEmpty()) sb.append(text.dateText()).append('\n');
        if (!text.statusText().isEmpty()) sb.append(text.statusText());
        String result = sb.toString();
        if (result.endsWith("\n")) result = result.substring(0, result.length() - 1);
        lblEventPanel.setText(result);
        revalidate();
    }

    private void updateDeckListFilter() {
        String filterEventId = activeEventId != null ? activeEventId
                : (currentEvent != null ? currentEvent.getEventId() : null);
        eventDeckFilter.refresh(getLobby(), getPlayerPanels(), isLimitedMode(), filterEventId,
                activeConformance, () -> {
                    FModel.getDecks().reloadNetworkEventDecks();
                    return DeckProxy.getAllNetworkEventDecks();
                });
    }

    private void activateDirect(final boolean hosting) {
        FThreads.invokeInBackgroundThread(() -> {
            NetConnectUtil.ensurePlayerName();
            final String address = hosting ? null : NetConnectUtil.getJoinServerUrl();
            if (!hosting && address == null) return;
            final Long operationMillis = hosting ? forge.gamemodes.net.OperationClockSettings.prompt() : 0L;
            if (operationMillis == null) return;
            FThreads.invokeInEdtLater(() -> {
                isHost = hosting;
                intentionalDisconnect.set(false);
                setGameLobby(getLobby());
                revalidate();
                final IOnlineChatInterface chat = (IOnlineChatInterface) OnlineScreen.Chat.getScreen();
                NetworkOperationDialog.run(Forge.getLocalizer().getMessage(
                        hosting ? "lblStartingServer" : "lblConnectingToServer"),
                        () -> hosting ? NetConnectUtil.host(this, chat, operationMillis) : NetConnectUtil.join(address, this, chat),
                        result -> acceptConnectionResult(result, chat),
                        e -> resetAfterRelayFailure(e.getMessage()),
                        this::clearCancelledConnection);
            });
        });
    }

    private void activateHost() {
        if (!useRelay()) { activateDirect(true); return; }
        NetConnectUtil.ensurePlayerName();
        FThreads.invokeInBackgroundThread(() -> {
            final String roomName = SOptionPane.showInputDialog(
                    Forge.getLocalizer().getMessageorUseDefault(
                            "lblRelayRoomNamePrompt", "Enter a room name"),
                    Forge.getLocalizer().getMessageorUseDefault(
                            "lblCreateRelayRoom", "Create Lobby Room"));
            if (roomName == null || roomName.isBlank()) {
                return;
            }
            final List<String> playerLimits = List.of("2", "3", "4", "5", "6", "7", "8");
            final String selectedPlayerLimit = SOptionPane.showInputDialog(
                    Forge.getLocalizer().getMessageorUseDefault(
                            "lblRelayPlayerLimitPrompt", "Maximum players (2-8)"),
                    Forge.getLocalizer().getMessageorUseDefault(
                            "lblCreateRelayRoom", "Create Lobby Room"),
                    null, playerLimits.get(0), playerLimits, false);
            if (selectedPlayerLimit == null) {
                return;
            }
            final int maxPlayers = Integer.parseInt(selectedPlayerLimit);
            final List<String> formatLabels = forge.gamemodes.net.RelayRoomPresentation.FORMATS.stream()
                    .map(forge.gamemodes.net.RelayRoomPresentation::formatLabel).collect(StreamUtil.toImmutableList());
            final String selectedFormat = SOptionPane.showInputDialog(
                    Forge.getLocalizer().getMessage("lblRoomTagNotice"),
                    Forge.getLocalizer().getMessage("lblRoomFormat"), null, formatLabels.get(0), formatLabels, false);
            if (selectedFormat == null) return;
            final String format = forge.gamemodes.net.RelayRoomPresentation.FORMATS.get(formatLabels.indexOf(selectedFormat));
            final String password = SOptionPane.showInputDialog(
                    Forge.getLocalizer().getMessageorUseDefault(
                            "lblRelayPasswordOptionalPrompt", "Password (optional)"),
                    Forge.getLocalizer().getMessageorUseDefault(
                            "lblCreateRelayRoom", "Create Lobby Room"));
            if (password == null) {
                return;
            }
            final Long operationMillis = forge.gamemodes.net.OperationClockSettings.prompt();
            if (operationMillis == null) return;
            FThreads.invokeInEdtLater(() ->
                    startRelayHost(roomName.trim(), format, password, maxPlayers, operationMillis));
        });
    }

    private void activateJoin() {
        if (!useRelay()) { activateDirect(false); return; }
        NetworkOperationDialog.run(
                Forge.getLocalizer().getMessage("lblLoadingRelayRooms"),
                NetConnectUtil::listRelayRooms,
                rooms -> FThreads.invokeInBackgroundThread(() -> showRelayRoomPicker(rooms)),
                e -> resetAfterRelayFailure(e.getMessage()), () -> { });
    }

    public void joinByRoomCode() {
        FThreads.invokeInBackgroundThread(() -> {
            NetConnectUtil.ensurePlayerName();
            final String code = SOptionPane.showInputDialog(
                    Forge.getLocalizer().getMessage("lblNetworkRoomCodePrompt"),
                    Forge.getLocalizer().getMessage("lblNetworkJoinCode"));
            if (code == null || code.isBlank()) return;
            NetworkOperationDialog.run(Forge.getLocalizer().getMessage("lblLoadingRelayRooms"),
                    () -> NetConnectUtil.findRelayRoom(code),
                    rooms -> FThreads.invokeInBackgroundThread(() -> showRelayRoomPicker(rooms)),
                    e -> resetAfterRelayFailure(e.getMessage()), () -> { });
        });
    }

    private void startRelayHost(final String roomName, final String format, final String password,
                                final int maxPlayers, final long operationMillis) {
        isHost = true;
        intentionalDisconnect.set(false);
        setGameLobby(getLobby());
        revalidate();
        final IOnlineChatInterface chat = (IOnlineChatInterface) OnlineScreen.Chat.getScreen();
        NetworkOperationDialog.run(Forge.getLocalizer().getMessage("lblCreatingRelayRoom"),
                () -> NetConnectUtil.hostRelay(this, chat, roomName, format, password, maxPlayers, operationMillis),
                result -> acceptConnectionResult(result, chat),
                e -> resetAfterRelayFailure(e.getMessage()),
                this::clearCancelledConnection);
    }

    private void showRelayRoomPicker(final List<RelayProtocol.RoomSnapshot> rooms) {
        RelayRoomBrowser.show(rooms, this::promptRelayJoin, this::activateJoin);
    }

    private void promptRelayJoin(final RelayProtocol.RoomSnapshot room) {
        String password = "";
        if (room.passwordProtected()) {
            password = SOptionPane.showInputDialog(
                    Forge.getLocalizer().getMessageorUseDefault(
                            "lblRelayPasswordPrompt", "Enter the room password"),
                    Forge.getLocalizer().getMessageorUseDefault(
                            "lblJoinRelayRoom", "Join Lobby Room"));
            if (password == null) {
                return;
            }
        }
        final String finalPassword = password;
        FThreads.invokeInEdtLater(() -> startRelayJoin(room, finalPassword));
    }

    private void startRelayJoin(final RelayProtocol.RoomSnapshot room, final String password) {
        if (room.players() >= room.maxPlayers()) {
            resetAfterRelayFailure(Forge.getLocalizer().getMessageorUseDefault(
                    "lblNetworkRoomFull", "This room is full. Refresh the room list."));
            return;
        }
        isHost = false;
        intentionalDisconnect.set(false);
        setGameLobby(getLobby());
        revalidate();
        final IOnlineChatInterface chat = (IOnlineChatInterface) OnlineScreen.Chat.getScreen();
        NetworkOperationDialog.run(Forge.getLocalizer().getMessage("lblConnectingToServer"),
                () -> NetConnectUtil.joinRelay(room, password, this, chat),
                result -> acceptConnectionResult(result, chat),
                e -> resetAfterRelayFailure(e.getMessage()),
                this::clearCancelledConnection);
    }

    private void acceptConnectionResult(final ChatMessage result, final IOnlineChatInterface chat) {
        final String message = result.getMessage();
        if (Objects.equals(message, ForgeConstants.CLOSE_CONN_COMMAND)
                || Objects.equals(message, ForgeConstants.INVALID_HOST_COMMAND)
                || (message != null && message.startsWith(ForgeConstants.CONN_ERROR_PREFIX))) {
            resetAfterRelayFailure(message != null && message.startsWith(ForgeConstants.CONN_ERROR_PREFIX)
                    ? message.substring(ForgeConstants.CONN_ERROR_PREFIX.length())
                    : Forge.getLocalizer().getMessage("lblConnectionError"));
            return;
        }
        chat.addMessage(result);
        OnlineScreen.Lobby.update();
    }

    private void clearCancelledConnection() {
        clearGameLobby();
        setClient(null);
        ((IOnlineChatInterface) OnlineScreen.Chat.getScreen()).setGameClient(null);
        revalidate();
    }

    private void resetAfterRelayFailure(final String detail) {
        clearCancelledConnection();
        FThreads.invokeInBackgroundThread(() -> SOptionPane.showErrorDialog(
                detail == null ? Forge.getLocalizer().getMessage("lblConnectionError") : detail,
                Forge.getLocalizer().getMessage("lblConnectionError")));
    }

}
