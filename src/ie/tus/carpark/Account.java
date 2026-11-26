package ie.tus.carpark;
import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;

public class Account extends JFrame implements ActionListener{

	private JLabel title;
	
	// For logging in
	private JLabel loginUsername;
	private JLabel loginPassword;
	
	private JTextField loginUsernameField;
	private JPasswordField loginPasswordField;
	private JButton loginButton;
	
	// For registering
	private JLabel registerUsername;
	private JLabel registerPassword;
	private JLabel registerConfirmPassword;
    private final JLabel registerEmail = new JLabel("Email");
    private final JTextField registerEmailField = new JTextField();
	private final JLabel registerRole = new JLabel("Register as");
	private final JComboBox<String> registerRoleField =
			new JComboBox<>(new String[] { "Select a role", "Student", "Staff" });
	
	private JTextField registerUsernameField;
	private JLabel registerPasswordField;
	private JPasswordField registerPasswordConfirmField;
	
	private JButton registerButton;
	private JButton createAccountButton;
	
	private JPanel titlePanel;
	private JPanel centerPanel;
	private JPanel buttonPanel;
	private String typedPassword = "";
	private String typedConfirmPassword = "";
	private boolean deleting = false;
	private int charsPassword = 0;
	
	// Events
	private final java.util.function.Consumer<String> onLoginSuccess;
	
	public Account(java.util.function.Consumer<String> onLoginSuccess) {
		this.onLoginSuccess = onLoginSuccess;
		
		setSize(400,175);
		
		titlePanel = new JPanel();
		centerPanel = new JPanel(new GridLayout(0,2,6,6));
		buttonPanel = new JPanel();
		
		title = new JLabel("Log In");
		loginUsername = new JLabel("Username: ");
		loginPassword = new JLabel("Password: ");
		loginUsernameField = new JTextField("Enter Username Here..");
		loginPasswordField = new JPasswordField("Enter Password Here..");
		loginButton = new JButton("Login");
		createAccountButton =  new JButton("Create an Account");
		registerPassword = new JLabel("Password: ");
		registerConfirmPassword = new JLabel("Confirm Password");
		registerPasswordConfirmField = new JPasswordField("Confirm Password Here..");
		registerButton = new JButton("Register");
		
	
		setLoginScreen();
		
		createAccountButton.addActionListener(this);
		setVisible(true);
		
		registerButton.addActionListener(this);
		loginUsernameField.addActionListener(this);
		loginPasswordField.addActionListener(this);
		registerPasswordConfirmField.addActionListener(this);
		loginUsernameField.addActionListener(this);
		loginButton.addActionListener(e -> {

		    String username = loginUsernameField.getText().trim();
		    char[] password = loginPasswordField.getPassword();

		    if (username.isEmpty() || password.length == 0) {
		        JOptionPane.showMessageDialog(null,
		            "Please enter username and password.");

		        Arrays.fill(password, '\0');
		        return;
		    }

		    loginButton.setEnabled(false);

		    SwingWorker<Boolean, Void> worker =
		        new SwingWorker<>() {

		        @Override
		        protected Boolean doInBackground()
		                throws Exception {

		            try {
		                return UserRepository.login(
		                    username, password
		                );
		            } finally {
		                Arrays.fill(password, '\0');
		            }
		        }

		        @Override
		        protected void done() {

		            loginButton.setEnabled(true);

		            try {
		                boolean success = get();

		                if (success) {

		                    JOptionPane.showMessageDialog(null,
		                        "Login successful!");

		                    // Remove login screen
		                    onLoginSuccess.accept(username);
		                    dispose();
		                    
		                } else {

		                    JOptionPane.showMessageDialog(null,
		                        "Invalid username or password.");
		                }

		            } catch (Exception ex) {

		                ex.printStackTrace();

		                JOptionPane.showMessageDialog(null,
		                    "Unable to log in. Please try again.");
		            }
		        }
		    };

		    worker.execute();
		});
	}
	

	
	
