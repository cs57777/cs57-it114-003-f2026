package Project.Client.Views;

import Project.Client.Interfaces.*;
import Project.Common.Phase;
import javax.swing.*;
import java.awt.BorderLayout;
import java.util.function.Consumer;

/** cs57 12/15/2026: display server game messages and remaining time. */
public final class GameEventsView extends JPanel implements IMessageEvents, IGameFlowEvents, IGameTimerEvents {
    private final Consumer<Runnable> updateView;
    private final JTextArea messages = new JTextArea();
    private final JLabel time = new JLabel("Time: --");
    private long deadline;
    private final Timer timer = new Timer(250, e -> refresh());

    /** Build the game log and countdown. */
    public GameEventsView(Consumer<Runnable> updateView) {
        super(new BorderLayout());
        this.updateView = updateView;
        setBorder(BorderFactory.createTitledBorder("Game Events"));
        messages.setEditable(false);
        messages.setLineWrap(true);
        add(time, BorderLayout.NORTH);
        add(new JScrollPane(messages));
    }

    /** Display only game messages. */
    public void onMessage(String message, boolean chat) {
        if (!chat) updateView.accept(() -> {
            messages.append(message + "\n");
            messages.setCaretPosition(messages.getDocument().getLength());
        });
    }

    /** Stop the countdown outside timed phases. */
    public void onPhaseChanged(Phase phase) {
        if (phase == Phase.INACTIVE || phase == Phase.EVALUATION)
            updateView.accept(() -> showTime(0));
    }

    /** Synchronize the visual timer with the server. */
    public void onTimerChanged(int millis) {
        updateView.accept(() -> showTime(millis));
    }

    /** Start or clear the local display timer. */
    private void showTime(int millis) {
        deadline = millis > 0 ? System.nanoTime() + millis * 1_000_000L : 0;
        if (millis > 0) timer.start(); else timer.stop();
        refresh();
    }

    /** Update the countdown label without changing server state. */
    private void refresh() {
        long seconds = Math.max(0, (deadline - System.nanoTime() + 999_999_999L) / 1_000_000_000L);
        time.setText(deadline == 0 ? "Time: --" : "Time: " + seconds + "s");
        if (seconds == 0) timer.stop();
    }

    /** Clear the view on disconnect. */
    public void clear() { messages.setText(""); showTime(0); }
}
