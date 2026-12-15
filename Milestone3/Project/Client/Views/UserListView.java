package Project.Client.Views;
import Project.Client.Interfaces.IPlayerEvents;
import Project.Common.User;
import javax.swing.*;
import java.awt.*;
import java.util.List;
/** cs57 12/15/2026: score-sorted public roster. */
public class UserListView extends JPanel implements IPlayerEvents {
 private final DefaultListModel<User> rows=new DefaultListModel<>();
 public UserListView(){super(new BorderLayout());setBorder(BorderFactory.createTitledBorder("Players"));JList<User> list=new JList<>(rows);list.setCellRenderer((l,u,i,s,f)->{JLabel label=new JLabel(u.getDisplayName()+" | "+u.getPoints()+" pts | "+(u.isSpectator()?"Spectator":u.isEliminated()?"Eliminated":u.isAway()?"Away":u.isReady()?"Active":"Not ready")+" | "+(u.isSubmitted()?"Locked":"Not locked"));if(u.isAway())label.setForeground(Color.GRAY);return label;});add(new JScrollPane(list));setPreferredSize(new Dimension(290,200));}
 public void onPlayersChanged(long id,List<User> users){SwingUtilities.invokeLater(()->{rows.clear();rows.addAll(users);});}
}