	public void register() { 
		String usernameText = loginUsernameField.getText().trim();
		String role = switch (registerRoleField.getSelectedIndex()) {
			case 1 -> "student";
			case 2 -> "staff";
			default -> null;
		};
		char[] passwordText = loginPasswordField.getPassword();
		char[] confirmPasswordText = registerPasswordConfirmField.getPassword();
		
		try {
			if (role == null) {
				JOptionPane.showMessageDialog(this, "Choose Student or Staff.");
				return;
			}
			if (usernameText.isEmpty() || usernameText.equals("Enter Username Here..")
					|| passwordText.length < 12 || !Arrays.equals(passwordText, confirmPasswordText)) {
				JOptionPane.showMessageDialog(null, "Enter a username and a password of at least 12 characters and must match.");
				return;
			}
			
			String email = UserRepository.normalizeRegistrationEmail(registerEmailField.getText());
            String hash = PasswordUtil.hashPassword(passwordText);
			UserRepository.register(usernameText, hash, role, email);
            registerEmailField.setText("");
			JOptionPane.showMessageDialog(null, "Account registered..");
			loginPasswordField.setText("");
			loginUsernameField.setText("");
			registerPasswordConfirmField.setText("");
		} catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage());
            return;
        } catch (java.sql.SQLIntegrityConstraintViolationException ex) {
			JOptionPane.showMessageDialog(null, "Username Taken..");
			return;
		} catch (Exception ex) {
			ex.printStackTrace();
			JOptionPane.showMessageDialog(null, "Registration Failed, try again.");
			return;
			
		} finally {
			Arrays.fill(passwordText, '\0');
			Arrays.fill(confirmPasswordText, '\0');
		}
		
	
		
		loginUsernameField.setText("Enter Username Here..");
		loginPasswordField.setText("Enter Password Here..");
		registerPasswordConfirmField.setText("");
		setLoginScreen();
	}
	
	public void setLoginScreen() {
		title.setText("Login");
		setSize(400, 175);
		centerPanel.remove(registerEmail);
        centerPanel.remove(registerEmailField);
        centerPanel.remove(registerRole);
		centerPanel.remove(registerRoleField);
		buttonPanel.remove(registerButton);
		centerPanel.remove(registerConfirmPassword); centerPanel.remove(registerPasswordConfirmField);
		titlePanel.add(title,BorderLayout.CENTER);
		centerPanel.add(loginUsername); centerPanel.add(loginUsernameField);
		centerPanel.add(loginPassword); centerPanel.add(loginPasswordField);
		
		buttonPanel.add(loginButton);
		buttonPanel.add(createAccountButton);
		
		add(titlePanel,BorderLayout.NORTH);
		add(centerPanel,BorderLayout.CENTER);
		add(buttonPanel,BorderLayout.SOUTH);
		revalidate();
		repaint();
	}
	
	public void setRegisterScreen() {
		title.setText("Register");
		setSize(400, 285);
		registerRoleField.setSelectedIndex(0);
		buttonPanel.remove(loginButton);
		buttonPanel.remove(createAccountButton);
		titlePanel.add(title,BorderLayout.CENTER);
		centerPanel.add(loginUsername); centerPanel.add(loginUsernameField);
		centerPanel.add(loginPassword); centerPanel.add(loginPasswordField);
		centerPanel.add(registerConfirmPassword); centerPanel.add(registerPasswordConfirmField);
		registerEmail.setLabelFor(registerEmailField);
        centerPanel.add(registerEmail);
        centerPanel.add(registerEmailField);
        centerPanel.add(registerRole);
		centerPanel.add(registerRoleField);
		buttonPanel.add(registerButton);
		
		add(titlePanel,BorderLayout.NORTH);
		add(centerPanel,BorderLayout.CENTER);
		add(buttonPanel,BorderLayout.SOUTH);
		revalidate();
		repaint();
	}

	@Override
	public void actionPerformed(ActionEvent e) {
		if (e.getSource() == createAccountButton) {
			System.out.println("Clicked");
			setRegisterScreen();
			
		} else if (e.getSource() == registerButton) {
			register();
			
			
			
		} 
		
	}
	

	
}
