package SocketDemo;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Central GUI Server program for Manager Chatter.
 * Acts as the Server (Manager) which can both monitor logs and chat with individual clients.
 * Implements MessageSender to support sending messages via ChatPanel.
 */
public class ManagerChatter extends JFrame implements MessageSender {
    private JTextField txtPort;
    private JButton btnToggleServer;
    private JLabel lblStatus;
    
    private JTextArea txtLog;
    private JList<String> listOnlineUsers;
    private DefaultListModel<String> listModel;
    private JTabbedPane tabbedPane;

    private ServerSocket serverSocket;
    private Thread serverThread;
    private boolean isRunning = false;

    // Thread-safe map of active client handlers
    private final ConcurrentHashMap<String, ClientHandler> clients = new ConcurrentHashMap<>();
    
    // Map of active chat panels open on the server
    private final ConcurrentHashMap<String, ChatPanel> openChats = new ConcurrentHashMap<>();

    public ManagerChatter() {
        super("Manager Chatter (Server & Chat Console)");
        initComponents();
        setSize(850, 550);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
    }

    private void initComponents() {
        this.setLayout(new BorderLayout(5, 5));

        // 1. Control Panel (North)
        JPanel panelHeader = new JPanel(new GridBagLayout());
        panelHeader.setBorder(new EmptyBorder(10, 10, 10, 10));
        panelHeader.setBackground(new Color(241, 243, 244));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);

        gbc.gridx = 0; gbc.gridy = 0; gbc.anchor = GridBagConstraints.WEST;
        JLabel lblPort = new JLabel("Cổng (Port):");
        lblPort.setFont(new Font("Segoe UI", Font.BOLD, 12));
        panelHeader.add(lblPort, gbc);

        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 0.2;
        txtPort = new JTextField("12345");
        txtPort.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        panelHeader.add(txtPort, gbc);

        gbc.gridx = 2; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0.0;
        btnToggleServer = new JButton("Khởi động Server");
        btnToggleServer.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnToggleServer.setBackground(new Color(52, 168, 83)); // Green
        btnToggleServer.setForeground(Color.WHITE);
        btnToggleServer.setFocusPainted(false);
        panelHeader.add(btnToggleServer, gbc);

        gbc.gridx = 3; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 0.8;
        lblStatus = new JLabel("Trạng thái: Máy chủ ngoại tuyến");
        lblStatus.setFont(new Font("Segoe UI", Font.ITALIC, 12));
        lblStatus.setForeground(Color.GRAY);
        panelHeader.add(lblStatus, gbc);

        this.add(panelHeader, BorderLayout.NORTH);

        // 2. Tabbed Panel (Center-Left) & Online List (Right)
        tabbedPane = new JTabbedPane();
        tabbedPane.setFont(new Font("Segoe UI", Font.PLAIN, 12));

        // Setup the persistent dark Server Log console tab
        txtLog = new JTextArea();
        txtLog.setEditable(false);
        txtLog.setFont(new Font("Consolas", Font.PLAIN, 12));
        txtLog.setBackground(new Color(33, 33, 33)); // Dark theme
        txtLog.setForeground(new Color(139, 233, 253)); // Soft cyan text
        JScrollPane scrollLog = new JScrollPane(txtLog);
        scrollLog.getViewport().setBackground(new Color(33, 33, 33));
        
        tabbedPane.addTab("Nhật ký hệ thống", scrollLog);

        // Online Users List (Right Panel)
        listModel = new DefaultListModel<>();
        listOnlineUsers = new JList<>(listModel);
        listOnlineUsers.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        listOnlineUsers.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane scrollOnline = new JScrollPane(listOnlineUsers);
        scrollOnline.setBorder(BorderFactory.createTitledBorder("Nhân viên online"));
        scrollOnline.setPreferredSize(new Dimension(200, 0));

