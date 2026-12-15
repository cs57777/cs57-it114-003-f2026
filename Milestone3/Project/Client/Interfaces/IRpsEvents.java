package Project.Client.Interfaces;
/** cs57 12/15/2026: accepted RPS settings and owner-only cooldown. */
public interface IRpsEvents extends IClientEvents {void onSettings(long creator,boolean five,boolean cooldown,int required);void onCooldown(String choice);}
