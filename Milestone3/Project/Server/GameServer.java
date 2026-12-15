package Project.Server;

import Project.Common.*;
import Project.Exceptions.IT114CustomException;
import Project.Exceptions.SessionNotInProgressException;
import Project.Exceptions.NotParticipantException;
import Project.Exceptions.AlreadySubmittedException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;
import java.util.List;
import java.util.ArrayList;

/**
 * Owns the small ready-check session. All methods run while holding Server's
 * monitor, including timer callbacks, so a request cannot race a deadline.
 */
final class GameServer {

    private static final long READY_MS = 30_000L;

    private static final long ROUND_MS = 30_000L;

    private final Timer timer = new Timer(true);

    private final Map<Long, User> players = new LinkedHashMap<>();

    private Phase phase = Phase.INACTIVE;

    private TimerTask activeDeadline;

    private int roundNumber;
    
    //cs57 check whether players can submit a choice
    private boolean choosing;
    // cs57 12/15/26 creator settings, round deadline and participation.
    private long creator=-1, deadline;
    private boolean five, cooldown;
    void publish(){ Server.INSTANCE.sendGameAction(r -> r.sendState(creator,five,cooldown,Server.INSTANCE.users())); }
    void onJoin(User u){ if(phase==Phase.IN_PROGRESS || phase==Phase.EVALUATION){u.setSpectator(true); notice(u.getDisplayName()+" joined as spectator");} }
    private void notice(String s){Server.INSTANCE.sendGameAction(r->r.sendMessage(Constants.DEFAULT_CLIENT_ID,s));}
    private void reply(User u,String s){Server.INSTANCE.sendTo(u.getClientId(),r->r.sendMessage(Constants.DEFAULT_CLIENT_ID,s));}
    /** Apply creator-only settings and away intents, never trusting client identity fields. */
    void extension(User u, PayloadType type, String value){
        if(type==PayloadType.SETTINGS){
            if(phase!=Phase.READY || u.getClientId()!=creator){reply(u,"Only the creator can change settings during ready check");return;}
            if("five".equals(value)) five=!five; else if("cooldown".equals(value)) cooldown=!cooldown; else return;
            notice("Settings: RPS-5="+five+", cooldown="+cooldown); publish(); return;
        }
        if(u.isSpectator()){reply(u,"Spectators cannot change participation until next session");return;}
        u.setAway(!u.isAway());
        if(u.isAway() && phase==Phase.IN_PROGRESS && players.containsKey(u.getClientId())) u.setSkipped(true);
        notice(u.getDisplayName()+(u.isAway()?" is away":" returned")); publish();
        if(phase==Phase.IN_PROGRESS && allPicked()) onRoundEnd();
    }
    private boolean eligible(User u){return !u.isEliminated() && !u.isAway() && !u.isSkipped();}


    /**
     * Reject game actions outside an active session before they can change game state.
     * @throws SessionNotInProgressException when the session is not in progress
     */
    private void checkSessionInProgress() throws SessionNotInProgressException {
        if (phase != Phase.IN_PROGRESS) {
            throw new SessionNotInProgressException();
        }
    }

    /**
     * Reject spectators so only participants from the current ready check can act.
     * @param sender the requesting user
     * @throws NotParticipantException when the user is a spectator
     */
    private void checkIsParticipant(User sender) throws NotParticipantException {
        if (!players.containsKey(sender.getClientId())) {
            throw new NotParticipantException();
        }
    }

    /**
     * Reject repeated actions to enforce the current one-action-per-round rule.
     * @param sender the requesting participant
     * @throws AlreadySubmittedException when the participant already acted
     */
    private void checkNotSubmitted(User sender) throws AlreadySubmittedException {
        if (sender.isSubmitted()) {
            throw new AlreadySubmittedException();
        }
    }

    //cs57 replace with method that checks whther submitted choice is valid
    private boolean checkChoice(String choice) {
        return "r".equals(choice) || "p".equals(choice) || "s".equals(choice) || (five && ("l".equals(choice)||"k".equals(choice)));    
    }

