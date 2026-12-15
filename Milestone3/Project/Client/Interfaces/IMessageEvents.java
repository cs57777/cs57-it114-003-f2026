package Project.Client.Interfaces;

//cs57 12/15 messages delivered to the chat and game events views. 
public interface IMessageEvents extends IClientEvents {
    // deliver text to the chat transcript when showInChat is true, or to game events otherwise
    void onMessage(String message, boolean showInChat);
}