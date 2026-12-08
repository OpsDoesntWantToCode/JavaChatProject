package admin.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;

class AdminClientExceptionTest {
    @Test
    void messageOfUnwrapsCompletionException() {
        assertEquals("x", AdminClientException.messageOf(
                new CompletionException(new AdminClientException("x", false))));
    }

    @Test
    void messageOfUnknownErrorIsGeneric() {
        assertEquals("Thao tác thất bại.", AdminClientException.messageOf(new RuntimeException("boom")));
    }

    @Test
    void isNetworkFollowsFlagThroughTwoWrappers() {
        Throwable network = new CompletionException(new CompletionException(new AdminClientException("n", true)));
        Throwable business = new CompletionException(new CompletionException(new AdminClientException("b", false)));
        assertTrue(AdminClientException.isNetwork(network));
        assertFalse(AdminClientException.isNetwork(business));
        assertFalse(AdminClientException.isNetwork(new RuntimeException()));
    }
}
