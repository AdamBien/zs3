package airhacks.zs3.bucket.boundary;

import module java.base;

enum Command {
    LIST("list", List.of(), "print the keys, one per line"),
    GET("get", List.of("key"), "print the value"),
    PUT("put", List.of("key", "value"), "store the value, replacing a present one"),
    PUT_IF_ABSENT("putIfAbsent", List.of("key", "value"), "store the value if the key is absent"),
    REPLACE("replace", List.of("key", "expected", "value"), "store the value if the key holds the expected one"),
    REMOVE("remove", List.of("key"), "remove the key and its value");

    String word;
    List<String> operands;
    String description;

    Command(String word, List<String> operands, String description) {
        this.word = word;
        this.operands = operands;
        this.description = description;
    }

    static Command from(List<String> words) {
        if (words.isEmpty()) {
            throw new IllegalArgumentException("the command is missing");
        }
        var command = Stream.of(values())
                .filter(candidate -> candidate.word.equals(words.getFirst()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("the command '%s' is unknown".formatted(words.getFirst())));
        if (words.size() - 1 != command.operands.size()) {
            throw new IllegalArgumentException("expected: " + command.syntax());
        }
        return command;
    }

    String syntax() {
        return Stream.concat(Stream.of(this.word), this.operands.stream().map("<%s>"::formatted))
                .collect(Collectors.joining(" "));
    }

    static String usage() {
        return Stream.of(values())
                .map(command -> "  %-36s %s".formatted(command.syntax(), command.description))
                .collect(Collectors.joining("\n"));
    }
}
