package SocketDemo;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.util.concurrent.ConcurrentHashMap;

/**
 * GUI Client application for Staff (Client Chatter).
 * Logins to server, displays online users list (with Manager always at the top), 
 * and lets users double-click to chat in private tabs.
 * Implements MessageSender to support sending messages via ChatPanel.
 */
public class ClientChatter extends JFrame implements MessageSender {
    private CardLayout cardLayout;
    private JPanel mainCardPanel;

    // Login Card components
    private JTextField txtIp;
    private JTextField txtPort;
    private JTextField txtName;
    private JButton btnConnect;

    // Messenger Card components
    private JList<String> listBuddies;
    private DefaultListModel<String> buddiesModel;
    private JTabbedPane tabbedPane;
    private JLabel lblStatusInfo;

    // Networking
    private Socket socket;
    private BufferedReader reader;
    private BufferedWriter writer;
    private Thread listenerThread;
    private boolean isConnected = false;

    private String myUsername;
    private final ConcurrentHashMap<String, ChatPanel> openChats = new ConcurrentHashMap<>();

    public ClientChatter() {
        super("Client Chatter");
        initComponents();
        setSize(800, 550);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
    }

    private void initComponents() {
        cardLayout = new CardLayout();
        mainCardPanel = new JPanel(cardLayout);

        // 1. Create Login Panel Card
        JPanel panelLogin = createLoginPanel();
        mainCardPanel.add(panelLogin, "login");

        // 2. Create Messenger Panel Card
        JPanel panelMessenger = createMessengerPanel();
        mainCardPanel.add(panelMessenger, "messenger");

        this.add(mainCardPanel);
        cardLayout.show(mainCardPanel, "login");

        // Window closing hook
        this.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent windowEvent) {
                disconnectFromServer();
            }
        });
    }

    private JPanel createLoginPanel() {
        JPanel container = new JPanel(new GridBagLayout());
        container.setBackground(new Color(240, 244, 248));

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(218, 220, 224), 1, true),
            new EmptyBorder(25, 25, 25, 25)
        ));
        form.setBackground(Color.WHITE);

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(10, 10, 10, 10);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Title
        gbc.gridx = 0; gbc.gridy = 0; gbc.gridwidth = 2;
        JLabel lblTitle = new JLabel("ĐĂNG NHẬP CHAT SYSTEM", SwingConstants.CENTER);
        lblTitle.setFont(new Font("Segoe UI", Font.BOLD, 18));
        lblTitle.setForeground(new Color(26, 115, 232));
        form.add(lblTitle, gbc);

        // Server IP
        gbc.gridy = 1; gbc.gridwidth = 1; gbc.weightx = 0.3;
        JLabel lblIp = new JLabel("IP Server:");
        lblIp.setFont(new Font("Segoe UI", Font.BOLD, 13));
        form.add(lblIp, gbc);

        gbc.gridx = 1; gbc.weightx = 0.7;
        txtIp = new JTextField("localhost");
        txtIp.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        form.add(txtIp, gbc);

        // Port
        gbc.gridx = 0; gbc.gridy = 2; gbc.weightx = 0.3;
        JLabel lblPort = new JLabel("Cổng (Port):");
        lblPort.setFont(new Font("Segoe UI", Font.BOLD, 13));
        form.add(lblPort, gbc);

        gbc.gridx = 1; gbc.weightx = 0.7;
        txtPort = new JTextField("12345");
        txtPort.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        form.add(txtPort, gbc);

        // Nickname
        gbc.gridx = 0; gbc.gridy = 3; gbc.weightx = 0.3;
        JLabel lblName = new JLabel("Tên đăng nhập:");
        lblName.setFont(new Font("Segoe UI", Font.BOLD, 13));
        form.add(lblName, gbc);

        gbc.gridx = 1; gbc.weightx = 0.7;
        txtName = new JTextField("Hoa");
        txtName.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        form.add(txtName, gbc);

        // Connect button
        gbc.gridx = 0; gbc.gridy = 4; gbc.gridwidth = 2;
        btnConnect = new JButton("Kết nối hệ thống");
        btnConnect.setFont(new Font("Segoe UI", Font.BOLD, 14));
        btnConnect.setBackground(new Color(26, 115, 232));
        btnConnect.setForeground(Color.WHITE);
        btnConnect.setPreferredSize(new Dimension(0, 40));
        btnConnect.setFocusPainted(false);
        form.add(btnConnect, gbc);

        btnConnect.addActionListener(e -> connectToServer());

        container.add(form);
        return container;
    }

    private JPanel createMessengerPanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));

        // Top Status & Action Bar
        JPanel panelTop = new JPanel(new BorderLayout());
        panelTop.setBorder(new EmptyBorder(10, 10, 10, 10));
        panelTop.setBackground(new Color(241, 243, 244));
        
        lblStatusInfo = new JLabel("Đăng nhập với tư cách: ");
        lblStatusInfo.setFont(new Font("Segoe UI", Font.BOLD, 13));
        panelTop.add(lblStatusInfo, BorderLayout.WEST);

        JButton btnDisconnect = new JButton("Đăng xuất");
        btnDisconnect.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnDisconnect.setBackground(new Color(217, 83, 79));
        btnDisconnect.setForeground(Color.WHITE);
        btnDisconnect.setFocusPainted(false);
        btnDisconnect.addActionListener(e -> disconnectFromServer());
        panelTop.add(btnDisconnect, BorderLayout.EAST);

        panel.add(panelTop, BorderLayout.NORTH);

        // Split Panel: Left List, Right Chat Tabs
        // Left Buddy List
        buddiesModel = new DefaultListModel<>();
        listBuddies = new JList<>(buddiesModel);
        listBuddies.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        listBuddies.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JScrollPane scrollBuddies = new JScrollPane(listBuddies);
        scrollBuddies.setBorder(BorderFactory.createTitledBorder("Bạn bè đang online"));
        scrollBuddies.setPreferredSize(new Dimension(200, 0));

        // Double-click buddy item to start chat
        listBuddies.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    String selectedUser = listBuddies.getSelectedValue();
                    if (selectedUser != null && !selectedUser.isEmpty()) {
                        openChatWith(selectedUser);
                    }
                }
            }
        });

        // Right Chat Tabs
        tabbedPane = new JTabbedPane();
        tabbedPane.setFont(new Font("Segoe UI", Font.PLAIN, 12));

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, scrollBuddies, tabbedPane);
        splitPane.setDividerLocation(200);
        panel.add(splitPane, BorderLayout.CENTER);

        return panel;
    }

    private void connectToServer() {
        String ip = txtIp.getText().trim();
        String portStr = txtPort.getText().trim();
        String name = txtName.getText().trim();

        if (ip.isEmpty() || portStr.isEmpty() || name.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Vui lòng nhập đầy đủ thông tin đăng nhập.", "Thiếu thông tin", JOptionPane.WARNING_MESSAGE);
            return;
        }

        int port;
        try {
            port = Integer.parseInt(portStr);
            if (port < 1024 || port > 65535) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "Cổng không hợp lệ (1024 - 65535).", "Lỗi Cổng", JOptionPane.ERROR_MESSAGE);
            return;
        }

        // Enforce that a client cannot use the name 'Manager' (which represents the Server)
        if (name.equalsIgnoreCase("Manager")) {
            JOptionPane.showMessageDialog(this, "Tên đăng nhập 'Manager' đã được bảo lưu cho hệ thống.", "Tên không hợp lệ", JOptionPane.ERROR_MESSAGE);
            return;
        }

        try {
            socket = new Socket(ip, port);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
            writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"));

            // Handshake: write LOGIN:username
            writer.write("LOGIN:" + name);
            writer.newLine();
            writer.flush();

            myUsername = name;
            isConnected = true;
            lblStatusInfo.setText("Đăng nhập với tư cách: " + myUsername);

            // Start listener thread for packets
            listenerThread = new Thread(new ClientListener());
            listenerThread.start();

            // Swap view
            cardLayout.show(mainCardPanel, "messenger");

        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Không thể kết nối đến Server: " + e.getMessage(), "Lỗi Kết Nối", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void disconnectFromServer() {
        if (!isConnected) return;
        isConnected = false;

        try {
            if (writer != null) {
                writer.write("QUIT:");
                writer.newLine();
                writer.flush();
            }
        } catch (IOException e) {
            // Ignore
        }

        // Clean sockets
        try {
            if (reader != null) reader.close();
            if (writer != null) writer.close();
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException e) {
            // Ignore
        }

        if (listenerThread != null) {
            listenerThread.interrupt();
        }

        // Reset UI data
        buddiesModel.clear();
        tabbedPane.removeAll();
        openChats.clear();

        // Swap view back to login
        cardLayout.show(mainCardPanel, "login");
    }

    /**
     * Implements MessageSender. Sends a message from the Client to another client or Manager.
     */
    @Override
    public void sendMessage(String recipient, String message) {
        try {
            synchronized (this) {
                if (writer != null) {
                    writer.write("MSG:" + recipient + ":" + message);
                    writer.newLine();
                    writer.flush();
                }
            }
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Lỗi kết nối máy chủ. Không thể gửi tin nhắn.", "Lỗi", JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Opens a private chat session window tab with a recipient.
     */
    private void openChatWith(String recipient) {
        if (openChats.containsKey(recipient)) {
            tabbedPane.setSelectedComponent(openChats.get(recipient));
            return;
        }

        ChatPanel panel = new ChatPanel(this, myUsername, recipient);
        openChats.put(recipient, panel);
        tabbedPane.addTab(recipient, panel);

        // Add custom tab title component with a close button
        int index = tabbedPane.indexOfComponent(panel);
        tabbedPane.setTabComponentAt(index, createTabTitlePanel(recipient, panel));
        tabbedPane.setSelectedComponent(panel);
    }

    /**
     * Creates a tab title component featuring the target name and a small "x" button to close.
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
     * Worker thread listening to the socket input stream.
     */
    private class ClientListener implements Runnable {
        @Override
        public void run() {
            try {
                String line;
                while (isConnected && (line = reader.readLine()) != null) {
                    if (line.startsWith("USERLIST:")) {
                        // Protocol: USERLIST:user1,user2...
                        String rawList = line.substring(9).trim();
                        String[] users = rawList.isEmpty() ? new String[0] : rawList.split(",");
                        
                        SwingUtilities.invokeLater(() -> {
                            buddiesModel.clear();
                            // Manager is always online, so prepend it to the buddies list
                            buddiesModel.addElement("Manager");
                            
                            for (String u : users) {
                                // Don't add ourselves to our chat buddy list
                                if (!u.equals(myUsername)) {
                                    buddiesModel.addElement(u);
                                }
                            }
                        });
                    } else if (line.startsWith("MSG:")) {
                        // Protocol: MSG:sender:message_body
                        String remaining = line.substring(4);
                        int colonIndex = remaining.indexOf(':');
                        if (colonIndex != -1) {
                            String sender = remaining.substring(0, colonIndex);
                            String msg = remaining.substring(colonIndex + 1);

                            SwingUtilities.invokeLater(() -> {
                                openChatWith(sender);
                                ChatPanel panel = openChats.get(sender);
                                if (panel != null) {
                                    panel.appendMessage(sender, msg);
                                }
                            });
                        }
                    } else if (line.startsWith("ERR:")) {
                        String errMsg = line.substring(4);
                        SwingUtilities.invokeLater(() -> {
                            JOptionPane.showMessageDialog(ClientChatter.this, errMsg, "Lỗi đăng nhập", JOptionPane.ERROR_MESSAGE);
                            disconnectFromServer();
                        });
                        break;
                    }
                }
            } catch (IOException e) {
                // Connection dropped
                if (isConnected) {
                    SwingUtilities.invokeLater(() -> {
                        JOptionPane.showMessageDialog(ClientChatter.this, "Đã mất kết nối tới máy chủ.", "Lỗi kết nối", JOptionPane.ERROR_MESSAGE);
                        disconnectFromServer();
                    });
                }
            }
        }
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            // Ignore
        }

        SwingUtilities.invokeLater(() -> {
            ClientChatter clientFrame = new ClientChatter();
            clientFrame.setVisible(true);
        });
    }
}
