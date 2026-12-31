import airhacks.zs3.bucket.boundary.BucketCommands;
import airhacks.zs3.configuration.control.ZCfg;

/// Each row runs one command line against a bucket holding `config/a=1`.
void main() throws Exception {
    var version = Files.readString(Path.of("version.txt"));
    record Case(List<String> line, int status, String output, String report, String after) {}
    var bucket = "-bucket:fake-bucket";
    var prefix = "-prefix:config/";
    var cases = List.of(
        new Case(List.of(bucket, prefix, "list"), 0, "a\n", "", "1"),
        new Case(List.of("-bucket", "fake-bucket", "-prefix", "config/", "get", "a"), 0, "1", "", "1"),
        new Case(List.of("get", "a"), 0, "1", "", "1"),
        new Case(List.of("-prefix:", "list"), 0, "config/a\n", "", "1"),
        new Case(List.of("get", "b"), 1, "", "absent", "1"),
        new Case(List.of("put", "a", "-5"), 0, "", "stored 'a'", "-5"),
        new Case(List.of("putIfAbsent", "a", "2"), 1, "", "already present", "1"),
        new Case(List.of("replace", "a", "1", "2"), 0, "", "stored 'a'", "2"),
        new Case(List.of("replace", "a", "x", "2"), 1, "", "expected value", "1"),
        new Case(List.of("remove", "a"), 0, "", "removed 'a'", null),
        new Case(List.of("remove", "b"), 1, "", "absent", "1"),
        new Case(List.of("-bucket:missing-bucket", "get", "a"), 2, "", "NoSuchBucket", "1"),
        new Case(List.of("-bucket:", "list"), 2, "", "bucket is missing", "1"),
        new Case(List.of("-unknown", "list"), 2, "", "-unknown", "1"),
        new Case(List.of("-bucket"), 2, "", "names no value", "1"),
        new Case(List.of("put", "a"), 2, "", "put <key> <value>", "1"),
        new Case(List.of("-version"), 0, "zs3 " + version + "\n", "", "1"),
        new Case(List.of("drop"), 2, "", "'drop' is unknown", "1"),
        new Case(List.of(), 2, "", "command is missing", "1"));
    System.setProperty("bucket", "fake-bucket");
    System.setProperty("prefix", "config/");
    ZCfg.load("zs3-test");
    try (var s3 = new FakeS3()) {
        for (var c : cases) {
            s3.objects.clear();
            s3.put("config/a", "1");
            var outcome = BucketCommands.perform(c.line(), s3.environment());
            assert outcome.status() == c.status() && outcome.output().equals(c.output()) && outcome.report().contains(c.report())
                : "%s: expected %d '%s' '%s' but got %s".formatted(c.line(), c.status(), c.output(), c.report(), outcome);
            assert Objects.equals(c.after(), s3.text("config/a"))
                : "%s: expected stored %s but got %s".formatted(c.line(), c.after(), s3.text("config/a"));
        }
        var noAccess = BucketCommands.perform(List.of("list"), Map.of());
        assert noAccess.status() == 2 && noAccess.report().contains("AWS_ACCESS_KEY_ID") : "expected the missing access but got " + noAccess;
    }
}
