import airhacks.zs3.bucket.boundary.BucketMap;
import airhacks.zsigv4.ZSigV4;

static final int WRITERS = 8;
static final int INCREMENTS = 10;

/// A writer that was faster is never overwritten unseen: the operation decides again on what the rival left.
void main() throws Exception {
    record Case(String name, String before, String rival, Function<BucketMap, Object> operation, Object answer, String after) {}
    var cases = List.of(
        new Case("putIfAbsent loses", null, "r", m -> m.putIfAbsent("k", "2"), "r", "r"),
        new Case("put answers the value of the rival", "1", "r", m -> m.put("k", "2"), "r", "2"),
        new Case("put on absent answers the value of the rival", null, "r", m -> m.put("k", "2"), "r", "2"),
        new Case("put after the rival removed", "1", null, m -> m.put("k", "2"), null, "2"),
        new Case("replace expected loses", "1", "r", m -> m.replace("k", "1", "2"), false, "r"),
        new Case("replace after the rival removed", "1", null, m -> m.replace("k", "2"), null, null),
        new Case("remove expected loses", "1", "r", m -> m.remove("k", "1"), false, "r"),
        new Case("remove answers the value of the rival", "1", "r", m -> m.remove("k"), "r", null),
        new Case("merge includes the rival", "1", "r", m -> m.merge("k", "2", String::concat), "r2", "r2"));
    try (var s3 = new FakeS3()) {
        var bucket = new BucketMap(ZSigV4.from(s3.environment()), "fake-bucket", "");
        for (var c : cases) {
            write(s3, c.before());
            s3.rival.set(() -> write(s3, c.rival()));
            var answer = c.operation().apply(bucket);
            assert s3.rival.get() == null : c.name() + ": the operation sent no conditional request";
            assert Objects.equals(c.answer(), answer) : "%s: expected answer %s but got %s".formatted(c.name(), c.answer(), answer);
            assert Objects.equals(c.after(), s3.text("k")) : "%s: expected stored %s but got %s".formatted(c.name(), c.after(), s3.text("k"));
        }
        undecidedConflictIsRepeated(s3, bucket);
        noIncrementIsLost(s3, bucket);
    }
}

/// S3 answers 409 when it cannot decide between two writers; the key may still be absent.
void undecidedConflictIsRepeated(FakeS3 s3, BucketMap bucket) {
    s3.objects.clear();
    s3.refusal.set("ConditionalRequestConflict");
    var answer = bucket.putIfAbsent("k", "2");
    assert answer == null && "2".equals(s3.text("k")) : "expected the write to be repeated but got %s, stored %s".formatted(answer, s3.text("k"));
}

void noIncrementIsLost(FakeS3 s3, BucketMap bucket) throws Exception {
    s3.objects.clear();
    try (var writers = Executors.newVirtualThreadPerTaskExecutor()) {
        var done = writers.invokeAll(Collections.nCopies(WRITERS, () -> {
            for (var i = 0; i < INCREMENTS; i++) {
                bucket.merge("counter", "1", (a, b) -> String.valueOf(Integer.parseInt(a) + Integer.parseInt(b)));
            }
            return true;
        }));
        for (var writer : done) {
            writer.get();
        }
    }
    var expected = String.valueOf(WRITERS * INCREMENTS);
    assert expected.equals(s3.text("counter")) : "expected %s but got %s".formatted(expected, s3.text("counter"));
}

void write(FakeS3 s3, String text) {
    if (text == null) {
        s3.objects.remove("k");
    } else {
        s3.put("k", text);
    }
}
