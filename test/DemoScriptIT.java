/// Each row runs the script `zs3` against a bucket holding `a=1` and `b=2`.
record Case(List<String> line, int status, String output, String after) {}

void main() {
    var bucket = FakeS3.BUCKET;
    var cases = List.of(
        new Case(List.of(bucket, "list"), 0, "a\nb\n", "1"),
        new Case(List.of(bucket, "get", "a"), 0, "1\n", "1"),
        new Case(List.of(bucket, "get", "c"), 1, "not applied", "1"),
        new Case(List.of(bucket, "put", "a", "-5"), 0, "", "-5"),
        new Case(List.of(bucket, "putIfAbsent", "a", "2"), 1, "not applied", "1"),
        new Case(List.of(bucket, "replace", "a", "1", "2"), 0, "", "2"),
        new Case(List.of(bucket, "replace", "a", "x", "2"), 1, "not applied", "1"),
        new Case(List.of(bucket, "remove", "a"), 0, "", null),
        new Case(List.of("missing-bucket", "get", "a"), 2, "NoSuchBucket", "1"),
        new Case(List.of(bucket, "put", "a"), 2, "Usage:", "1"),
        new Case(List.of(bucket), 2, "Usage:", "1"));
    cases.parallelStream().forEach(this::verify);
}

void verify(Case c) {
    try (var s3 = new FakeS3()) {
        s3.put("a", "1");
        s3.put("b", "2");
        var process = start(c.line(), s3.environment());
        if (!process.waitFor(Duration.ofSeconds(60))) {
            process.destroyForcibly();
            throw new AssertionError("%s did not finish".formatted(c.line()));
        }
        var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assert process.exitValue() == c.status() && matches(c, output)
            : "%s: expected %d '%s' but got %d '%s'".formatted(c.line(), c.status(), c.output(), process.exitValue(), output);
        assert Objects.equals(c.after(), s3.text("a"))
            : "%s: expected stored %s but got %s".formatted(c.line(), c.after(), s3.text("a"));
    } catch (IOException | InterruptedException e) {
        throw new IllegalStateException("%s was not run".formatted(c.line()), e);
    }
}

/// What a successful command prints is content, a report only has to name the reason.
boolean matches(Case c, String output) {
    return c.status() == 0 ? output.equals(c.output()) : output.contains(c.output());
}

Process start(List<String> line, Map<String, String> environment) throws IOException {
    var command = Stream.concat(Stream.of("./zs3"), line.stream()).toList();
    var builder = new ProcessBuilder(command).redirectErrorStream(true);
    builder.environment().keySet().removeIf(variable -> variable.startsWith("AWS_"));
    builder.environment().putAll(environment);
    return builder.start();
}
