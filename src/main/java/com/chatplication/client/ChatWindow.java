package com.chatplication.client;

import com.chatplication.common.User;

import javax.swing.*;
import javax.swing.Timer;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

/**
 * WhatsApp-style Swing client window.
 *
 * Left sidebar: own profile, search box, directory of users online on the server.
 * Right pane: the selected conversation with incoming (white, left) and
 * outgoing (green, right) message bubbles.
 */
public class ChatWindow extends JFrame implements ChatSocketClient.Listener {

    static final Color HEADER_BG = new Color(0xF0, 0xF2, 0xF5);
    static final Color CHAT_BG = new Color(0xEF, 0xEA, 0xE2);
    static final Color OUT_BUBBLE = new Color(0xD9, 0xFD, 0xD3);
    static final Color IN_BUBBLE = Color.WHITE;
    static final Color ACCENT = new Color(0x00, 0xA8, 0x84);
    static final Color TEXT_DARK = new Color(0x11, 0x1B, 0x21);
    static final Color TEXT_MUTED = new Color(0x66, 0x77, 0x81);
    static final Color SEARCH_BG = new Color(0xF0, 0xF2, 0xF5);

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final ChatSocketClient client;
    private final String myName;
    private final int myId;

    private final Map<String, Contact> contacts = new LinkedHashMap<>();
    private final Map<String, ChatPanel> chatPanels = new HashMap<>();
    private final DefaultListModel<Contact> listModel = new DefaultListModel<>();
    private final JList<Contact> contactList = new JList<>(listModel);
    private final JPanel rightContainer = new JPanel(new CardLayout());
    private final RoundedTextField searchField = new RoundedTextField("Search chats");
    private final Timer refreshTimer;

    private String activeKey = null;
    private boolean suppressSelection = false;
    private boolean closing = false;

