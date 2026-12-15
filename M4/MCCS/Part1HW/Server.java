package M4.MCCS.Part1HW;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.Random;

/** Accepts connections and selects the recipients of each message. */
/** PLAN UCID: cs57 12/14/26 */
/** Perform the request. For flip, randomly select heads or tails and communicate the result with connected clients. For pm, find the recipient using their ID and send the message without boradcasting it to all clients. For shuffle, rearrange the text and communicate the results to all connected clients.*/

public class Server {

    private final ConcurrentHashMap<Long, ServerThread> connectedClients = new ConcurrentHashMap<>();
    private final List<ServerThread> disconnectedBuffer = new ArrayList<>();
    private volatile boolean isRunning = true;
    private volatile ServerSocket listener;

    /** Register resource cleanup for JVM shutdown. */
    public Server() {
        Runtime.getRuntime().addShutdownHook(new Thread(this::shutdown));
    }

    /** Accept connections and give each socket its own handler thread. */
    private void start(int port) {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            listener = serverSocket;
            System.out.println("Server listening on " + port);
            while (isRunning) {
                Socket client = serverSocket.accept();
                new ServerThread(client, this, this::onServerThreadInitialized).start();
            }
        } catch (IOException e) {
            if (isRunning) {
                System.out.println("Server error: " + e.getMessage());
            }
        } finally {
            shutdown();
        }
    }

    /** Stop acceptance and close current connections without holding the registry lock. */
    private void shutdown() {
        isRunning = false;
        try {
            if (listener != null) {
                listener.close();
            }
        } catch (IOException e) {
            System.out.println("Could not close listener: " + e.getMessage());
        }
        // Socket close does not wait for a handler's callback or hold the registry lock.
        for (ServerThread client : connectedClients.values()) {
            client.disconnect();
        }
    }

    /** Register a handler only after its object streams are ready. */
    private synchronized void onServerThreadInitialized(ServerThread client) {
        if (!client.isRunning()) {
            return;
        }
        connectedClients.put(client.getClientId(), client);
        broadcast(null, client.getDisplayName() + " connected");
    }

    /** Close this connection and queue one leave event on its first removal. */
    private void removeClient(ServerThread client) {
        client.disconnect();
        if (connectedClients.remove(client.getClientId(), client)) {
            disconnectedBuffer.add(client);
        }
    }

    /** Remove a disconnected client and send queued leave notices. */
    protected synchronized void handleDisconnect(ServerThread client) {
        removeClient(client);
        processDisconnectedBuffer();
    }

    /** Unicast the current ready-client list to the requester. */
    protected synchronized void handleGetUserList(ServerThread requester) {
        StringBuilder list = new StringBuilder("Connected users:\n");
        for (ServerThread client : connectedClients.values()) {
            list.append(client.getDisplayName());
            if (client == requester) {
                list.append(" (you)");
            }
            list.append("\n");
        }
        if (!requester.sendToClient(list.toString().stripTrailing())) {
            removeClient(requester);
            processDisconnectedBuffer();
        }
    }

    /** Broadcast a received chat message, including to its sender. */
    protected synchronized void handleMessage(ServerThread sender, String text) {
        broadcast(sender, text);
    }

    /** Reverse the requested text before broadcasting it. */
    protected synchronized void handleReverseText(ServerThread sender, String text) {
        broadcast(sender, new StringBuilder(text).reverse().toString());
    }

    protected synchronized void handleFlip(ServerThread sender) {
        Random random = new Random();
        String result;

        if (random.nextBoolean()) {
            result = "Heads";
        }
        else {result = "Tails";}
        
        broadcast(sender, result);
    }

    protected synchronized void handlePM(ServerThread sender, String text) {
        String[] parts = text.strip().split("\\s+", 2);
        if (parts.length<2 || parts[1].isBlank()) {
            sender.sendToClient("Use /pm <client ID> <message>");
            return;
        }
        try {
            long recipientID = Long.parseLong(parts[0]);
            String message = parts[1];

            ServerThread recipient = connectedClients.get(recipientID);
            if (recipient == null) {
                sender.sendToClient("User not found");
                return;
            }
            String formatted = "[Private] " + sender.getDisplayName() + ": " + message;
            if (!recipient.sendToClient(formatted)) {
                handleDisconnect(recipient);
                sender.sendToClient("Message unable to send");
            }
        }
        catch (NumberFormatException e) {
            sender.sendToClient("Invalid client ID");
        }
    }  
    
    protected synchronized void handleShuffle(ServerThread sender, String text) {
        char[] characters = text.toCharArray();
        Random random = new Random();
        for (int i = characters.length - 1; i>0; i--) {
            int j = random.nextInt(i+1);
            char temporary = characters[i];
            characters[i]=characters[j];
            characters[j] = temporary;
            
        }
        String shuffled = new String(characters);
        broadcast(sender, shuffled);

    }
    
    
    /** Label a message and send it to every ready handler. */
    private void broadcast(ServerThread sender, String message) {
        String label = sender == null ? "Server" : sender.getDisplayName();
        String formatted = label + ": " + message;
        sendOrDisconnect(recipient -> recipient.sendToClient(formatted));
    }

    /** Try each current recipient and queue failed connections for removal. */
    private void sendPass(Function<ServerThread, Boolean> sendAction) {
        for (ServerThread client : List.copyOf(connectedClients.values())) {
            if (!sendAction.apply(client)) {
                removeClient(client);
            }
        }
    }

    /** Complete a send pass before processing its disconnect notices. */
    private void sendOrDisconnect(Function<ServerThread, Boolean> sendAction) {
        sendPass(sendAction);
        processDisconnectedBuffer();
    }

    /** Drain leave notices without recursively broadcasting further failures. */
    private void processDisconnectedBuffer() {
        while (!disconnectedBuffer.isEmpty()) {
            ServerThread departed = disconnectedBuffer.remove(0);
            String notice = "Server: " + departed.getDisplayName() + " disconnected";
            System.out.println("Removed " + departed.getDisplayName());
            sendPass(recipient -> recipient.sendToClient(notice));
        }
    }

    /** Validate the optional port argument and start the server. */
    public static void main(String[] args) {
        int port = 3000;
        try {
            if (args.length > 0) {
                port = Integer.parseInt(args[0]);
            }
            if (port < 1 || port > 65535) {
                System.out.println("Port must be between 1 and 65535");
                return;
            }
        } catch (NumberFormatException e) {
            System.out.println("Port must be a whole number");
            return;
        }
        new Server().start(port);
    }
}
