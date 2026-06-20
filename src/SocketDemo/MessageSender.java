package SocketDemo;

/**
 * Interface to send private messages.
 * Implemented by both ClientChatter and ManagerChatter to allow reusing the ChatPanel component.
 */
public interface MessageSender {
    /**
     * Sends a message to a specific recipient.
     * @param recipient The name of the user receiving the message.
     * @param message The content of the message.
     */
    void sendMessage(String recipient, String message);
}