    public ChatWindow(ChatSocketClient client, String myName, int myId) {
        super("Chatplication");
        this.client = client;
        this.myName = myName;
        this.myId = myId;

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(1100, 720);
        setMinimumSize(new Dimension(880, 560));
        setLocationRelativeTo(null);

        buildUi();

        client.setListener(this);
        client.sendList();

        refreshTimer = new Timer(4000, e -> {
            if (client.isConnected()) client.sendList();
        });
        refreshTimer.start();

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                closing = true;
                refreshTimer.stop();
                client.quit();
                dispose();
                System.exit(0);
            }
        });
    }

    // ------------------------------------------------------------------ UI

    private void buildUi() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Color.WHITE);
        setContentPane(root);

        root.add(buildSidebar(), BorderLayout.WEST);
        root.add(buildRightPane(), BorderLayout.CENTER);
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setBackground(Color.WHITE);
        sidebar.setPreferredSize(new Dimension(340, 0));
        sidebar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, new Color(0xE9, 0xED, 0xEF)));

        // Own profile header
        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setBackground(HEADER_BG);
        header.setBorder(new EmptyBorder(12, 14, 12, 14));

        Avatar myAvatar = new Avatar(44);
        myAvatar.setUser(myName);
        header.add(myAvatar, BorderLayout.WEST);

        JPanel me = new JPanel();
        me.setOpaque(false);
        me.setLayout(new BoxLayout(me, BoxLayout.Y_AXIS));
        JLabel nameLbl = new JLabel(myName);
        nameLbl.setFont(new Font("Segoe UI", Font.BOLD, 15));
        nameLbl.setForeground(TEXT_DARK);
        JLabel idLbl = new JLabel("online  ·  id " + myId);
        idLbl.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        idLbl.setForeground(TEXT_MUTED);
        me.add(Box.createVerticalGlue());
        me.add(nameLbl);
        me.add(Box.createVerticalStrut(2));
        me.add(idLbl);
        me.add(Box.createVerticalGlue());
        header.add(me, BorderLayout.CENTER);

        // Search box
        JPanel searchWrap = new JPanel(new BorderLayout());
        searchWrap.setBackground(Color.WHITE);
        searchWrap.setBorder(new EmptyBorder(8, 12, 8, 12));
        searchField.setPreferredSize(new Dimension(0, 38));
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { rebuildList(); }
            @Override public void removeUpdate(DocumentEvent e) { rebuildList(); }
            @Override public void changedUpdate(DocumentEvent e) { rebuildList(); }
        });
        searchWrap.add(searchField, BorderLayout.CENTER);

        JPanel top = new JPanel(new BorderLayout());
        top.setBackground(Color.WHITE);
        top.add(header, BorderLayout.NORTH);
        top.add(searchWrap, BorderLayout.SOUTH);
        sidebar.add(top, BorderLayout.NORTH);

        contactList.setCellRenderer(new ContactRenderer());
        contactList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        contactList.setBackground(Color.WHITE);
        contactList.setFixedCellHeight(68);
        contactList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || suppressSelection) return;
            Contact c = contactList.getSelectedValue();
            if (c != null) openChat(c);
        });

        JScrollPane scroll = new JScrollPane(contactList);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(Color.WHITE);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        sidebar.add(scroll, BorderLayout.CENTER);

        return sidebar;
    }

    private JPanel buildRightPane() {
        rightContainer.setBackground(CHAT_BG);

        JPanel empty = new JPanel(new GridBagLayout());
        empty.setBackground(CHAT_BG);
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("Chatplication");
        title.setFont(new Font("Segoe UI", Font.BOLD, 30));
        title.setForeground(new Color(0x41, 0x50, 0x59));
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel hint = new JLabel("Select a chat to start messaging");
        hint.setFont(new Font("Segoe UI", Font.PLAIN, 15));
        hint.setForeground(TEXT_MUTED);
        hint.setAlignmentX(Component.CENTER_ALIGNMENT);
        JLabel hint2 = new JLabel("Everyone online on the server is listed on the left.");
        hint2.setFont(new Font("Segoe UI", Font.PLAIN, 13));
        hint2.setForeground(new Color(0x86, 0x94, 0x9A));
        hint2.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(title);
        box.add(Box.createVerticalStrut(10));
        box.add(hint);
        box.add(Box.createVerticalStrut(6));
        box.add(hint2);
        empty.add(box);

        rightContainer.add(empty, "empty");
        ((CardLayout) rightContainer.getLayout()).show(rightContainer, "empty");
        return rightContainer;
    }

    // -------------------------------------------------------- chat state

    private void openChat(Contact c) {
        activeKey = c.key();
        c.unread = 0;

        ChatPanel panel = chatPanels.get(c.key());
        if (panel == null) {
            panel = new ChatPanel(c);
            chatPanels.put(c.key(), panel);
            rightContainer.add(panel, "chat-" + c.key());
        }
        panel.setOnline(c.online);
        ((CardLayout) rightContainer.getLayout()).show(rightContainer, "chat-" + c.key());
        contactList.repaint();
    }

    private void rebuildList() {
        String filter = searchField.getText().trim().toLowerCase(Locale.ROOT);
        List<Contact> sorted = new ArrayList<>();
        for (Contact c : contacts.values()) {
            if (filter.isEmpty() || c.name.toLowerCase(Locale.ROOT).contains(filter)) {
                sorted.add(c);
            }
        }
        sorted.sort(Comparator.comparing((Contact c) -> !c.online)
                .thenComparing(c -> c.name.toLowerCase(Locale.ROOT)));

        suppressSelection = true;
        listModel.clear();
        for (Contact c : sorted) listModel.addElement(c);
        if (activeKey != null) {
            Contact active = contacts.get(activeKey);
            int idx = active == null ? -1 : sorted.indexOf(active);
            if (idx >= 0) contactList.setSelectedIndex(idx);
        }
        suppressSelection = false;
    }

    // ------------------------------------------------ socket callbacks (EDT)

    @Override
    public void onUserList(List<User> users) {
        Set<String> onlineKeys = new HashSet<>();
        for (User u : users) {
            if (u.name.equalsIgnoreCase(myName)) continue;
            String key = u.name.toLowerCase(Locale.ROOT);
            onlineKeys.add(key);
            Contact c = contacts.get(key);
            if (c == null) {
                c = new Contact(u.name, u.id);
                contacts.put(key, c);
            } else {
                c.name = u.name;
                c.id = u.id;
            }
            c.online = true;
        }
        for (Contact c : contacts.values()) {
            if (!onlineKeys.contains(c.key())) c.online = false;
            ChatPanel panel = chatPanels.get(c.key());
            if (panel != null) panel.setOnline(c.online);
        }
        rebuildList();
    }

    @Override
    public void onIncoming(String from, int fromId, String text) {
        String key = from.toLowerCase(Locale.ROOT);
        Contact c = contacts.get(key);
        if (c == null) {
            c = new Contact(from, fromId);
            contacts.put(key, c);
        }
        c.name = from;
        c.id = fromId;
        c.online = true;
        c.lastMessage = text;

        ChatPanel panel = chatPanels.get(key);
        if (panel == null) {
            panel = new ChatPanel(c);
            chatPanels.put(key, panel);
            rightContainer.add(panel, "chat-" + key);
        }
        panel.setOnline(true);
        panel.addMessage(text, false);

        if (!key.equals(activeKey)) {
            c.unread++;
        }
        rebuildList();
    }

    @Override
    public void onSent(String to, String text) {
        String key = to.toLowerCase(Locale.ROOT);
        Contact c = contacts.get(key);
        if (c != null) {
            c.lastMessage = text;
            ChatPanel panel = chatPanels.get(key);
            if (panel != null) panel.addMessage(text, true);
            rebuildList();
        }
    }

    @Override
    public void onError(String reason) {
        JOptionPane.showMessageDialog(this, reason, "Chatplication", JOptionPane.INFORMATION_MESSAGE);
    }

    @Override
    public void onDisconnected() {
        if (closing) return;
        refreshTimer.stop();
        JOptionPane.showMessageDialog(this, "Disconnected from the server.", "Chatplication",
                JOptionPane.WARNING_MESSAGE);
        dispose();
        System.exit(0);
    }

    // ----------------------------------------------------------- models

    private static final class Contact {
        String name;
        int id;
        boolean online;
        String lastMessage = "";
        int unread = 0;

        Contact(String name, int id) {
            this.name = name;
            this.id = id;
        }

        String key() {
            return name.toLowerCase(Locale.ROOT);
        }
    }

    // ----------------------------------------------------- chat panel

    private class ChatPanel extends JPanel {
        private final Contact contact;
        private final JPanel messages = new JPanel();
        private final JScrollPane scroll;
        private final RoundedTextField input = new RoundedTextField("Type a message", Color.WHITE);
        private final JLabel idLbl = new JLabel();
        private final JLabel statusLabel = new JLabel("online");

        ChatPanel(Contact contact) {
            super(new BorderLayout());
            this.contact = contact;
            setBackground(CHAT_BG);

            // Header
            JPanel header = new JPanel(new BorderLayout(12, 0));
            header.setBackground(HEADER_BG);
            header.setBorder(new EmptyBorder(10, 16, 10, 16));
            Avatar avatar = new Avatar(40);
            avatar.setUser(contact.name);
            header.add(avatar, BorderLayout.WEST);

            JPanel info = new JPanel();
            info.setOpaque(false);
            info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
            JLabel nameLbl = new JLabel(contact.name);
            nameLbl.setFont(new Font("Segoe UI", Font.BOLD, 15));
            nameLbl.setForeground(TEXT_DARK);
            idLbl.setText("id " + contact.id + "  ·  ");
            idLbl.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            idLbl.setForeground(TEXT_MUTED);
            statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            statusLabel.setForeground(TEXT_MUTED);
            JPanel sub = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            sub.setOpaque(false);
            sub.add(idLbl);
            sub.add(statusLabel);
            info.add(Box.createVerticalGlue());
            info.add(nameLbl);
            info.add(sub);
            info.add(Box.createVerticalGlue());
            header.add(info, BorderLayout.CENTER);
            add(header, BorderLayout.NORTH);

            // Messages area
            messages.setLayout(new BoxLayout(messages, BoxLayout.Y_AXIS));
            messages.setBackground(CHAT_BG);
            messages.setBorder(new EmptyBorder(10, 10, 10, 10));
            scroll = new JScrollPane(messages);
            scroll.setBorder(null);
            scroll.getViewport().setBackground(CHAT_BG);
            scroll.getVerticalScrollBar().setUnitIncrement(16);
            scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            add(scroll, BorderLayout.CENTER);

            // Composer
            JPanel bottom = new JPanel(new BorderLayout(10, 0));
            bottom.setBackground(HEADER_BG);
            bottom.setBorder(new EmptyBorder(10, 16, 10, 16));
            input.setPreferredSize(new Dimension(0, 42));
            input.addActionListener(e -> sendCurrent());
            bottom.add(input, BorderLayout.CENTER);
            RoundedButton send = new RoundedButton("Send", ACCENT, Color.WHITE);
            send.setPreferredSize(new Dimension(84, 42));
            send.addActionListener(e -> sendCurrent());
            bottom.add(send, BorderLayout.EAST);
            add(bottom, BorderLayout.SOUTH);
        }

        void setOnline(boolean online) {
            idLbl.setText("id " + contact.id + "  ·  ");
            statusLabel.setText(online ? "online" : "offline");
        }

        void sendCurrent() {
            String text = input.getText().trim();
            if (text.isEmpty()) return;
            client.sendMessage(contact.name, text);
            input.setText("");
            input.requestFocusInWindow();
        }

        void addMessage(String text, boolean outgoing) {
            String time = LocalTime.now().format(TIME_FMT);

            JPanel row = new JPanel(new BorderLayout());
            row.setOpaque(false);
            row.setBorder(new EmptyBorder(0, 0, 0, 0));
            row.add(new Bubble(text, time, outgoing), outgoing ? BorderLayout.EAST : BorderLayout.WEST);
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
            row.setAlignmentX(Component.LEFT_ALIGNMENT);

            messages.add(row);
            messages.add(Box.createVerticalStrut(6));
            messages.revalidate();
            messages.repaint();

            SwingUtilities.invokeLater(() -> {
                JScrollBar bar = scroll.getVerticalScrollBar();
                bar.setValue(bar.getMaximum());
            });
        }
    }

    // ------------------------------------------------------- widgets

    private static final class Bubble extends JPanel {
        private final boolean outgoing;

        Bubble(String text, String time, boolean outgoing) {
            super(new BorderLayout(0, 2));
            this.outgoing = outgoing;
            setOpaque(false);
            setBorder(new EmptyBorder(6, 10, 5, 10));

            int maxLen = 1;
            for (String line : text.split("\n")) {
                maxLen = Math.max(maxLen, line.length());
            }
            int width = Math.min(280, Math.max(40, maxLen * 8));

            JLabel body = new JLabel("<html><div style='width:" + width + "px'>" + escapeHtml(text) + "</div></html>");
            body.setFont(new Font("Segoe UI", Font.PLAIN, 14));
            body.setForeground(TEXT_DARK);

            JLabel ts = new JLabel(time);
            ts.setFont(new Font("Segoe UI", Font.PLAIN, 10));
            ts.setForeground(TEXT_MUTED);
            ts.setHorizontalAlignment(SwingConstants.RIGHT);

            add(body, BorderLayout.CENTER);
            add(ts, BorderLayout.SOUTH);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(outgoing ? OUT_BUBBLE : IN_BUBBLE);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 14, 14);
            g2.dispose();
        }

        private static String escapeHtml(String s) {
            return s.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\n", "<br>");
        }
    }

    static final class Avatar extends JComponent {
        private static final Color[] PALETTE = {
                new Color(0x00, 0xA8, 0x84),
                new Color(0x34, 0xB7, 0xF1),
                new Color(0x9C, 0x27, 0xB0),
                new Color(0xFF, 0x70, 0x43),
                new Color(0x3F, 0x51, 0xB5),
                new Color(0xEC, 0x40, 0x7A),
                new Color(0x8B, 0xC3, 0x4A)
        };

        private final int size;
        private String initials = "?";
        private Color bg = ACCENT;

        Avatar(int size) {
            this.size = size;
            setPreferredSize(new Dimension(size, size));
            setMinimumSize(new Dimension(size, size));
            setMaximumSize(new Dimension(size, size));
        }

        void setUser(String name) {
            String trimmed = name == null ? "" : name.trim();
            if (trimmed.isEmpty()) {
                initials = "?";
                bg = ACCENT;
                repaint();
                return;
            }
            String[] parts = trimmed.split("\\s+");
            String ini;
            if (parts.length > 1) {
                ini = parts[0].substring(0, 1) + parts[1].substring(0, 1);
            } else {
                ini = trimmed.substring(0, Math.min(2, trimmed.length()));
            }
            initials = ini.toUpperCase(Locale.ROOT);
            bg = PALETTE[Math.floorMod(trimmed.hashCode(), PALETTE.length)];
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2.setColor(bg);
            g2.fillOval(0, 0, size - 1, size - 1);
            g2.setColor(Color.WHITE);
            g2.setFont(new Font("Segoe UI", Font.BOLD, Math.max(12, size / 3)));
            FontMetrics fm = g2.getFontMetrics();
            int tw = fm.stringWidth(initials);
            int th = fm.getAscent();
            g2.drawString(initials, (size - tw) / 2, (size + th) / 2 - 2);
            g2.dispose();
        }
    }

    private final class ContactRenderer extends JPanel implements ListCellRenderer<Contact> {
        private final Avatar avatar = new Avatar(44);
        private final JLabel nameLbl = new JLabel();
        private final JLabel subLbl = new JLabel();
        private final JLabel unreadLbl = new JLabel();

        ContactRenderer() {
            super(new BorderLayout(12, 0));
            setBorder(new EmptyBorder(10, 14, 10, 14));

            JPanel text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            nameLbl.setFont(new Font("Segoe UI", Font.BOLD, 14));
            nameLbl.setForeground(TEXT_DARK);
            subLbl.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            subLbl.setForeground(TEXT_MUTED);
            text.add(nameLbl);
            text.add(Box.createVerticalStrut(2));
            text.add(subLbl);

            unreadLbl.setFont(new Font("Segoe UI", Font.BOLD, 12));
            unreadLbl.setForeground(ACCENT);
            unreadLbl.setHorizontalAlignment(SwingConstants.RIGHT);

            add(avatar, BorderLayout.WEST);
            add(text, BorderLayout.CENTER);
            add(unreadLbl, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Contact> list, Contact c,
                                                      int index, boolean isSelected, boolean cellHasFocus) {
            avatar.setUser(c.name);
            nameLbl.setText(c.name);

            String sub;
            if (!c.lastMessage.isEmpty()) {
                sub = c.lastMessage;
            } else if (c.online) {
                sub = "online";
            } else {
                sub = "offline";
            }
            if (sub.length() > 28) sub = sub.substring(0, 27) + "…";
            subLbl.setText(sub);
            subLbl.setForeground(c.online ? ACCENT : TEXT_MUTED);

            unreadLbl.setText(c.unread > 0 ? "(" + c.unread + ")" : "");
            setBackground(isSelected ? new Color(0xF0, 0xF2, 0xF5) : Color.WHITE);
            setOpaque(true);
            return this;
        }
    }

    static class RoundedTextField extends JTextField {
        private final String placeholder;
        private final Color bgColor;

        RoundedTextField(String placeholder) {
            this(placeholder, SEARCH_BG);
        }

        RoundedTextField(String placeholder, Color bgColor) {
            this.placeholder = placeholder;
            this.bgColor = bgColor;
            setOpaque(false);
            setBorder(new EmptyBorder(9, 14, 9, 14));
            setFont(new Font("Segoe UI", Font.PLAIN, 14));
            setForeground(TEXT_DARK);
            setCaretColor(TEXT_DARK);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(bgColor);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
            g2.dispose();

            super.paintComponent(g);

            if (getText().isEmpty() && !isFocusOwner()) {
                Graphics2D g3 = (Graphics2D) g.create();
                g3.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g3.setColor(new Color(0x99, 0xA5, 0xAC));
                g3.setFont(getFont());
                FontMetrics fm = g3.getFontMetrics();
                int y = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
                g3.drawString(placeholder, getInsets().left, y);
                g3.dispose();
            }
        }
    }

    static class RoundedButton extends JButton {
        private final Color bg;

        RoundedButton(String text, Color bg, Color fg) {
            super(text);
            this.bg = bg;
            setForeground(fg);
            setFont(new Font("Segoe UI", Font.BOLD, 14));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(getModel().isPressed() ? bg.darker() : bg);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
