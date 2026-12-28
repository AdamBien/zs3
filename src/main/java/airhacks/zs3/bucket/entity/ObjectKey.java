package airhacks.zs3.bucket.entity;

import module java.base;
import airhacks.zsigv4.ZSigV4;

/// The full key of an object, prefix included.
public record ObjectKey(String name) {

    static final String SEPARATOR = "/";
    static final Set<String> DOT_SEGMENTS = Set.of(".", "..");

    /// Without a key a request addresses the bucket itself: a DELETE would remove the bucket.
    public ObjectKey {
        if (name.isEmpty()) {
            throw new IllegalArgumentException("the key is empty");
        }
        if (Stream.of(segments(name)).anyMatch(DOT_SEGMENTS::contains)) {
            throw new IllegalArgumentException("the key '%s' has a segment '.' or '..'".formatted(name));
        }
    }

    static String[] segments(String name) {
        return name.split(SEPARATOR, -1);
    }

    public String encoded() {
        return Stream.of(segments(this.name))
                .map(ZSigV4::encoded)
                .collect(Collectors.joining(SEPARATOR));
    }
}
