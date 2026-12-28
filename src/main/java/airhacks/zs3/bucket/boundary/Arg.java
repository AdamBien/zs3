package airhacks.zs3.bucket.boundary;

import module java.base;

enum Arg {
    BUCKET("-bucket", "bucket to use, else the configured one"),
    PREFIX("-prefix", "start of all keys, e.g. config/, else the configured one"),
    HELP("-help", "show this help"),
    VERSION("-version", "show the version");

    static final char VALUE_SEPARATOR = ':';

    String option;
    String description;

    Arg(String option, String description) {
        this.option = option;
        this.description = description;
    }

    boolean matches(String argument) {
        return this.option.equals(argument) || argument.startsWith(this.option + VALUE_SEPARATOR);
    }

    /// `null` when the argument is no option.
    static Arg from(String argument) {
        return Stream.of(values())
                .filter(arg -> arg.matches(argument))
                .findFirst()
                .orElse(null);
    }

    static String usage() {
        return Stream.of(values())
                .map(arg -> "  %-36s %s".formatted(arg.option, arg.description))
                .collect(Collectors.joining("\n"));
    }
}
