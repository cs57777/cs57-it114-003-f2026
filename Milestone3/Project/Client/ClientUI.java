package Project.Client;
import Project.Client.Views.*;
import Project.Client.Interfaces.*;
import Project.Common.Phase;
import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.util.concurrent.*;
/** cs57 12/15/2026: Swing coordinator using CardLayout and an ordered socket worker */
public class ClientUI extends JPanel implements IConnectionEvents {
 private final Client client=Client.INSTANCE; private final CardLayout layout=new CardLayout();
 private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r);t.setDaemon(true);return t;});
 private final ConnectionView connection=new ConnectionView(()->layout.show(this,"name"));
 private final UserDetailsView details=new UserDetailsView(()->layout.show(this,"connect"),this::connect);
 private final ChatView chat=new ChatView(SwingUtilities::invokeLater,s->send(()->client.sendChat(s)));
 private final GameEventsView events=new GameEventsView(SwingUtilities::invokeLater);
 private final UserListView users=new UserListView();
 private final GameView game=new GameView(()->send(client::sendReady),()->send(client::away),s->send(()->client.sendPick(s)),s->send(()->client.setting(s)));
 public ClientUI(){setLayout(layout);add(connection,"connect");add(details,"name");JPanel screen=new JPanel(new BorderLayout(6,6));screen.add(game,BorderLayout.NORTH);screen.add(users,BorderLayout.EAST);JPanel logs=new JPanel(new GridLayout(2,1));logs.add(events);logs.add(chat);screen.add(logs);JButton disconnect=new JButton("Disconnect");disconnect.addActionListener(e->worker.execute(client::disconnectClient));screen.add(disconnect,BorderLayout.SOUTH);add(screen,"game");for(IClientEvents l:new IClientEvents[]{this,chat,events,users,game})client.registerCallback(l);}
 private void connect(){String host=connection.getHost(),name=details.getUserName();int port;try{port=Integer.parseInt(connection.getPort());}catch(NumberFormatException e){details.showStatus("Invalid port",false);return;}details.showStatus("Connecting...",true);worker.execute(()->{try{if(!client.connectToServer(name,host,port))SwingUtilities.invokeLater(()->details.showStatus("Check host, port and name",false));}catch(IOException e){SwingUtilities.invokeLater(()->details.showStatus(e.getMessage(),false));}});}
 private interface Sending{void run()throws IOException;}
 private void send(Sending s){worker.execute(()->{try{s.run();}catch(IOException e){events.onMessage("Send failed: "+e.getMessage(),false);}});}
 public void onConnectionChanged(boolean connected,String name){SwingUtilities.invokeLater(()->{if(getTopLevelAncestor() instanceof JFrame f)f.setTitle("RPS - "+name);if(!connected){chat.clear();events.clear();users.onPlayersChanged(-1,java.util.List.of());game.onPhaseChanged(Phase.INACTIVE);details.showStatus("Enter a name",false);}layout.show(this,connected?"game":"connect");});}
 public static void main(String[] args){SwingUtilities.invokeLater(()->{JFrame f=new JFrame("Rock Paper Scissors");f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);f.setContentPane(new ClientUI());f.setSize(1000,650);f.setVisible(true);});}
}
