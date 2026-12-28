package airhacks.zs3.bucket.boundary;

import module java.base;

/// An entry that reads its value from the bucket once, when it is asked for it.
class ObjectEntry implements Map.Entry<String, String> {

    BucketMap objects;
    String key;
    String value;

    ObjectEntry(BucketMap objects, String key) {
        this.objects = objects;
        this.key = key;
    }

    @Override
    public String getKey() {
        return this.key;
    }

    /// Fails with an `IllegalStateException` when the object was removed in the meantime:
    /// `ConcurrentMap.forEach` expects this exception and skips the entry.
    @Override
    public String getValue() {
        if (this.value == null) {
            this.value = this.objects.get(this.key);
        }
        if (this.value == null) {
            throw new IllegalStateException("the object '%s' was removed".formatted(this.key));
        }
        return this.value;
    }

    @Override
    public String setValue(String value) {
        var previous = this.objects.put(this.key, value);
        this.value = value;
        return previous;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Map.Entry<?, ?> entry
                && this.key.equals(entry.getKey())
                && getValue().equals(entry.getValue());
    }

    @Override
    public int hashCode() {
        return this.key.hashCode() ^ getValue().hashCode();
    }

    @Override
    public String toString() {
        return this.key;
    }
}
