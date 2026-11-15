package test;

import ie.tus.carpark.PasswordUtil;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class PasswordUtilTest {
    @Test
    public void acceptsTheCorrectPasswordAndRejectsTheWrongOne() throws Exception {
        char[] password = "test-password-123".toCharArray();
        String hash = PasswordUtil.hashPassword(password);

        assertTrue(PasswordUtil.verifyPassword(password, hash));
        assertFalse(PasswordUtil.verifyPassword("different-password".toCharArray(), hash));
    }

    @Test
    public void hashingTheSamePasswordTwiceProducesDifferentHashes() throws Exception {
        char[] password = "test-password-123".toCharArray();

        assertNotEquals(PasswordUtil.hashPassword(password), PasswordUtil.hashPassword(password));
    }

    @Test
    public void rejectsAnInvalidHashFormat() throws Exception {
        assertFalse(PasswordUtil.verifyPassword("test-password-123".toCharArray(), "invalid-hash"));
    }
}