    /** Apply a READY request forwarded by Server. A newcomer during play waits for the next session.
     *
     * @param sender the requesting user
     */
    void handleReady(User sender) {
        if (phase == Phase.IN_PROGRESS || phase == Phase.EVALUATION || sender.isAway() || sender.isSpectator()) {
            Server.INSTANCE.sendTo(sender.getClientId(), recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, "Wait for the next ready check"));
            return;
        }
        if (players.containsKey(sender.getClientId())) {
            Server.INSTANCE.sendTo(sender.getClientId(), recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, "You are already marked ready"));
            return;
        }
        sender.setReady(true);
        players.put(sender.getClientId(), sender);
        if (phase == Phase.INACTIVE) {
            phase = Phase.READY;
            creator=sender.getClientId();
            notice(sender.getDisplayName()+" is session creator");
            Server.INSTANCE.sendGameAction(recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, "Ready check started; type /ready within " + ((READY_MS + 999) / 1000) + " seconds"));
            Server.INSTANCE.sendGameAction(recipient -> recipient.sendGamePhase(phase));
            schedule(READY_MS);
        }
        Server.INSTANCE.sendGameAction(recipient -> recipient.sendReadyStatus(sender.getClientId(), true));
        publish();
    }

    //cs57 records active player's choice if valid, sends message accordingly

    void handlePick(User sender, String choice) {
        try {
            checkSessionInProgress();
            checkIsParticipant(sender);

            if (!eligible(sender)) {
                Server.INSTANCE.sendTo(sender.getClientId(), recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, "You are eliminated!"));
                return;
            }
            if (!choosing) {
                Server.INSTANCE.sendTo(sender.getClientId(), recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, "You can no longer choose."));
                return;
            }

            checkNotSubmitted(sender);
            if (!checkChoice(choice)) {
                Server.INSTANCE.sendTo(sender.getClientId(), recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, "Use /pick <r p s>!"));
                return;
            }

            if(cooldown && choice.equals(sender.getPreviousChoice())){reply(sender,"Choice blocked by cooldown");return;}
            sender.setChoice(choice);
            notice(sender.getDisplayName()+" locked in a choice");
            sender.setSubmitted(true);

            Server.INSTANCE.sendTo(sender.getClientId(), recipient -> recipient.sendPickConfirmation(choice));
            Server.INSTANCE.sendGameAction(recipient -> recipient.sendPickStatus(sender.getClientId(), true));

            if (allPicked()) {onRoundEnd();}
                   
        }

        catch (IT114CustomException exception) {
            Server.INSTANCE.sendTo(sender.getClientId(), recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, exception.getMessage()));
                return;
        }
    }

    /** Apply a RESET request forwarded by Server; only an active participant may restart readiness.
     *
     * @param sender the requesting user
     */
    void handleReset(User sender) {
        if (!players.containsKey(sender.getClientId()) || sender.isSpectator() || sender.isAway()) {
            Server.INSTANCE.sendTo(sender.getClientId(), recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, "Only an active participant can reset"));
            return;
        }
        resetSession("Session reset; type /ready to join again");
    }


    /**
     * Advance the current phase when its active deadline fires. A canceled callback
     * can already be waiting for that monitor and must then be ignored.
     *
     * @param fired the TimerTask invoking this callback
     */
    void onTimer(TimerTask fired) {
        if (fired != activeDeadline) {
            return;
        }
        activeDeadline = null;
        switch (phase) {
            case READY:
                onReadyExpire();
                break;
            case IN_PROGRESS:
                onRoundEnd();
                break;
            case INACTIVE:
                break;
        }
    }

    //handle expiration of the ready window after onTimer validates its task. */
    private void onReadyExpire() {
        if (players.values().stream().filter(u->!u.isAway()).count() < 2) {
            resetSession("At least two ready players are needed");
        } else {
            onSessionStart();
        }
    }

    //cs57 initiallizing the partipants of the game and starting the first round
    private void onSessionStart() {
        roundNumber = 0;
        for(User u:Server.INSTANCE.users()) u.setSpectator(!players.containsKey(u.getClientId()));
        for (User player : players.values()) {
            player.setPoints(0);
            player.setEliminated(false);

            Server.INSTANCE.sendGameAction(recipient -> recipient.sendPoints(player.getClientId(), player.getPoints()));
            Server.INSTANCE.sendGameAction(recipient -> recipient.sendEliminationStatus(player.getClientId(), false));

        }
        onRoundStart();
    }

    /** Update game state after Server removes a participant; advance or reset when needed.
     *
     * @param client the disconnected user
     */
    void onClientLeft(User client) {
        if (players.remove(client.getClientId()) == null) {
            return;
        }
        if(client.getClientId()==creator){creator=players.keySet().stream().findFirst().orElse(-1L); publish();}
        client.setChoice(null);
        client.setReady(false);
        client.setSubmitted(false);
        client.setPoints(0);
        client.setEliminated(false);

        Server.INSTANCE.sendGameAction(recipient -> recipient.sendReadyStatus(client.getClientId(), false));
        if (players.isEmpty()) {
            resetSession("Session ended because all players left");
        } else if (phase == Phase.IN_PROGRESS) {
            if (getRemainingPlayers().size() <=1) {
                onSessionEnd();
            }
            else if (allPicked()) {
            onRoundEnd(); 
            }
        }
    }

    /** Replay round and public state; only its owner receives a submitted guess.
     *
     * Uses the same ServerThread send methods as live updates to catch this one
     * client up with authoritative state. Sync selects current values and recipients.
     * Send methods bundle those values for transmission.
     *
     * @param recipientId the newly registered connection
     */
    void syncTo(long recipientId) {
        Server.INSTANCE.sendTo(recipientId, recipient -> recipient.sendGamePhase(phase));

        Server.INSTANCE.sendTo(recipientId,r->r.sendTimer((int)Math.max(0,deadline-System.currentTimeMillis())));
        if (roundNumber > 0) {
            Server.INSTANCE.sendTo(recipientId, recipient -> recipient.sendRound(roundNumber));
        }
        for (long id : players.keySet()) {
            //add players
            User player = players.get(id);
            
            Server.INSTANCE.sendTo(recipientId, recipient -> recipient.sendReadyStatus(id, true));
            Server.INSTANCE.sendTo(recipientId, recipient -> recipient.sendPickStatus(id, player.isSubmitted()));
            Server.INSTANCE.sendTo(recipientId, recipient -> recipient.sendPoints(id, player.getPoints()));
            Server.INSTANCE.sendTo(recipientId, recipient -> recipient.sendEliminationStatus(id, player.isEliminated()));

            if (id == recipientId && player.isSubmitted() && choosing && !player.isEliminated()) {
                Server.INSTANCE.sendTo(recipientId, recipient -> recipient.sendPickConfirmation(player.getChoice()));
            }
        }
    }

    //clears any active players' choices and restarts the choosing 
    private void onRoundStart() {
        roundNumber++;
        for (Map.Entry<Long, User> entry : players.entrySet()) {
            User player = entry.getValue();
            if (player.isEliminated()) {
                continue;
            }

            player.setPreviousChoice(player.getChoice());
            player.setSkipped(player.isAway());
            player.setSubmitted(false);
            player.setChoice(null);
            Server.INSTANCE.sendTo(player.getClientId(),r->r.sendCooldown(cooldown?player.getPreviousChoice():null));

            Server.INSTANCE.sendGameAction(recipient->recipient.sendPickStatus(entry.getKey(), false));
          
        }

        choosing = true;
        phase = Phase.IN_PROGRESS;
        Server.INSTANCE.sendGameAction(recipient -> recipient.sendGamePhase(phase));
        Server.INSTANCE.sendGameAction(recipient -> recipient.sendRound(roundNumber));
        Server.INSTANCE.sendGameAction(recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, "Players have " + ((ROUND_MS + 999) / 1000) + " seconds to choose " + (five ? "r/p/s/l/k" : "r/p/s")));
        schedule(ROUND_MS);
        publish();
    }

    //cs57 12/15 determines which choice is the winner between first and second
    private String choiceName(String c){return switch(c){case "r"->"Rock";case "p"->"Paper";case "s"->"Scissors";case "l"->"Lizard";case "k"->"Spock";default->c;};}
    private boolean beats(String first, String second) {
        return switch(first){case "r" -> "sl".contains(second); case "p" -> "rk".contains(second); case "s" -> "pl".contains(second); case "l" -> "pk".contains(second); case "k" -> "rs".contains(second); default -> false;};

    }

    //cs57 12/15 rewards the winner with 1 point, broadcasts current point total
    private void awardPoint(User player) {
        player.setPoints(player.getPoints() + 1);
        Server.INSTANCE.sendGameAction(recipient->recipient.sendPoints(player.getClientId(),player.getPoints()));
    }

    //cs57 12/15 eliminate a player if they lost, broadcast elimination
    private void eliminatePlayer(User player) {
        player.setEliminated(true);

        Server.INSTANCE.sendGameAction(recipient->recipient.sendEliminationStatus(player.getClientId(),true));
        Server.INSTANCE.sendGameAction(recipient->recipient.sendMessage(Constants.DEFAULT_CLIENT_ID,player.getDisplayName() + " has been eliminated!"));

    } 

    //see which players are still in the game for the next round, store in an arraylist so it can be indexed
    private List<User> getRemainingPlayers() {
        List<User> remaining = new ArrayList<>();
        for (User player: players.values()) {
            if (!player.isEliminated()) {
                remaining.add(player);
            }
        }
        return remaining;
    }
    //cs57 12/15 evaluate at the end of the round - points, eliminations, next round
    private void onRoundEnd() {
        if (phase != Phase.IN_PROGRESS || !choosing) {
            return;
        }

        cancelDeadline();
        choosing = false;
        phase = Phase.EVALUATION;
        Server.INSTANCE.sendGameAction(recipient -> recipient.sendGamePhase(phase));

        //eliminate players who did not choose during the round
        for (User player : getRemainingPlayers()) {
            if (eligible(player) && !player.isSubmitted()) {
                eliminatePlayer(player);
            }
        }

        //remaining players
        List<User> remaining = getRemainingPlayers().stream().filter(this::eligible).toList();
        List<User> toEliminate = new ArrayList<>();

        //each game
        if (remaining.size() >1) {
            for (int i=0; i<remaining.size(); i++) {
                User attacker = remaining.get(i);
                User defender = remaining.get((i+1) % remaining.size());

                String attack = attacker.getChoice();
                String defense = defender.getChoice();

                String result;

                if (beats(attack, defense)) {
                    awardPoint(attacker);
                    toEliminate.add(defender);

                    result = attacker.getDisplayName() + " wins the attack! (+1 Point). " + defender.getDisplayName() + " is now eliminated.";

                }
                else if (beats(defense,attack)) {
                    awardPoint(defender);
                    result = defender.getDisplayName() + " wins the defense! (+1 Point). ";
                }
                else {
                    result = "It's a tie! (+0 points).";
            }
                //revealing both player's choices before seeing who won
                String message = attacker.getDisplayName() + " (" + choiceName(attack) + ") vs " + defender.getDisplayName() + " (" + choiceName(defense) + "): " + result;
                Server.INSTANCE.sendGameAction(recipient->recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, message));
            }
        }
            //eliminating after the match
        for (User player : toEliminate) {
            eliminatePlayer(player);
        }

            //check if another round will happen
        if (getRemainingPlayers().size() <=1) {
            onSessionEnd();
        }
        else {
            onRoundStart();
        }
            
    }
    

    /** Announce players who reached the score goal, including ties, before clearing the session. */
    //announcing the winner or if it was a tie and displaying the score board
    private void onSessionEnd() {
        List<User> remaining = getRemainingPlayers();
        if (remaining.size() == 1) {
            User winner = remaining.get(0);
            Server.INSTANCE.sendGameAction(recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, "Winner: "+ winner.getDisplayName()));
        }
        else {
            Server.INSTANCE.sendGameAction(recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, "Game ended in a tie :)"));

        }
        List<User> scoreboard = new ArrayList<>(players.values());
        scoreboard.sort(java.util.Comparator.comparingInt(User::getPoints).reversed().thenComparingLong(User::getClientId));
        Server.INSTANCE.sendGameAction(recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, "Final scoreboard: "));

        for (User player : scoreboard) {
            Server.INSTANCE.sendGameAction(recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, player.getDisplayName()+": "+player.getPoints()+" points"));
            
        }

        resetSession("Game over! Type /ready to start game again.");



    }

    /** 12/15 cs57 resets the game and score, resets players for another round
     *
     * @param message the reason broadcast to all connected users
     */
    private void resetSession(String message) {
        cancelDeadline();
        choosing = false;
        for (User user : players.values()) {
            user.setReady(false);
            user.setSubmitted(false);
            user.setChoice(null);
            user.setPoints(0);
            user.setEliminated(false);

            Server.INSTANCE.sendGameAction(recipient -> recipient.sendReadyStatus(user.getClientId(), false));
            Server.INSTANCE.sendGameAction(recipient -> recipient.sendPickStatus(user.getClientId(), false));
            Server.INSTANCE.sendGameAction(recipient -> recipient.sendPoints(user.getClientId(), 0));
            Server.INSTANCE.sendGameAction(recipient -> recipient.sendEliminationStatus(user.getClientId(), false));

        }

        players.clear();
        creator=-1; five=false; cooldown=false;
        for(User u:Server.INSTANCE.users()){u.setSpectator(false);u.setSkipped(false);u.setPreviousChoice(null);}
        publish();
        roundNumber = 0;
        phase = Phase.INACTIVE;
        Server.INSTANCE.sendGameAction(recipient -> recipient.sendGamePhase(phase));
        Server.INSTANCE.sendGameAction(recipient -> recipient.sendRound(roundNumber));
        Server.INSTANCE.sendGameAction(recipient -> recipient.sendMessage(Constants.DEFAULT_CLIENT_ID, message));
    }

    /**cs57
     * Check whether all players not eliminated have chosen. change from allguessed to allpicked
     *
     * @return true when every remaining participant has acted
     */
    private boolean allPicked() {
        for (User player : players.values()) {
            if (eligible(player) && !player.isSubmitted()) {
                return false;
            }
        }
        return true;
    }

    /** Cancel the active deadline before a reset or phase/turn replacement. */
    private void cancelDeadline() {
        deadline=0;
        Server.INSTANCE.sendGameAction(r->r.sendTimer(0));
        if (activeDeadline != null) {
            activeDeadline.cancel();
            activeDeadline = null;
        }
    }

    /**
     * Replace the deadline. Its callback holds the same Server lock as client actions
     * and finishes departure cleanup after the game event.
     *
     * @param delayMs milliseconds until the deadline
     */
    private void schedule(long delayMs) {
        cancelDeadline();
        activeDeadline = new TimerTask() {
            @Override
            public void run() {
                synchronized (Server.INSTANCE) {
                    try {
                        onTimer(this);
                    } finally {
                        Server.INSTANCE.processDisconnectedBuffer();
                    }
                }
            }
        };
        deadline=System.currentTimeMillis()+delayMs;
        timer.schedule(activeDeadline, delayMs);
        Server.INSTANCE.sendGameAction(r->r.sendTimer((int)delayMs));
    }
}
