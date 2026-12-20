package com.campusresolve.ui;

import com.campusresolve.model.User;
import com.campusresolve.service.ApiClient;
import com.campusresolve.service.AuthService;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.function.Consumer;

/**
 * Role-based login window with PBKDF2-backed authentication and clearly labeled
 * synthetic demo account quick-fill buttons for testing and interviews.
 */
public class LoginFrame extends JFrame {

    private final AuthService authService;
    private final Consumer<User> onLoginSuccess;
    private final java.util.function.BiConsumer<User, ApiClient> onApiLoginSuccess;

    private final JComboBox<String> modeCombo = new JComboBox<>(new String[]{
            "Offline SQLite Demo Mode (Local)",
            "Connected Cloud API Mode (Render / Local)"
    });
    private final JComboBox<String> apiUrlCombo = new JComboBox<>(new String[]{
            ApiClient.DEFAULT_CLOUD_API_URL,
            ApiClient.DEFAULT_LOCAL_API_URL
    });
    private final JTextField userIdField = new JTextField();
    private final JPasswordField passwordField = new JPasswordField();
    private final JLabel errorLabel = new JLabel(" ");
    private final JButton loginButton = new JButton("Sign In");

    public LoginFrame(AuthService authService, Consumer<User> onLoginSuccess) {
        this(authService, onLoginSuccess, null);
    }

    public LoginFrame(AuthService authService, Consumer<User> onLoginSuccess,
                      java.util.function.BiConsumer<User, ApiClient> onApiLoginSuccess) {
        super("CampusResolve — Sign In");
        this.authService = authService;
        this.onLoginSuccess = onLoginSuccess;
        this.onApiLoginSuccess = onApiLoginSuccess;

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(940, 580);
        setMinimumSize(new Dimension(860, 540));
        setLocationRelativeTo(null);
        setLayout(new GridLayout(1, 2));

        add(buildBrandSide());
        add(buildFormSide());
        getRootPane().setDefaultButton(loginButton);
    }

