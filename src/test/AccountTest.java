package test;

import ie.tus.carpark.Account;
import java.awt.Component;
import java.awt.Container;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class AccountTest {
    @Test
    public void loginScreenHidesRolePicker() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Account account = new Account(username -> {});
            try {
                assertNull(findRolePicker(account.getContentPane()));
            } finally {
                account.dispose();
            }
        });
    }

    @Test
    public void registrationOffersStudentAndStaff() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Account account = new Account(username -> {});
            try {
                account.setRegisterScreen();
                JComboBox<?> roles = findRolePicker(account.getContentPane());
                assertNotNull(roles);
                assertEquals(3, roles.getItemCount());
                assertEquals("Select a role", roles.getSelectedItem());
                assertEquals("Student", roles.getItemAt(1));
                assertEquals("Staff", roles.getItemAt(2));

                account.setLoginScreen();
                assertNull(findRolePicker(account.getContentPane()));
            } finally {
                account.dispose();
            }
        });
    }

    @Test
    public void emailFieldAppearsOnlyDuringRegistration() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Account account = new Account(username -> {});
            try {
                assertNull(findEmailLabel(account.getContentPane()));

                account.setRegisterScreen();
                JLabel label = findEmailLabel(account.getContentPane());
                assertNotNull(label);
                JTextField email = (JTextField) label.getLabelFor();
                assertNotNull(email);
                assertEquals("", email.getText());

                account.setLoginScreen();
                assertNull(findEmailLabel(account.getContentPane()));
            } finally {
                account.dispose();
            }
        });
    }

    private JLabel findEmailLabel(Container container) {
        for (Component component : container.getComponents()) {
            if (component instanceof JLabel label && "Email".equals(label.getText())) {
                return label;
            }
            if (component instanceof Container nested) {
                JLabel result = findEmailLabel(nested);
                if (result != null) return result;
            }
        }
        return null;
    }

    private JComboBox<?> findRolePicker(Container container) {
        for (Component child : container.getComponents()) {
            if (child instanceof JComboBox<?> picker) {
                return picker;
            }
            if (child instanceof Container nested) {
                JComboBox<?> picker = findRolePicker(nested);
                if (picker != null) return picker;
            }
        }
        return null;
    }
}
