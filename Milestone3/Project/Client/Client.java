package Project.Client;

import Project.Common.*;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Scanner;



/** terminal input stays on the main thread - one background thread receives messages */
public enum Client {

    INSTANCE;

    static {
        LoggerUtil.LoggerConfig config = new LoggerUtil.LoggerConfig();
        config.setFileSizeLimit(2048 * 1024);
        config.setFileCount(1);
        config.setLogLocation("client.log");
        LoggerUtil.INSTANCE.setConfig(config);
    }

    private volatile Socket server;

    private ObjectOutputStream out;

    private boolean isRunning = true;

    private String clientName;
    // cs57 12/15/26 observer callbacks for accepted server state
    private final java.util.concurrent.CopyOnWriteArrayList<Project.Client.Interfaces.IClientEvents> listeners=new java.util.concurrent.CopyOnWriteArrayList<>();
    public void registerCallback(Project.Client.Interfaces.IClientEvents l){listeners.addIfAbsent(l);}
    private <T> void emit(Class<T> type, java.util.function.Consumer<T> action){for(var l:listeners)if(type.isInstance(l))action.accept(type.cast(l));}
    private void message(String s,boolean chat){emit(Project.Client.Interfaces.IMessageEvents.class,l->l.onMessage(s,chat));}
    private void roster(){var rows=knownUsers.values().stream().sorted(java.util.Comparator.comparingInt(User::getPoints).reversed().thenComparingLong(User::getClientId)).map(u->{User c=new User(u.getClientId(),u.getClientName());c.setReady(u.isReady());c.setPoints(u.getPoints());c.setSubmitted(u.isSubmitted());c.setEliminated(u.isEliminated());c.setAway(u.isAway());c.setSpectator(u.isSpectator());c.setSkipped(u.isSkipped());return c;}).toList();long id=clientId;emit(Project.Client.Interfaces.IPlayerEvents.class,l->l.onPlayersChanged(id,rows));}
    public synchronized boolean connectToServer(String name,String host,int port)throws IOException{if(isConnected()||name.isBlank()||host.isBlank()||port<1||port>65535)return false;clientName=name;if(!connect(host,port))return false;sendConnectionData();return true;}
    public void disconnectClient(){closeServerConnection(server);}
    public void sendChat(String s)throws IOException{if(!s.isBlank()&&!processClientCommand(s))sendMessage(s);}
    public void away()throws IOException{sendAction(PayloadType.AWAY,null);}
    public void setting(String s)throws IOException{sendAction(PayloadType.SETTINGS,s);}


    private long clientId = Constants.DEFAULT_CLIENT_ID;

    private final java.util.concurrent.ConcurrentHashMap<Long, User> knownUsers = new java.util.concurrent.ConcurrentHashMap<>();

    private enum Command {
        CONNECT("/connect"), DISCONNECT("/disconnect"), QUIT("/quit"),
        USERS("/users"), REVERSE("/reverse"), SET_NAME("/name"),
        READY("/ready"), RESET("/reset"),
        //changing guess to pick
        PICK("/pick");

        private final String trigger;

        Command(String trigger) {
            this.trigger = trigger;
        }

        static Command fromText(String token) {
            for (Command command : values()) {
                if (command.trigger.equalsIgnoreCase(token)) {
                    return command;
                }
            }
            return null;
        }
    }

    //cs57 check if the current socket and output stream are available
    public synchronized boolean isConnected() {
        return server != null && !server.isClosed() && out != null;
    }

    //cs57 open streams in header-safe order, start a background receiver
    private synchronized boolean connect(String host, int port) {
        if (isConnected()) {
            LoggerUtil.INSTANCE.info("Already connected; use /disconnect first");
            return false;
        }
        Socket candidate = new Socket();
        try {
            candidate.connect(new InetSocketAddress(host, port), Constants.SETUP_TIMEOUT_MS);
            candidate.setSoTimeout(Constants.SETUP_TIMEOUT_MS);
            ObjectOutputStream output = new ObjectOutputStream(candidate.getOutputStream());
            output.flush();
            ObjectInputStream input = new ObjectInputStream(candidate.getInputStream());
            candidate.setSoTimeout(0);
            server = candidate;
            out = output;
            new Thread(() -> listenToServer(candidate, input)).start();
            LoggerUtil.INSTANCE.info("Connection opened");
            return true;
        } catch (IOException e) {
            LoggerUtil.INSTANCE.info("Connection failed: " + e.getMessage());
            try {
                candidate.close();
            } catch (IOException closeError) {
                LoggerUtil.INSTANCE.info("Could not close failed connection: " + closeError.getMessage());
            }
            return false;
        }
    }

