package com.crossborder.copilot.interfaces.dto;

import java.time.Instant;

public final class SandboxDtos {

    private SandboxDtos() {}

    public record ResetResult(boolean success, String message, Instant resetAt) {}
}
