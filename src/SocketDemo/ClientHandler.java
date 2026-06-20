package SocketDemo;

import java.io.*;
import java.net.Socket;

/**
 * Thread handler on the server side representing a single client connection.
 * It reads commands, handles login registration, routes private messages, and cleans up on disconnect.
 */
public class ClientHandler implements Runnable {
    private final Socket socket;
    private final ManagerChatter server;
    private BufferedReader reader;
    private BufferedWriter writer;
    private String username;

    public ClientHandler(Socket socket, ManagerChatter server) {
        this.socket = socket;
        this.server = server;
        try {
            // Using UTF-8 explicitly for full Vietnamese character encoding support
            this.reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
            this.writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"));
        } catch (IOException e) {
            server.log("Lỗi khởi tạo luồng I/O cho kết nối mới: " + e.getMessage());
        }
    }

    public String getUsername() {
        return username;
    }

    /**
     * Sends a raw protocol message line to this client.
     */
    public void send(String msg) {
        try {
            synchronized (this) {
                if (writer != null) {
                    writer.write(msg);
                    writer.newLine();
                    writer.flush();
                }
            }
        } catch (IOException e) {
            server.log("Lỗi gửi dữ liệu tới " + (username != null ? username : "chưa đăng nhập") + ": " + e.getMessage());
        }
    }

    @Override
    public void run() {
        try {
            // 1. Handshake - Client must register with LOGIN:username
            String loginLine = reader.readLine();
            if (loginLine == null || !loginLine.startsWith("LOGIN:")) {
                send("ERR:Giao thức không hợp lệ. Cần gửi lệnh LOGIN: đầu tiên.");
                socket.close();
                return;
            }

            username = loginLine.substring(6).trim();
            if (username.isEmpty() || username.contains(",") || username.contains(":")) {
                send("ERR:Tên đăng nhập không hợp lệ (không chứa kí tự đặc biệt như dấu phẩy hoặc hai chấm).");
                socket.close();
                return;
            }

            // Register username with server
            if (!server.registerClient(username, this)) {
                send("ERR:Tên đăng nhập '" + username + "' đã được sử dụng. Vui lòng chọn tên khác.");
                socket.close();
                return;
            }

            // Successful registration
            server.log("Người dùng '" + username + "' đã kết nối thành công.");
            server.broadcastUserList();

            // 2. Main listening loop
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.equalsIgnoreCase("QUIT:")) {
                    break;
                } else if (line.startsWith("MSG:")) {
                    // Protocol: MSG:recipient:message_body
                    String remaining = line.substring(4);
                    int colonIndex = remaining.indexOf(':');
                    if (colonIndex != -1) {
                        String recipient = remaining.substring(0, colonIndex);
                        String text = remaining.substring(colonIndex + 1);
                        
                        // If the recipient is the Manager, direct the message to the Server GUI
                        if (recipient.equalsIgnoreCase("Manager")) {
                            server.receiveMessageFromClient(username, text);
                        } else {
                            server.relayMessage(username, recipient, text);
                        }
                    }
                }
            }

        } catch (IOException e) {
            // Connection closed by client abruptly (or server stopped)
        } finally {
            cleanup();
        }
    }

    private void cleanup() {
        if (username != null) {
            server.removeClient(username);
            server.log("Người dùng '" + username + "' đã ngắt kết nối.");
            server.broadcastUserList();
        }
        try {
            if (reader != null) reader.close();
            if (writer != null) writer.close();
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException e) {
            // Ignore
        }
    }

    public void forceClose() {
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException e) {
            // Ignore
        }
    }
}