    //handle slash commands, including /users with the server-confirmed public score
    private boolean processClientCommand(String text) throws IOException {
        String[] parts = text.strip().split("\\s+", 2);
        Command command = Command.fromText(parts[0]);
        if (command == null) {
            return false;
        }
        String arguments = parts.length == 2 ? parts[1] : "";
        switch (command) {
            case CONNECT:
                if (clientName == null || clientName.isBlank()) {
                    LoggerUtil.INSTANCE.info("Set a name with /name <name> before connecting");
                    return true;
                }
                String[] endpoint = arguments.split(":", -1);
                if (endpoint.length != 2 || endpoint[0].isBlank()) {
                    LoggerUtil.INSTANCE.info("Use /connect <host>:<port>");
                    return true;
                }
                try {
                    int port = Integer.parseInt(endpoint[1]);
                    if (port < 1 || port > 65535) {
                        LoggerUtil.INSTANCE.info("Port must be between 1 and 65535");
                    } else {
                        if (connect(endpoint[0], port)) {
                            sendConnectionData();
                        }
                    }
                } catch (NumberFormatException e) {
                    LoggerUtil.INSTANCE.info("Port must be a whole number");
                }
                return true;
            case SET_NAME:
                if (isConnected()) {
                    LoggerUtil.INSTANCE.info("Disconnect before changing your name");
                } else if (arguments.isBlank()) {
                    LoggerUtil.INSTANCE.info("Use /name <name>");
                } else {
                    clientName = arguments;
                    LoggerUtil.INSTANCE.info("Name set to " + arguments);
                }
                return true;
            case USERS:
                StringBuilder builder = new StringBuilder("Known clients:\n");
                //cs57 12/15 
                knownUsers.values().forEach(user -> builder.append(
                        user.getDisplayName() + (user.isReady() ? " [ready]" : " [not ready]")
                                + (user.isSubmitted() ? " [chosen]" : " [not chosen]")
                                + (user.isEliminated() ? " [eliminated]" : "")
                                + " points: " + user.getPoints() + "\n"));
                LoggerUtil.INSTANCE.info(builder.toString());
                return true;
            case REVERSE:
                sendReverse(arguments);
                return true;
            case READY:
                sendReady();
                return true;
            case RESET:
                sendReset();
                return true;
            //change case guess to case pick
            case PICK:
                String choice = arguments.trim().toLowerCase();
                if (choice.equals("r") || choice.equals("p") || choice.equals("s") || choice.equals("l") || choice.equals("k")) {
                    sendPick(choice);
                } 
                else {LoggerUtil.INSTANCE.info("Use /pick <r|p|s|l|k>"); }
                return true;

            case DISCONNECT:
                sendDisconnect();
                return true;
            case QUIT:
                isRunning = false;
                closeServerConnection(server);
                return true;
            default:
                return false;
        }
    }

    /**
     * Send this client's READY intent; only the server confirms readiness.
     * Called by processClientCommand() for the matching slash command.
     * @throws IOException if the request cannot be written to the server
     */
    public void sendReady() throws IOException {
        sendAction(PayloadType.READY, null);
    }

    /**
     * Send this client's RESET intent; GameServer checks participant eligibility.
     * Called by processClientCommand() for the matching slash command.
     * @throws IOException if the request cannot be written to the server
     */
    private void sendReset() throws IOException {
        sendAction(PayloadType.RESET, null);
    }

    public void sendPick(String choice) throws IOException {
        //replace sendguess with sendpick
        sendAction(PayloadType.PICK, choice);
    }

