package airhacks.zs3.bucket.boundary;

import module java.base;
import airhacks.zs3.configuration.control.Configuration;

/// The parsed command line. Options come before the command:
/// what follows the command belongs to it, so a value may start with `-`.
record Args(boolean help, boolean version, String bucket, String prefix, List<String> words) {

    static Args from(List<String> arguments) {
        var help = false;
        var version = false;
        var bucket = Configuration.bucket();
        var prefix = Configuration.prefix();
        var remaining = new ArrayDeque<>(arguments);
        while (!remaining.isEmpty() && remaining.peek().startsWith("-")) {
            var argument = remaining.poll();
            switch (Arg.from(argument)) {
                case HELP -> help = true;
                case VERSION -> version = true;
                case BUCKET -> bucket = value(argument, remaining);
                case PREFIX -> prefix = value(argument, remaining);
                case null -> throw new IllegalArgumentException("the option '%s' is unknown".formatted(argument));
            }
        }
        return new Args(help, version, bucket, prefix, List.copyOf(remaining));
    }

    static String value(String argument, Deque<String> remaining) {
        var separator = argument.indexOf(Arg.VALUE_SEPARATOR);
        if (separator >= 0) {
            return argument.substring(separator + 1);
        }
        if (remaining.isEmpty()) {
            throw new IllegalArgumentException("the option '%s' names no value".formatted(argument));
        }
        return remaining.poll();
    }
}