    private JPanel buildBrandSide() {
        JPanel left = new JPanel(new BorderLayout());
        left.setBackground(Theme.NAVY_DARK);
        left.setBorder(BorderFactory.createEmptyBorder(44, 38, 36, 38));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JLabel title = new JLabel("CAMPUSRESOLVE");
        title.setFont(new Font("Segoe UI", Font.BOLD, 28));
        title.setForeground(Color.WHITE);

        JLabel subtitle = new JLabel("Smart Campus Issue Analysis System");
        subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 15));
        subtitle.setForeground(Theme.BLUE_ACCENT);

        JLabel pitch = new JLabel("<html><div style='width:310px; line-height:1.45;'>"
                + "Role-based campus maintenance workflow powered by transparent Python analysis, "
                + "TF-IDF duplicate detection, and complete resolution tracking."
                + "</div></html>");
        pitch.setFont(Theme.FONT_BODY);
        pitch.setForeground(Theme.TEXT_ON_DARK);

        top.add(title);
        top.add(Box.createVerticalStrut(6));
        top.add(subtitle);
        top.add(Box.createVerticalStrut(24));
        top.add(pitch);
        top.add(Box.createVerticalStrut(28));

        // Workflow steps card
        JPanel flow = new JPanel();
        flow.setOpaque(false);
        flow.setLayout(new BoxLayout(flow, BoxLayout.Y_AXIS));
        flow.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 3, 0, 0, Theme.BLUE_ACCENT),
                BorderFactory.createEmptyBorder(4, 14, 4, 0)
        ));
        addFlowLine(flow, "1. Student / Faculty", "Submit issue with building, floor & room");
        addFlowLine(flow, "2. Python Analysis", "Category, priority reason & duplicate scores");
        addFlowLine(flow, "3. Administrator", "Human review & assign maintenance staff");
        addFlowLine(flow, "4. Maintenance Staff", "Update status & record resolution remarks");
        addFlowLine(flow, "5. Live Tracking", "Student views status & completion timestamp");
        top.add(flow);

        left.add(top, BorderLayout.CENTER);

        JLabel footer = new JLabel("SQLite Local Storage · Optional MySQL · PBKDF2 Auth");
        footer.setFont(Theme.FONT_SMALL);
        footer.setForeground(Theme.TEXT_ON_DARK_MUTED);
        left.add(footer, BorderLayout.SOUTH);
        return left;
    }

    private void addFlowLine(JPanel parent, String heading, String detail) {
        JLabel h = new JLabel(heading);
        h.setFont(Theme.FONT_BODY_BOLD);
        h.setForeground(Color.WHITE);
        JLabel d = new JLabel(detail);
        d.setFont(Theme.FONT_SMALL);
        d.setForeground(Theme.TEXT_ON_DARK_MUTED);
        parent.add(h);
        parent.add(d);
        parent.add(Box.createVerticalStrut(9));
    }

    private JPanel buildFormSide() {
        JPanel right = new JPanel(new BorderLayout());
        right.setBackground(Color.WHITE);
        right.setBorder(BorderFactory.createEmptyBorder(38, 42, 28, 42));

        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        JLabel heading = new JLabel("Welcome back");
        heading.setFont(Theme.FONT_TITLE);
        heading.setForeground(Theme.TEXT_PRIMARY);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel sub = new JLabel("Sign in using your Student, Faculty, Staff, or Admin ID.");
        sub.setFont(Theme.FONT_SUBTITLE);
        sub.setForeground(Theme.TEXT_MUTED);
        sub.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel idLabel = new JLabel("Student / Employee ID");
        idLabel.setFont(Theme.FONT_BODY_BOLD);
        idLabel.setForeground(Theme.TEXT_SECONDARY);
        idLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        userIdField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        userIdField.setPreferredSize(new Dimension(320, 38));
        userIdField.putClientProperty("JTextField.placeholderText", "e.g., STU-1001, ADMIN-01, STAFF-01");
        userIdField.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel pwLabel = new JLabel("Password");
        pwLabel.setFont(Theme.FONT_BODY_BOLD);
        pwLabel.setForeground(Theme.TEXT_SECONDARY);
        pwLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        passwordField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        passwordField.setPreferredSize(new Dimension(320, 38));
        passwordField.putClientProperty("JTextField.placeholderText", "Enter your password");
        passwordField.setAlignmentX(Component.LEFT_ALIGNMENT);

        errorLabel.setFont(Theme.FONT_SMALL.deriveFont(Font.BOLD));
        errorLabel.setForeground(Theme.RED_TEXT);
        errorLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        loginButton.setBackground(Theme.BLUE_PRIMARY);
        loginButton.setForeground(Color.WHITE);
        loginButton.setFont(Theme.FONT_BODY_BOLD);
        loginButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        loginButton.setPreferredSize(new Dimension(320, 40));
        loginButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        loginButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        loginButton.addActionListener(e -> attemptLogin());

        form.add(heading);
        form.add(Box.createVerticalStrut(4));
        form.add(sub);
        form.add(Box.createVerticalStrut(14));

        if (onApiLoginSuccess != null) {
            JLabel modeLabel = new JLabel("Connection Mode");
            modeLabel.setFont(Theme.FONT_SMALL.deriveFont(Font.BOLD));
            modeLabel.setForeground(Theme.TEXT_SECONDARY);
            modeLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            modeCombo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
            modeCombo.setAlignmentX(Component.LEFT_ALIGNMENT);
            apiUrlCombo.setEditable(true);
            apiUrlCombo.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));
            apiUrlCombo.setAlignmentX(Component.LEFT_ALIGNMENT);
            apiUrlCombo.setVisible(false);
            modeCombo.addActionListener(e -> apiUrlCombo.setVisible(modeCombo.getSelectedIndex() == 1));
            form.add(modeLabel);
            form.add(Box.createVerticalStrut(3));
            form.add(modeCombo);
            form.add(Box.createVerticalStrut(4));
            form.add(apiUrlCombo);
            form.add(Box.createVerticalStrut(10));
        }

        form.add(idLabel);
        form.add(Box.createVerticalStrut(5));
        form.add(userIdField);
        form.add(Box.createVerticalStrut(12));
        form.add(pwLabel);
        form.add(Box.createVerticalStrut(5));
        form.add(passwordField);
        form.add(Box.createVerticalStrut(8));
        form.add(errorLabel);
        form.add(Box.createVerticalStrut(10));
        form.add(loginButton);
        form.add(Box.createVerticalStrut(22));

        // Synthetic Demo Accounts Quick-Fill Panel
        JPanel demoBox = new JPanel(new BorderLayout(0, 8));
        demoBox.setBackground(new Color(0xF8, 0xFA, 0xFC));
        demoBox.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER_SUBTLE, 1, true),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)
        ));
        demoBox.setAlignmentX(Component.LEFT_ALIGNMENT);
        demoBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, 195));

        JLabel demoTitle = new JLabel("SYNTHETIC DEMO ACCOUNTS (Click to autofill)");
        demoTitle.setFont(new Font("Segoe UI", Font.BOLD, 11));
        demoTitle.setForeground(Theme.ORANGE_TEXT);
        demoBox.add(demoTitle, BorderLayout.NORTH);

        JPanel demoGrid = new JPanel(new GridLayout(3, 2, 8, 6));
        demoGrid.setOpaque(false);
        demoGrid.add(demoButton("Student: STU-1001", "STU-1001", "Student@123"));
        demoGrid.add(demoButton("Faculty: FAC-2001", "FAC-2001", "Faculty@123"));
        demoGrid.add(demoButton("Admin: ADMIN-01", "ADMIN-01", "Admin@123"));
        demoGrid.add(demoButton("Staff: STAFF-01 (Elec)", "STAFF-01", "Staff@123"));
        demoGrid.add(demoButton("Staff: STAFF-02 (Plumb)", "STAFF-02", "Staff@123"));
        demoGrid.add(demoButton("Staff: STAFF-03 (Net)", "STAFF-03", "Staff@123"));
        demoBox.add(demoGrid, BorderLayout.CENTER);

        JLabel demoNote = new JLabel("<html><span style='color:#64748B;'>Passwords are stored as salted PBKDF2-HMAC-SHA256 hashes in SQLite.</span></html>");
        demoNote.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        demoBox.add(demoNote, BorderLayout.SOUTH);

        form.add(demoBox);
        right.add(form, BorderLayout.CENTER);
        return right;
    }

    private JButton demoButton(String label, String id, String password) {
        JButton btn = new JButton(label);
        btn.setFont(Theme.FONT_SMALL);
        btn.setHorizontalAlignment(SwingConstants.LEFT);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.addActionListener(e -> {
            userIdField.setText(id);
            passwordField.setText(password);
            errorLabel.setText(" ");
        });
        return btn;
    }

    private void attemptLogin() {
        String id = userIdField.getText().trim();
        String pw = new String(passwordField.getPassword());
        if (onApiLoginSuccess != null && modeCombo.getSelectedIndex() == 1) {
            Object rawUrl = apiUrlCombo.getEditor().getItem();
            String url = rawUrl == null ? ApiClient.DEFAULT_CLOUD_API_URL : rawUrl.toString().trim();
            loginButton.setEnabled(false);
            errorLabel.setText("Connecting to server (may take ~30s on free-tier wake-up)...");
            new javax.swing.SwingWorker<User, Void>() {
                private ApiClient client;
                private Exception err;
                @Override protected User doInBackground() {
                    try {
                        client = new ApiClient(url);
                        return client.login(id, pw);
                    } catch (Exception ex) {
                        err = ex;
                        return null;
                    }
                }
                @Override protected void done() {
                    loginButton.setEnabled(true);
                    if (err != null) {
                        errorLabel.setText("API login failed: " + err.getMessage());
                        return;
                    }
                    try {
                        User user = get();
                        errorLabel.setText(" ");
                        passwordField.setText("");
                        dispose();
                        onApiLoginSuccess.accept(user, client);
                    } catch (Exception ex) {
                        errorLabel.setText("Login error: " + ex.getMessage());
                    }
                }
            }.execute();
            return;
        }
        try {
            User user = authService.authenticate(id, pw);
            errorLabel.setText(" ");
            passwordField.setText("");
            dispose();
            onLoginSuccess.accept(user);
        } catch (IllegalArgumentException ex) {
            errorLabel.setText(ex.getMessage());
        } catch (Exception ex) {
            errorLabel.setText("Login error: " + ex.getMessage());
        }
    }
}
