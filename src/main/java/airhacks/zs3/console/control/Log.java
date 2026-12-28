package airhacks.zs3.console.control;

import airhacks.zs3.Origin;
import java.io.PrintStream;

@Origin(url = "https://github.com/AdamBien/zcl", version = "7d72b3e")
public enum Log {

    ERROR(Color.RED, System.err),
    SUCCESS(Color.MAGENTA, System.out);

    private PrintStream out;

    enum Color {
        RED("\u001B[38;2;220;50;47m"),          // Solarized Red #dc322f
        MAGENTA("\u001B[38;2;211;54;130m");     // Solarized Magenta #d33682

        String code;

        Color(String code) {
            this.code = code;
        }
    }

    private final String value;
    private final static String RESET = "\u001B[0m";

    private Log(Color color, PrintStream out) {
        this.value = (color.code + "%s" + RESET);
        this.out = out;
    }

    String formatted(String raw) {
        return this.value.formatted(raw);
    }

    void out(String message) {
        var colored = formatted(message);
        this.out.println(colored);
    }

    public static void error(String message) {
        Log.ERROR.out(message);
    }

    public static void success(String message) {
        Log.SUCCESS.out(message);
    }
}
