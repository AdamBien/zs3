import airhacks.zs3.bucket.boundary.BucketMap;
import airhacks.zsigv4.ZSigV4;

/// What the map refuses leaves the bucket untouched, and what S3 refuses is never taken for an absent key.
void main() throws Exception {
    record Case(String name, Class<? extends Exception> expected, int requests, Consumer<BucketMap> operation) {}
    var untouched = List.of(
        new Case("clear", UnsupportedOperationException.class, 0, Map::clear),
        new Case("containsValue", UnsupportedOperationException.class, 0, m -> m.containsValue("1")),
        new Case("empty key", IllegalArgumentException.class, 0, m -> m.remove("")),
        new Case("dot segments", IllegalArgumentException.class, 0, m -> m.store("../other-bucket/k", "1")),
        new Case("null value", NullPointerException.class, 0, m -> m.store("k", null)),
        new Case("null key", NullPointerException.class, 0, m -> m.store(null, "1")),
        new Case("clear keys", UnsupportedOperationException.class, 1, m -> m.keySet().clear()),
        new Case("clear entries", UnsupportedOperationException.class, 1, m -> m.entrySet().clear()),
        new Case("retain no values", UnsupportedOperationException.class, 2, m -> m.values().retainAll(Set.of())),
        new Case("no UTF-8 text", UncheckedIOException.class, 1, m -> m.get("binary")));
    try (var s3 = new FakeS3()) {
        s3.put("a", "1");
        s3.objects.put("binary", new byte[] {(byte) 0xff, (byte) 0xfe});
        var bucket = new BucketMap(ZSigV4.from(s3.environment()), "fake-bucket", "");
        for (var c : untouched) {
            s3.requestCount();
            refused(c.name(), c.expected(), () -> c.operation().accept(bucket));
            var requests = s3.requestCount();
            assert requests == c.requests() : "%s: expected %d requests but got %d".formatted(c.name(), c.requests(), requests);
            assert s3.objects.size() == 2 : c.name() + ": expected the bucket untouched but got " + s3.objects.keySet();
        }

        var missing = new BucketMap(ZSigV4.from(s3.environment()), "missing-bucket", "");
        refused("get, missing bucket", ZSigV4.Failure.class, () -> missing.get("k"));
        refused("containsKey, missing bucket", ZSigV4.Failure.class, () -> missing.containsKey("k"));
        refused("putIfAbsent, missing bucket", ZSigV4.Failure.class, () -> missing.putIfAbsent("k", "1"));
        refused("isEmpty, missing bucket", ZSigV4.Failure.class, missing::isEmpty);
        refused("bucket name with a path", IllegalArgumentException.class,
            () -> new BucketMap(ZSigV4.from(s3.environment()), "bucket/other", ""));
    }
}

void refused(String name, Class<? extends Exception> expected, Runnable operation) {
    try {
        operation.run();
    } catch (Exception e) {
        assert expected.isInstance(e) : "%s: expected %s but got %s".formatted(name, expected.getSimpleName(), e);
        return;
    }
    throw new AssertionError(name + ": expected " + expected.getSimpleName());
}
