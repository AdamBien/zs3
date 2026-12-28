import airhacks.zs3.bucket.boundary.BucketMap;
import airhacks.zsigv4.ZSigV4;

/// Every operation on a single key answers and stores what a ConcurrentHashMap would.
void main() throws Exception {
    record Case(String name, String before, Function<ConcurrentMap<String, String>, Object> operation) {}
    var cases = List.of(
        new Case("get absent", null, m -> m.get("k")),
        new Case("get present", "1", m -> m.get("k")),
        new Case("get empty value", "", m -> m.get("k")),
        new Case("getOrDefault absent", null, m -> m.getOrDefault("k", "d")),
        new Case("containsKey absent", null, m -> m.containsKey("k")),
        new Case("containsKey empty value", "", m -> m.containsKey("k")),
        new Case("put absent", null, m -> m.put("k", "2")),
        new Case("put present", "1", m -> m.put("k", "2")),
        new Case("putIfAbsent absent", null, m -> m.putIfAbsent("k", "2")),
        new Case("putIfAbsent present", "1", m -> m.putIfAbsent("k", "2")),
        new Case("replace absent", null, m -> m.replace("k", "2")),
        new Case("replace present", "1", m -> m.replace("k", "2")),
        new Case("replace expected", "1", m -> m.replace("k", "1", "2")),
        new Case("replace unexpected", "1", m -> m.replace("k", "x", "2")),
        new Case("replace expected absent", null, m -> m.replace("k", "1", "2")),
        new Case("remove absent", null, m -> m.remove("k")),
        new Case("remove present", "1", m -> m.remove("k")),
        new Case("remove expected", "1", m -> m.remove("k", "1")),
        new Case("remove unexpected", "1", m -> m.remove("k", "x")),
        new Case("computeIfAbsent absent", null, m -> m.computeIfAbsent("k", k -> k + "!")),
        new Case("compute to null", "1", m -> m.compute("k", (k, v) -> null)),
        new Case("merge present", "1", m -> m.merge("k", "2", String::concat)),
        new Case("umlaut and emoji", "äöü 🚀", m -> m.put("k", "ß 🎉")));
    try (var s3 = new FakeS3()) {
        var bucket = new BucketMap(ZSigV4.from(s3.environment()), "fake-bucket", "config/");
        for (var c : cases) {
            var reference = new ConcurrentHashMap<String, String>();
            s3.objects.clear();
            if (c.before() != null) {
                reference.put("k", c.before());
                s3.put("config/k", c.before());
            }
            var expected = c.operation().apply(reference);
            var actual = c.operation().apply(bucket);
            assert Objects.equals(expected, actual) : "%s: expected answer %s but got %s".formatted(c.name(), expected, actual);
            assert Objects.equals(reference.get("k"), s3.text("config/k"))
                : "%s: expected stored %s but got %s".formatted(c.name(), reference.get("k"), s3.text("config/k"));
        }
        bucket.store("k", "stored");
        assert "stored".equals(s3.text("config/k")) : "expected 'stored' but got " + s3.text("config/k");
    }
}
