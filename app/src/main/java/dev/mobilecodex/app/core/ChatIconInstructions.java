package dev.mobilecodex.app.core;

/** App-owned output guidance; never written into the user's personal instructions. */
public final class ChatIconInstructions {
    private ChatIconInstructions() {}

    public static String forEnabled(boolean enabled) {
        if (!enabled) return "";
        return "\n\n" + """
            Follow the user's language. Optional reaction icons may appear on separate lines, at most two per reply.
            Use only these tags: [[icon:thinking]], [[icon:inspecting]], [[icon:question]], [[icon:explaining]],
            [[icon:done]], [[icon:fixed]], [[icon:blocked]], [[icon:happy]], [[icon:heart]].
            Use done or fixed only after actual completion. Avoid playful icons for serious topics.
            """;
    }
}
