package Project.Common;

/**
 * Public identity and session progress for one connected user.
 * ServerThread holds this record; Server uses it for recipients and user lists.
 * Payloads may carry the record between Client and ServerThread.
 */
public class User implements java.io.Serializable {
    private final long clientId;
    private final String clientName;
    private volatile boolean ready;
    private volatile boolean submitted;
    private volatile int points;
    private transient String choice;
    private volatile boolean eliminated;
    // cs57 12/15/26 participation and private cooldown state
    private boolean away, spectator, skipped;
    private transient String previousChoice;
    public boolean isAway(){return away;}
    public void setAway(boolean v){away=v;}
    public boolean isSpectator(){return spectator;}
    public void setSpectator(boolean v){spectator=v;}
    public boolean isSkipped(){return skipped;}
    public void setSkipped(boolean v){skipped=v;}
    public String getPreviousChoice(){return previousChoice;}
    public void setPreviousChoice(String v){previousChoice=v;}


    public User(long clientId, String clientName) {
        this.clientId = clientId;
        this.clientName = clientName;
    }

    public long getClientId() {
        return clientId;
    }

    public String getClientName() {
        return clientName;
    }

    public String getDisplayName() {
        return (clientName == null ? "Client" : clientName) + "#" + clientId;
    }

    /** The server sets this state; clients retain the received copy for display. */
    public boolean isReady() {
        return ready;
    }

    /**
     * Set authoritative readiness on the server or apply its update on a client.
     * @param ready whether this user joined the ready window
     */
    public void setReady(boolean ready) {
        this.ready = ready;
    }

        /**
     * Report public action completion without exposing a private guess.
     * @return true after a valid submission or individual-turn timeout
     */
    public boolean isSubmitted() {
        return submitted;
    }

    /**
     * Record public action completion on the server or apply its update on a client.
     * @param submitted whether this user has acted this round
     */
    public void setSubmitted(boolean submitted) {
        this.submitted = submitted;
    }

        /**
     * Report the public total calculated by GameServer.
     * @return this participant's current session points
     */
    public int getPoints() {
        return points;
    }

    /**
     * Set GameServer's total on the server or apply a public score update on a client.
     * @param points this participant's current session total
     */
    public void setPoints(int points) {
        this.points = points;
    }

    //cs57 12/14 returns the player's current choice
    public String getChoice() {
    return choice;
    }

    /** stores or clears the player's choice */
    public void setChoice(String choice) {
        this.choice = choice;
    }

    /** returns whether the player is eliminated */
    public boolean isEliminated() {
        return eliminated;
    }
    //updates the player's elimination status
    public void setEliminated(boolean eliminated) {
        this.eliminated = eliminated;
    }

    @Override
    public String toString() {
        return getDisplayName();
    }
}