    /**
     * Called during connection setup after both object streams are ready.
     * Bundles the chosen name as CLIENT_CONNECT so the server can register this client.
     *
     * @throws IOException if writing the connection request fails
     */
    private void sendConnectionData() throws IOException {
        ConnectionPayload payload = new ConnectionPayload();
        payload.setPayloadType(PayloadType.CLIENT_CONNECT);
        payload.setClientName(clientName);
        sendToServer(payload);
    }

    /**
     * Called by keyboard-input handling for text that is not a slash command.
     * Uses sendAction() to bundle a MESSAGE request.
     *
     * @param message the text entered by the user
     * @throws IOException if writing to the server fails
     */
    private void sendMessage(String message) throws IOException {
        sendAction(PayloadType.MESSAGE, message);
    }

    /**
     * Called by command handling for /reverse.
     * Sends a REVERSE request; the server performs the reversal.
     *
     * @param message the text following the command
     * @throws IOException if writing to the server fails
     */
    private void sendReverse(String message) throws IOException {
        sendAction(PayloadType.REVERSE, message);
    }

    /**
     * Called by command handling for /disconnect.
     * Sends a disconnect request without ending keyboard input, allowing reconnect.
     *
     * @throws IOException if writing the request fails
     */
    private void sendDisconnect() throws IOException {
        sendAction(PayloadType.DISCONNECT, null);
    }

    /**
     * Shared bundling method for simple chat and command requests.
     * Called by command handling and the action-specific send methods.
     *
     * @param type the action the server should process
     * @param message the action's text, or null when no text is needed
     * @throws IOException if writing the request fails
     */
    private void sendAction(PayloadType type, String message) throws IOException {
        Payload payload = new Payload();
        payload.setPayloadType(type);
        payload.setMessage(message);
        sendToServer(payload);
    }

    /**
     * Shared transport method called after a send method bundles a payload.
     * Serializes writes on the current connection; when disconnected, prints
     * connection guidance and returns without sending.
     *
     * @param payload the already bundled request
     * @throws IOException if writing to an established connection fails
     */
    private synchronized void sendToServer(Payload payload) throws IOException {
        if (!isConnected()) {
            LoggerUtil.INSTANCE.info("Not connected; use /connect <host>:<port>");
            return;
        }
        out.writeObject(payload);
        out.flush();
        out.reset();
    }

    private void listenToServer(Socket connection, ObjectInputStream input) {
        try (input) {
            while (!connection.isClosed()) {
                try {
                    Payload payload = (Payload) input.readObject();
                    synchronized (this) {
                        if (server == connection && !connection.isClosed()) {
                            processPayload(payload);
                        }
                    }
                } catch (ClassCastException e) {
                    LoggerUtil.INSTANCE.info("Ignoring an invalid server payload");
                }
            }
        } catch (IOException | ClassNotFoundException e) {
            if (!connection.isClosed()) {
                LoggerUtil.INSTANCE.info("Connection ended: " + e.getMessage());
            }
        } finally {
            // A finished old receiver cannot clear a subsequently opened connection.
            closeServerConnection(connection);
        }
    }