        // Double-click on client to start chatting with them
        listOnlineUsers.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    String selectedUser = listOnlineUsers.getSelectedValue();
                    if (selectedUser != null && !selectedUser.isEmpty()) {
                        openChatWith(selectedUser);
                    }
                }
            }
        });

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tabbedPane, scrollOnline);
        splitPane.setDividerLocation(600);
        splitPane.setResizeWeight(0.85);
        this.add(splitPane, BorderLayout.CENTER);

        // 3. Action Listeners
        btnToggleServer.addActionListener(e -> {
            if (!isRunning) {
                startServer();
            } else {
                stopServer();
            }
        });

        // Window closing hook
        this.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent windowEvent) {
                stopServer();
            }
        });
    }

    private void startServer() {
        int port;
        try {
            port = Integer.parseInt(txtPort.getText().trim());
            if (port < 1024 || port > 65535) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Vui lòng nhập cổng hợp lệ (1024 - 65535).", "Lỗi Cổng", JOptionPane.ERROR_MESSAGE);
            return;
        }

        try {
            serverSocket = new ServerSocket(port);
            isRunning = true;
            btnToggleServer.setText("Dừng Server");
            btnToggleServer.setBackground(new Color(217, 83, 79)); // Red
            lblStatus.setText("Trạng thái: Máy chủ hoạt động trên cổng " + port);
            lblStatus.setForeground(new Color(52, 168, 83));
            txtPort.setEnabled(false);

            log("[MÁY CHỦ]: Đã khởi động trên cổng " + port + ". Chờ kết nối...");

            serverThread = new Thread(() -> {
                while (isRunning) {
                    try {
                        Socket clientSocket = serverSocket.accept();
                        ClientHandler handler = new ClientHandler(clientSocket, ManagerChatter.this);
                        new Thread(handler).start();
                    } catch (SocketException e) {
                        break;
                    } catch (IOException e) {
                        log("[LỖI]: Lỗi chấp nhận kết nối: " + e.getMessage());
                        break;
                    }
                }
            });
            serverThread.start();

        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Không thể mở cổng server: " + e.getMessage(), "Lỗi Khởi Động", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void stopServer() {
        isRunning = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            // Ignore
        }

        // Disconnect all clients
        for (ClientHandler handler : clients.values()) {
            handler.forceClose();
        }
        clients.clear();
        
        SwingUtilities.invokeLater(() -> {
            listModel.clear();
            
            // Close all chat tabs except the persistent Log tab (index 0)
            while (tabbedPane.getTabCount() > 1) {
                tabbedPane.remove(1);
            }
            openChats.clear();
            
            log("[MÁY CHỦ]: Đã tắt server.");
        });

        btnToggleServer.setText("Khởi động Server");
        btnToggleServer.setBackground(new Color(52, 168, 83));
        lblStatus.setText("Trạng thái: Máy chủ ngoại tuyến");
        lblStatus.setForeground(Color.GRAY);
        txtPort.setEnabled(true);

        if (serverThread != null) {
            serverThread.interrupt();
        }
    }

    /**
     * Registers a logged-in client.
     */
    public synchronized boolean registerClient(String username, ClientHandler handler) {
        if (clients.containsKey(username)) {
            return false;
        }
        clients.put(username, handler);
        
        SwingUtilities.invokeLater(() -> listModel.addElement(username));
        return true;
    }

    /**
     * Removes a client.
     */
    public synchronized void removeClient(String username) {
        clients.remove(username);
        
        SwingUtilities.invokeLater(() -> {
            listModel.removeElement(username);
            
            // Clean up chat tab if open on disconnect
            ChatPanel cp = openChats.remove(username);
            if (cp != null) {
                tabbedPane.remove(cp);
            }
        });
    }

    /**
     * Broadcasts the updated user list to all clients in USERLIST:user1,user2... format.
     */
    public synchronized void broadcastUserList() {
        StringBuilder sb = new StringBuilder("USERLIST:");
        boolean first = true;
        for (String name : clients.keySet()) {
            if (!first) sb.append(",");
            sb.append(name);
            first = false;
        }
        String listPayload = sb.toString();

        for (ClientHandler handler : clients.values()) {
            handler.send(listPayload);
        }
    }

    /**
     * Relays private messages between clients.
     */
    public synchronized void relayMessage(String sender, String recipient, String message) {
        ClientHandler handler = clients.get(recipient);
        if (handler != null) {
            handler.send("MSG:" + sender + ":" + message);
            log("[Chuyển tiếp]: " + sender + " -> " + recipient + ": " + message);
        } else {
            // Recipient offline, notify sender
            ClientHandler senderHandler = clients.get(sender);
            if (senderHandler != null) {
                senderHandler.send("MSG:Hệ Thống:Không thể gửi tin nhắn. Người dùng '" + recipient + "' đã ngoại tuyến.");
            }
        }
    }

    /**
     * Handles incoming messages sent by a client to the Manager.
     */
    public void receiveMessageFromClient(String sender, String message) {
        SwingUtilities.invokeLater(() -> {
            openChatWith(sender);
            ChatPanel cp = openChats.get(sender);
            if (cp != null) {
                cp.appendMessage(sender, message);
            }
            log("[Nhận tin]: " + sender + " -> Manager: " + message);
        });
    }

    /**
     * Implements MessageSender. Sends a message from the Manager to a client.
     */
    @Override
    public void sendMessage(String recipient, String message) {
        ClientHandler handler = clients.get(recipient);
        if (handler != null) {
            handler.send("MSG:Manager:" + message);
            log("[Gửi đi]: Manager -> " + recipient + ": " + message);
        } else {
            log("[LỖI]: Không thể gửi. Người dùng " + recipient + " đã offline.");
        }
    }

    /**
     * Opens a private chat session tab with a connected client.
     */
    public void openChatWith(String clientName) {
        if (openChats.containsKey(clientName)) {
            tabbedPane.setSelectedComponent(openChats.get(clientName));
            return;
        }

        ChatPanel panel = new ChatPanel(this, "Manager", clientName);
        openChats.put(clientName, panel);
        tabbedPane.addTab(clientName, panel);

        // Add close button to the tab
        int index = tabbedPane.indexOfComponent(panel);
        tabbedPane.setTabComponentAt(index, createTabTitlePanel(clientName, panel));
        tabbedPane.setSelectedComponent(panel);
    }

    /**
     * Creates custom tab title component with a close button.
     */
    private JPanel createTabTitlePanel(String title, ChatPanel panel) {
        JPanel titlePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        titlePanel.setOpaque(false);
        JLabel lblTitle = new JLabel(title);
        
        JButton btnClose = new JButton("x");
        btnClose.setFont(new Font("Segoe UI", Font.BOLD, 10));
        btnClose.setMargin(new Insets(0, 4, 0, 4));
        btnClose.setFocusPainted(false);
        btnClose.setBorderPainted(false);
        btnClose.setContentAreaFilled(false);
        btnClose.setCursor(new Cursor(Cursor.HAND_CURSOR));
        
        btnClose.addActionListener(e -> {
            tabbedPane.remove(panel);
            openChats.remove(title);
        });

        titlePanel.add(lblTitle);
        titlePanel.add(btnClose);
        return titlePanel;
    }

    /**
     * Thread-safe logging to the dark server console window.
     */
    public void log(String msg) {
        SwingUtilities.invokeLater(() -> {
            txtLog.append(msg + "\n");
            // Auto scroll down
            txtLog.setCaretPosition(txtLog.getDocument().getLength());
        });
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            // Ignore
        }

        SwingUtilities.invokeLater(() -> {
            ManagerChatter serverFrame = new ManagerChatter();
            serverFrame.setVisible(true);
        });
    }
}
