package SocketDemo;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;

/**
 * Reusable Chat Panel containing the chat history and message input UI.
 * Refactored to delegate network communication to the parent ClientChatter instance.
 */
public class ChatPanel extends JPanel {
    private final ClientChatter client;
    private final String sender;
    private final String receiver;

    private JTextArea txtMessages;
    private JTextArea txtMessage;
    private JButton btnSend;

    public ChatPanel(ClientChatter client, String sender, String receiver) {
        this.client = client;
        this.sender = sender;
        this.receiver = receiver;
        
        initComponents();
        txtMessages.append("[System]: Bắt đầu cuộc trò chuyện với " + receiver + ".");
    }

    private void initComponents() {
        this.setLayout(new BorderLayout(10, 10));
        this.setBorder(new EmptyBorder(10, 10, 10, 10));

        // 1. Message History (Top/Center)
        txtMessages = new JTextArea();
        txtMessages.setEditable(false);
        txtMessages.setLineWrap(true);
        txtMessages.setWrapStyleWord(true);
        txtMessages.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        txtMessages.setBackground(new Color(248, 249, 250)); // Light subtle gray background
        
        JScrollPane scrollMessages = new JScrollPane(txtMessages);
        scrollMessages.setBorder(BorderFactory.createTitledBorder(
            BorderFactory.createLineBorder(new Color(218, 220, 224)),
            "Cuộc hội thoại với " + receiver
        ));
        this.add(scrollMessages, BorderLayout.CENTER);

        // 2. Input and Action Panel (Bottom)
        JPanel panelMessage = new JPanel(new BorderLayout(8, 8));
        
        txtMessage = new JTextArea(3, 20);
        txtMessage.setLineWrap(true);
        txtMessage.setWrapStyleWord(true);
        txtMessage.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        
        JScrollPane scrollMessageInput = new JScrollPane(txtMessage);
        scrollMessageInput.setBorder(BorderFactory.createLineBorder(new Color(218, 220, 224)));
        panelMessage.add(scrollMessageInput, BorderLayout.CENTER);

        btnSend = new JButton("Gửi");
        btnSend.setFont(new Font("Segoe UI", Font.BOLD, 14));
        btnSend.setPreferredSize(new Dimension(80, 50));
        btnSend.setBackground(new Color(26, 115, 232)); // Google Blue
        btnSend.setForeground(Color.WHITE);
        btnSend.setFocusPainted(false);
        btnSend.setBorderPainted(false);
        
        panelMessage.add(btnSend, BorderLayout.EAST);
        
        // Add panelMessage to South
        this.add(panelMessage, BorderLayout.SOUTH);

        // 3. Event Listeners
        btnSend.addActionListener((ActionEvent e) -> sendMessage());

        // Send message on Enter, Shift+Enter for newline
        txtMessage.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    if (e.isShiftDown()) {
                        txtMessage.append("\n");
                    } else {
                        e.consume(); // Prevent default newline behavior
                        sendMessage();
                    }
                }
            }
        });
    }

    private void sendMessage() {
        String msg = txtMessage.getText().trim();
        if (msg.isEmpty()) {
            return;
        }

        // Delegate connection write to parent client chatter
        client.sendPrivateMessage(receiver, msg);

        // Update UI locally
        txtMessages.append("\n" + sender + ": " + msg);
        txtMessages.setCaretPosition(txtMessages.getDocument().getLength());

        // Clear text input
        txtMessage.setText("");
        txtMessage.requestFocusInWindow();
    }

    /**
     * Appends a message received from the server (sent by the peer client).
     */
    public void appendMessage(String from, String msg) {
        txtMessages.append("\n" + from + ": " + msg);
        txtMessages.setCaretPosition(txtMessages.getDocument().getLength());
    }
}
