package com.group18.travel;

import java.awt.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

public class LoginFrame extends JFrame {
    private final TravelService service = new TravelService();
    private final JTextField usernameField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);
    private final JLabel messageLabel = new JLabel(" ");

    public LoginFrame() {
        super("Travel Reservation - Login");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(440, 260);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());

        JPanel content = new JPanel(new GridBagLayout());
        content.setBorder(new EmptyBorder(20, 24, 20, 24));
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(6, 6, 6, 6);
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.anchor = GridBagConstraints.WEST;

        JLabel title = new JLabel("Online Travel Reservation System");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
        gc.gridx = 0; gc.gridy = 0; gc.gridwidth = 2;
        content.add(title, gc);
        gc.gridwidth = 1;

        gc.gridx = 0; gc.gridy = 1;
        content.add(new JLabel("Username:"), gc);
        gc.gridx = 1;
        content.add(usernameField, gc);

        gc.gridx = 0; gc.gridy = 2;
        content.add(new JLabel("Password:"), gc);
        gc.gridx = 1;
        content.add(passwordField, gc);

        JButton loginBtn = new JButton("Log In");
        gc.gridx = 0; gc.gridy = 3; gc.gridwidth = 2;
        content.add(loginBtn, gc);

        messageLabel.setForeground(new Color(180, 30, 30));
        gc.gridy = 4;
        content.add(messageLabel, gc);

        loginBtn.addActionListener(e -> tryLogin());
        getRootPane().setDefaultButton(loginBtn);

        add(content, BorderLayout.CENTER);
    }

    private void tryLogin() {
        String u = usernameField.getText().trim();
        String p = new String(passwordField.getPassword());
        if (u.isEmpty() || p.isEmpty()) {
            messageLabel.setText("Please enter both username and password.");
            return;
        }
        try {
            Session s = service.login(u, p);
            if (s == null) {
                messageLabel.setText("Wrong credentials. Please try again.");
                passwordField.setText("");
                return;
            }
            messageLabel.setText(" ");
            new TravelReservationApp(s).setVisible(true);
            dispose();
        } catch (Exception ex) {
            messageLabel.setText("Login error: " + ex.getMessage());
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
    }
}