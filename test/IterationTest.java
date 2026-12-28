import airhacks.zs3.bucket.boundary.BucketMap;
import airhacks.zsigv4.ZSigV4;

/// Views see all pages of the prefix and nothing outside of it, and read values only when asked.
void main() throws Exception {
    try (var s3 = new FakeS3()) {
        var bucket = new BucketMap(ZSigV4.from(s3.environment()), "fake-bucket", "config/");
        assert bucket.isEmpty() && bucket.size() == 0 && bucket.keySet().stream().toList().isEmpty() : "expected an empty map";

        var keys = List.of("a", "b c+d", "e/f", "g&<h>", "ü");
        keys.forEach(key -> s3.put("config/" + key, key + "!"));
        s3.put("configuration", "outside");
        s3.put("other/a", "outside");
        s3.requestCount();

        expect(keys, bucket.keySet().stream().toList());
        expect(3, s3.requestCount());
        expect(keys, List.copyOf(new ArrayList<>(bucket.keySet())));
        expect(3, s3.requestCount());
        expect(5, bucket.size());
        expect(3, s3.requestCount());
        expect(false, bucket.isEmpty());
        expect(1, s3.requestCount());
        expect("a", bucket.keySet().iterator().next());
        expect(1, s3.requestCount());
        expect(keys, bucket.entrySet().stream().map(Map.Entry::getKey).toList());
        expect(3, s3.requestCount());
        expect("s3://fake-bucket/config/", bucket.toString());
        expect(0, s3.requestCount());

        expect("a!", bucket.values().iterator().next());
        expect("a!", bucket.values().stream().findFirst().orElseThrow());
        expect(4, s3.requestCount());
        expect(keys.stream().map(key -> key + "!").toList(), bucket.values().stream().toList());
        keys.forEach(key -> expect(key + "!", bucket.get(key)));
        expect(true, bucket.entrySet().contains(Map.entry("a", "a!")));
        expect(false, bucket.entrySet().contains(Map.entry("a", "x")));

        var entries = bucket.entrySet().stream().toList();
        s3.objects.remove("config/a");
        try {
            entries.getFirst().getValue();
            throw new AssertionError("expected the removed object to be reported");
        } catch (IllegalStateException expected) {
        }
        expect("b c+d!", entries.get(1).setValue("changed"));
        expect("changed", s3.text("config/b c+d"));

        objectRemovedWhileIteratingIsSkipped(s3, bucket);
        putAllStoresBelowThePrefix(s3, bucket);
    }
}

void objectRemovedWhileIteratingIsSkipped(FakeS3 s3, BucketMap bucket) {
    s3.objects.clear();
    s3.put("config/1", "1");
    s3.put("config/2", "2");
    var seen = new ArrayList<String>();
    bucket.forEach((key, _) -> {
        seen.add(key);
        s3.objects.remove("config/2");
    });
    expect(List.of("1"), seen);
}

void putAllStoresBelowThePrefix(FakeS3 s3, BucketMap bucket) {
    s3.objects.clear();
    bucket.putAll(Map.of("x", "1", "y", "2"));
    expect(Set.of("config/x", "config/y"), Set.copyOf(s3.objects.keySet()));
}

void expect(Object expected, Object actual) {
    assert expected.equals(actual) : "expected %s but got %s".formatted(expected, actual);
}
