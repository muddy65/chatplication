package com.chatplication.client;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * Entry point for the WhatsApp-style Swing client.
 *
 * Usage:
 *   java -jar ChatClient.jar [--host H] [--port P] [--name NAME]
 *   or positional: ChatGuiClient <host> <port> <name>
 *
 * Environment fallbacks: CHAT_HOST, CHAT_PORT.
 * If no name is supplied, a sign-in dialog is shown.
 */
public class ChatGuiClient {

    public static void main(String[] args) {
        ClientArgs cfg = ClientArgs.parse(args);

        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        SwingUtilities.invokeLater(() -> {
            LoginDialog dialog = new LoginDialog(cfg.host, cfg.port, cfg.name);
            dialog.setVisible(true);
            if (dialog.client == null) {
                System.exit(0);
            }
            ChatWindow window = new ChatWindow(dialog.client, dialog.connectedName, dialog.connectedId);
            window.setVisible(true);
        });
    }

    /** Modal sign-in dialog: name + server host/port, then socket connect. */
    private static final class LoginDialog extends JDialog {
        private final JTextField nameField = new JTextField();
        private final JTextField hostField = new JTextField();
        private final JTextField portField = new JTextField();
        private final JLabel statusLabel = new JLabel(" ");
        private final ChatWindow.RoundedButton connectBtn =
                new ChatWindow.RoundedButton("Connect", ChatWindow.ACCENT, Color.WHITE);

        ChatSocketClient client;
        String connectedName;
        int connectedId;

        LoginDialog(String host, int port, String name) {
            super((Frame) null, "Chatplication", true);
            setDefaultCloseOperation(DISPOSE_ON_CLOSE);
            setResizable(false);

            JPanel root = new JPanel();
            root.setBackground(Color.WHITE);
            root.setBorder(new EmptyBorder(28, 30, 24, 30));
            root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));

            JLabel title = new JLabel("Chatplication");
            title.setFont(new Font("Segoe UI", Font.BOLD, 26));
            title.setForeground(ChatWindow.ACCENT);
            title.setAlignmentX(Component.LEFT_ALIGNMENT);
            JLabel subtitle = new JLabel("Sign in to chat with anyone online");
            subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 13));
            subtitle.setForeground(ChatWindow.TEXT_MUTED);
            subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);

            root.add(title);
            root.add(Box.createVerticalStrut(4));
            root.add(subtitle);
            root.add(Box.createVerticalStrut(22));

            nameField.setText(name == null ? "" : name);
            hostField.setText(host);
            portField.setText(String.valueOf(port));
            styleField(nameField);
            styleField(hostField);
            styleField(portField);

            root.add(fieldLabel("Your name"));
            root.add(Box.createVerticalStrut(4));
            root.add(nameField);
            root.add(Box.createVerticalStrut(12));
            root.add(fieldLabel("Server host"));
            root.add(Box.createVerticalStrut(4));
            root.add(hostField);
            root.add(Box.createVerticalStrut(12));
            root.add(fieldLabel("Server port"));
            root.add(Box.createVerticalStrut(4));
            root.add(portField);
            root.add(Box.createVerticalStrut(16));

            connectBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
            connectBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
            connectBtn.setPreferredSize(new Dimension(320, 44));
            connectBtn.setAlignmentY(Component.CENTER_ALIGNMENT);
            connectBtn.addActionListener(e -> attemptConnect());
            root.add(connectBtn);
            root.add(Box.createVerticalStrut(12));

            statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            statusLabel.setForeground(ChatWindow.TEXT_MUTED);
            statusLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            root.add(statusLabel);

            nameField.addActionListener(e -> attemptConnect());
            hostField.addActionListener(e -> attemptConnect());
            portField.addActionListener(e -> attemptConnect());

            setContentPane(root);
            setSize(400, 420);
            setLocationRelativeTo(null);
            SwingUtilities.invokeLater(nameField::requestFocusInWindow);
        }

        private static JLabel fieldLabel(String text) {
            JLabel l = new JLabel(text);
            l.setFont(new Font("Segoe UI", Font.BOLD, 12));
            l.setForeground(ChatWindow.TEXT_DARK);
            l.setAlignmentX(Component.LEFT_ALIGNMENT);
            return l;
        }

        private static void styleField(JTextField f) {
            f.setFont(new Font("Segoe UI", Font.PLAIN, 14));
            f.setForeground(ChatWindow.TEXT_DARK);
            f.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(0xCF, 0xD8, 0xDC)),
                    new EmptyBorder(9, 12, 9, 12)));
            f.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
            f.setAlignmentX(Component.LEFT_ALIGNMENT);
        }

        private void attemptConnect() {
            final String requestedName = nameField.getText().trim();
            final String requestedHost = hostField.getText().trim();
            final int requestedPort;
            try {
                requestedPort = Integer.parseInt(portField.getText().trim());
            } catch (NumberFormatException e) {
                showError("Port must be a number");
                return;
            }
            if (requestedPort < 1 || requestedPort > 65535) {
                showError("Port must be between 1 and 65535");
                return;
            }
            if (requestedName.isEmpty()) {
                showError("Please enter your name");
                return;
            }
            if (requestedHost.isEmpty()) {
                showError("Please enter the server host");
                return;
            }

            connectBtn.setEnabled(false);
            statusLabel.setForeground(ChatWindow.TEXT_MUTED);
            statusLabel.setText("Connecting to " + requestedHost + ":" + requestedPort + "...");

            Thread t = new Thread(() -> {
                try {
                    ChatSocketClient c = new ChatSocketClient(requestedHost, requestedPort);
                    ChatSocketClient.Welcome welcome = c.connect(requestedName);
                    SwingUtilities.invokeLater(() -> {
                        this.client = c;
                        this.connectedName = welcome.name;
                        this.connectedId = welcome.id;
                        dispose();
                    });
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> {
                        showError("Could not connect: " + ex.getMessage());
                        connectBtn.setEnabled(true);
                    });
                }
            }, "chat-connect");
            t.setDaemon(true);
            t.start();
        }

        private void showError(String message) {
            statusLabel.setForeground(new Color(0xC6, 0x28, 0x28));
            statusLabel.setText(message);
        }
    }
}
