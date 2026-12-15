package Project.Common;
/** cs57 12/16 authoritative settings and public roster snapshot. */
public class StatePayload extends Payload {
 public long creator; public boolean rps5, cooldown; public int required=2;
 public java.util.List<User> users;
}
