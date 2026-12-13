package dev.mobilecodex.app.core;

/** Output schema only: the app owns all rendering and interactions. */
public final class WidgetInstructions {
    private WidgetInstructions(){}
    public static String forEnabled(boolean enabled){
        if(!enabled)return "";
        return "\n\n"+"""
            If helpful, return one JSON object in a mobile-widget code block. Localize all visible text to the user’s language. No HTML, scripts, links, commands, automatic actions or native calls.
            Examples:
            {"kind":"calculator","title":"Calculator","inputs":[{"id":"x","label":"Quantity","min":0,"max":100,"step":1,"value":10,"unit":"items"}],"outputs":[{"label":"Total","expr":["*",["ref","x"],500],"unit":"USD"}]}
            {"kind":"checklist","title":"Checklist","items":["First","Second"]}
            {"kind":"choice","title":"Compare","options":[{"label":"A","detail":"A details"},{"label":"B","detail":"B details"}]}
            {"kind":"bar","title":"Chart","rows":[{"label":"A","value":10},{"label":"B","value":20}]}
            Use finite numbers, ["ref","inputId"], binary + - * / min max and unary round abs. Limits: 8 inputs, 6 outputs, 20 checklist items, 12 choices, 24 bars, 16 KiB total.
            """;
    }
}
