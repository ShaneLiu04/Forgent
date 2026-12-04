package com.simon.agentcraft.openclaw.interop;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CallbackSignatureTest {

    private static final String SECRET = "unit-test-hmac-secret";
    private static final long NOW = 1_800_000_000L;

    private static AgentInteropProtocol.AgentTaskResult result(String output) {
        return AgentInteropProtocol.AgentTaskResult.builder()
                .taskId("task-1").status("COMPLETED").output(output).build();
    }

    @Test
    void acceptsValidSignature() {
        String sig = CallbackSignature.sign(SECRET, "agent-a", NOW, result("ok"));
        assertTrue(CallbackSignature.verify(SECRET, "agent-a", String.valueOf(NOW), sig, result("ok"), NOW + 10, 300));
    }

    @Test
    void rejectsTamperedOutput() {
        String sig = CallbackSignature.sign(SECRET, "agent-a", NOW, result("ok"));
        assertFalse(CallbackSignature.verify(SECRET, "agent-a", String.valueOf(NOW), sig, result("forged"), NOW, 300));
    }

    @Test
    void rejectsOtherAgent() {
        String sig = CallbackSignature.sign(SECRET, "agent-a", NOW, result("ok"));
        assertFalse(CallbackSignature.verify(SECRET, "agent-b", String.valueOf(NOW), sig, result("ok"), NOW, 300));
    }

    @Test
    void rejectsReplayOutsideWindow() {
        String sig = CallbackSignature.sign(SECRET, "agent-a", NOW, result("ok"));
        assertFalse(CallbackSignature.verify(SECRET, "agent-a", String.valueOf(NOW), sig, result("ok"), NOW + 301, 300));
    }

    @Test
    void rejectsWhenSecretMissing() {
        String sig = CallbackSignature.sign(SECRET, "agent-a", NOW, result("ok"));
        assertFalse(CallbackSignature.verify("", "agent-a", String.valueOf(NOW), sig, result("ok"), NOW, 300));
        assertFalse(CallbackSignature.verify(SECRET, "agent-a", "not-a-number", sig, result("ok"), NOW, 300));
    }
}
