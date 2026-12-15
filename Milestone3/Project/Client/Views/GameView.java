package Project.Client.Views;
import Project.Client.Interfaces.*;
import Project.Common.*;
import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.function.Consumer;
/** cs57 12/15/26 phase-driven RPS controls, updated only from accepted state. */
public class GameView extends JPanel implements IPlayerEvents, IGameFlowEvents, IRpsEvents {
 private final CardLayout layout=new CardLayout(); private final JPanel cards=new JPanel(layout);
 private final JLabel status=new JLabel(), count=new JLabel(), owner=new JLabel(), role=new JLabel();
 private final JButton ready=new JButton("Ready"), away=new JButton("Go away");
 private final JCheckBox five=new JCheckBox("RPS-5"), cooldown=new JCheckBox("Choice cooldown");
 private final String[] codes={"r","p","s","l","k"}, names={"Rock","Paper","Scissors","Lizard","Spock"};
 private final JButton[] picks=new JButton[5]; private Phase phase=Phase.INACTIVE; private int round, required=2; private long id=-1, creator=-1; private List<User> users=List.of(); private String blocked; private boolean fiveOn,cooldownOn;
 public GameView(Runnable markReady, Runnable toggleAway, Consumer<String> pick, Consumer<String> setting){
  super(new BorderLayout());setBorder(BorderFactory.createTitledBorder("Rock Paper Scissors"));
  JPanel top=new JPanel(new GridLayout(0,1));top.add(status);top.add(owner);top.add(role); JPanel settings=new JPanel();settings.add(five);settings.add(cooldown);settings.add(away);top.add(settings);add(top,BorderLayout.NORTH);
  JPanel setup=new JPanel();setup.add(ready);setup.add(count);cards.add(setup,"ready"); JPanel play=new JPanel();for(int i=0;i<5;i++){String code=codes[i];picks[i]=new JButton(names[i]);picks[i].addActionListener(e->pick.accept(code));play.add(picks[i]);}cards.add(play,"play");add(cards);
  ready.addActionListener(e->markReady.run());away.addActionListener(e->toggleAway.run());five.addActionListener(e-> {five.setSelected(fiveOn);setting.accept("five");});cooldown.addActionListener(e->{cooldown.setSelected(cooldownOn);setting.accept("cooldown");});refresh();
 }
 //update widgets on EDT using detached roster records
 public void onPlayersChanged(long id,List<User> users){SwingUtilities.invokeLater(()->{this.id=id;this.users=users;refresh();});}
 public void onPhaseChanged(Phase p){SwingUtilities.invokeLater(()->{phase=p;if(p==Phase.INACTIVE){round=0;blocked=null;}refresh();});}
 public void onRoundChanged(int n){SwingUtilities.invokeLater(()->{round=n;refresh();});}
 public void onSettings(long c,boolean f,boolean cd,int r){SwingUtilities.invokeLater(()->{creator=c;fiveOn=f;cooldownOn=cd;required=r;refresh();});}
 public void onCooldown(String c){SwingUtilities.invokeLater(()->{blocked=c;refresh();});}
 private void refresh(){User me=users.stream().filter(u->u.getClientId()==id).findFirst().orElse(null);boolean setup=phase==Phase.INACTIVE||phase==Phase.READY;layout.show(cards,setup?"ready":"play");status.setText("Phase: "+phase+" | Round: "+round);count.setText(users.stream().filter(User::isReady).filter(u->!u.isAway()).count()+" / "+users.stream().filter(u->!u.isAway()&&!u.isSpectator()).count()+" ready (min "+required+")");owner.setText("Creator: "+users.stream().filter(u->u.getClientId()==creator).map(User::getDisplayName).findFirst().orElse("none"));five.setSelected(fiveOn);cooldown.setSelected(cooldownOn);five.setEnabled(phase==Phase.READY&&id==creator);cooldown.setEnabled(five.isEnabled());ready.setEnabled(setup&&me!=null&&!me.isReady()&&!me.isAway()&&!me.isSpectator());away.setEnabled(me!=null&&!me.isSpectator());away.setText(me!=null&&me.isAway()?"Return":"Go away");role.setText(me==null?"":me.isSpectator()?"Spectating — spectator chat":me.isAway()?"Away":me.isEliminated()?"Eliminated":me.isSkipped()?"Waiting for next round":me.isSubmitted()?"Choice locked":" ");boolean can=phase==Phase.IN_PROGRESS&&me!=null&&me.isReady()&&!me.isAway()&&!me.isSkipped()&&!me.isEliminated()&&!me.isSubmitted()&&!me.isSpectator();for(int i=0;i<5;i++){picks[i].setVisible(i<3||fiveOn);picks[i].setEnabled(can&&(i<3||fiveOn)&&!(cooldownOn&&codes[i].equals(blocked)));}}
}
