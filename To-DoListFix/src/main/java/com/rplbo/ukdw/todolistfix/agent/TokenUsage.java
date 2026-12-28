package com.rplbo.ukdw.todolistfix.agent;

import com.anthropic.models.beta.messages.BetaUsage;

/**
 * Token yang dipakai satu atau beberapa permintaan. Harganya berbeda per jenis, jadi dihitung terpisah.
 *
 * @param input token masuk yang tidak lewat cache
 */
public record TokenUsage(long input, long cacheWrite, long cacheRead, long output) {

    public static final TokenUsage NONE = new TokenUsage(0, 0, 0, 0);

    public TokenUsage plus(BetaUsage u) {
        return new TokenUsage(input + u.inputTokens(), cacheWrite + u.cacheCreationInputTokens().orElse(0L),
                cacheRead + u.cacheReadInputTokens().orElse(0L), output + u.outputTokens());
    }

    /** Untuk file log. */
    @Override
    public String toString() {
        return "token: input " + input + ", cache ditulis " + cacheWrite + ", cache dibaca " + cacheRead + ", output " + output;
    }
}