    //route each incoming payload to its process method
    private void processPayload(Payload payload) {
        if (Constants.LOG_PAYLOADS && payload != null && payload.getPayloadType()!=PayloadType.TIMER_SYNC) {
            LoggerUtil.INSTANCE.info(payload);
        }
        if (payload == null || payload.getPayloadType() == null) {
            LoggerUtil.INSTANCE.info("Ignoring an invalid server payload");
            return;
        }
        switch (payload.getPayloadType()) {
            case STATE_SYNC:
                StatePayload state=(StatePayload)payload;
                knownUsers.clear(); for(User u:state.users)knownUsers.put(u.getClientId(),u);
                emit(Project.Client.Interfaces.IRpsEvents.class,l->l.onSettings(state.creator,state.rps5,state.cooldown,state.required));
                break;
            case COOLDOWN_SYNC: emit(Project.Client.Interfaces.IRpsEvents.class,l->l.onCooldown(payload.getMessage())); break;
            case TIMER_SYNC: emit(Project.Client.Interfaces.IGameTimerEvents.class,l->l.onTimerChanged(((IntPayload)payload).getValue())); break;
            case SERVER_SYNC:
                processServerSync((UserListPayload) payload);
                break;
            case CLIENT_ID:
                processClientId((ConnectionPayload) payload);
                emit(Project.Client.Interfaces.IConnectionEvents.class,l->l.onConnectionChanged(true,clientName));
                break;
            case SERVER_JOIN:
                processServerJoin((ConnectionPayload) payload);
                break;
            case SERVER_LEAVE:
                processServerLeave(payload);
                break;
            case MESSAGE:
                processMessage(payload);
                message(payload.getMessage(),payload.getClientId()!=Constants.DEFAULT_CLIENT_ID);
                break;
            case REVERSE:
                processReverse(payload);
                message(payload.getMessage(),true);
                break;
            case GAME_PHASE_SYNC:
                processGamePhase(payload);
                emit(Project.Client.Interfaces.IGameFlowEvents.class,l->l.onPhaseChanged(Phase.valueOf(payload.getMessage())));
                break;
            case PLAYER_READY_STATUS:
                processPlayerReadyStatus((BoolPayload) payload);
                break;
            case PICK_CONFIRM:
                processPickConfirmation(payload);
                message("Your confirmed choice: "+payload.getMessage(),false);
                break;
            case PICK_STATUS:
                processPickStatus((BoolPayload) payload);
                break;
            // adding eliminitation case for rps
            case ELIMINATION_STATUS:
                processEliminationStatus((BoolPayload) payload);
                break;
            case POINTS:
                processPoints((PointsPayload) payload);
                break;
            case ROUND_SYNC:
                processRound((IntPayload) payload);
                emit(Project.Client.Interfaces.IGameFlowEvents.class,l->l.onRoundChanged(((IntPayload)payload).getValue()));
                break;
            case DISCONNECT:
                processDisconnect();
                break;
            default:
                break;
        }
        roster();
    }

    /**
     * Display the authoritative phase received by processPayload().
     * @param payload the public phase update
     */
    private void processGamePhase(Payload payload) {
        LoggerUtil.INSTANCE.info("Game phase: " + payload.getMessage());
    }

    /**
     * Apply the server's readiness update to the local User used by /users; sending /ready alone does not mark it ready.
     * @param payload the participant ID and authoritative readiness value
     */
    private void processPlayerReadyStatus(BoolPayload payload) {
        User user = knownUsers.get(payload.getClientId());
        if (user != null) {
            user.setReady(payload.getValue());
            LoggerUtil.INSTANCE.info(user.getDisplayName()
                    + (user.isReady() ? " ready" : " not ready"));
        }
    }

    /**cs57 updating the score to reflect what the server knows
     * @param payload the participant ID and authoritative total
     */
    private void processPoints(PointsPayload payload) {
        User user = knownUsers.get(payload.getClientId());
        if (user != null) {
            user.setPoints(payload.getPoints());
            LoggerUtil.INSTANCE.info(user.getDisplayName()
                    + " points: " + user.getPoints());
        }
    }

    /**
     * Called by processPayload() for SERVER_SYNC.
     * Adds the server's existing-user snapshot to the local map; later join and
     * leave events keep that map current.
     *
     * @param userList the user records received in the snapshot
     */
    private void processServerSync(UserListPayload userList) {
        for (User user : userList.getUsers()) {
            knownUsers.put(user.getClientId(), user);
        }
    }

    /**
     * Called by processPayload() for CLIENT_ID, the registration confirmation.
     * Records this client's server-assigned identity and displays it.
     *
     * @param confirmation the accepted name and assigned positive ID
     */
    private void processClientId(ConnectionPayload confirmation) {
        clientId = confirmation.getClientId();
        knownUsers.put(clientId, new User(clientId, confirmation.getClientName()));
        LoggerUtil.INSTANCE.info(TextFX.colorize(
                "Connected as " + confirmation.getClientName() + "#" + clientId, TextFX.Color.GREEN));
    }

    /**
     * Called by processPayload() for SERVER_JOIN.
     * Adds the new identity to the local map and displays the join notice.
     *
     * @param connection the identity of the user who joined
     */
    private void processServerJoin(ConnectionPayload connection) {
        User user = new User(connection.getClientId(), connection.getClientName());
        knownUsers.putIfAbsent(user.getClientId(), user);
        LoggerUtil.INSTANCE.info(TextFX.colorize(user.getDisplayName() + " joined", TextFX.Color.GREEN));
    }

    /**
     * Called by processPayload() for SERVER_LEAVE.
     * Removes the identity from the local map and reports it only if it was present.
     *
     * @param payload the ID of the user who left; the name is already stored locally
     */
    private void processServerLeave(Payload payload) {
        User user = knownUsers.remove(payload.getClientId());
        if (user != null) {
            LoggerUtil.INSTANCE.info(TextFX.colorize(user.getDisplayName() + " left", TextFX.Color.YELLOW));
        }
    }

    /**
     * Called by processPayload() to display a REVERSE response in cyan.
     * @param payload the completed reverse-command result
     */
    private void processReverse(Payload payload) {
        LoggerUtil.INSTANCE.info(TextFX.colorize(payload.getMessage(), TextFX.Color.CYAN));
    }

    /**
     * Called by processPayload() for MESSAGE responses.
     * Displays ordinary chat or a server-authored notice; reverse results have their own handler.
     *
     * @param payload the server message containing display text
     */
    private void processMessage(Payload payload) {
        String message = payload.getMessage();
        if (payload.getClientId() == Constants.DEFAULT_CLIENT_ID) {
            message = TextFX.colorize(message, TextFX.Color.CYAN);
        }
        LoggerUtil.INSTANCE.info(message);
    }

    /**
     * Called by processPayload() if the server sends a DISCONNECT response.
     * Closes this connection while leaving keyboard input available for reconnect.
     */
    private void processDisconnect() {
        closeServerConnection(server);
    }

    /** Close this socket and clear shared fields only if it is still current. */
    private synchronized void closeServerConnection(Socket connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (IOException e) {
            LoggerUtil.INSTANCE.info("Could not close connection: " + e.getMessage());
        }
        if (server == connection) {
            server = null;
            out = null;
            clientId = Constants.DEFAULT_CLIENT_ID;
            knownUsers.clear();
            emit(Project.Client.Interfaces.IConnectionEvents.class,l->l.onConnectionChanged(false,""));
            LoggerUtil.INSTANCE.info(TextFX.colorize("Disconnected", TextFX.Color.YELLOW));
        }
    }

    /** Read keyboard input until quit or end-of-input, then close the connection. */
    public void start() {
        try (Scanner input = new Scanner(System.in)) {
            while (isRunning && input.hasNextLine()) {
                try {
                    String text = input.nextLine();
                    if (!processClientCommand(text)) {
                        sendMessage(text);
                    }
                } catch (IOException e) {
                    LoggerUtil.INSTANCE.info("Send failed: " + e.getMessage());
                    closeServerConnection(server);
                }
            }
        } finally {
            closeServerConnection(server);
        }
    }

    public static void main(String[] args) {
        Client.INSTANCE.start();
    }


    /**cs57 12/15
     * Display the player's private choice 
     * @param payload the value returned on this owner's connection
     */
    private void processPickConfirmation(Payload payload) {
        LoggerUtil.INSTANCE.info("Your choice: " + payload.getMessage());
    }

    /**cs57 12/15 updates clients if player has made a choice without revealing the choice
     * @param payload the participant ID and submitted or timed-out flag
     */
    private void processPickStatus(BoolPayload payload) {
        User user = knownUsers.get(payload.getClientId());
        if (user != null) {
            user.setSubmitted(payload.getValue());
            LoggerUtil.INSTANCE.info(user.getDisplayName()
                    + (user.isSubmitted() ? " has chosen!" : " hasn't chosen yet..."));
        }
    }

    //cs57 updates player's elimination status
    private void processEliminationStatus(BoolPayload payload) {
        User user = knownUsers.get(payload.getClientId());

        if (user !=null) {
            user.setEliminated(payload.getValue());
            LoggerUtil.INSTANCE.info(user.getDisplayName() + (user.isEliminated() ? " is eliminated." : " is not eliminated."));
        }
    }

    /**
     * Display the server's public round number.
     * @param payload the authoritative current round
     */
    private void processRound(IntPayload payload) {
        LoggerUtil.INSTANCE.info("Round " + payload.getValue());
    }
}
