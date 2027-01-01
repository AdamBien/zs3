package airhacks.zs3.bucket.boundary;

import module java.base;
import airhacks.zs3.bucket.control.S3Bucket;
import airhacks.zs3.bucket.entity.ObjectKey;
import airhacks.zs3.bucket.entity.Region;
import airhacks.zs3.bucket.entity.StoredObject;
import airhacks.zsigv4.ZSigV4;

/// The objects of an Amazon S3 bucket whose keys start with a prefix, as a `ConcurrentMap`.
/// The keys of the map do not contain the prefix.
///
/// Every operation sends requests to S3: one or two for a single key, one per thousand keys for `size` and
/// for iterating. Operations on a single key are atomic across all writers of the bucket; iterating is weakly consistent.
/// A failed request throws [ZSigV4.Failure]. After an `UNAVAILABLE` it is unknown whether a write took place.
///
/// Differs from the contract of `Map`: `equals` and `hashCode` go by identity, `containsValue` is not supported.
public class S3Map extends AbstractMap<String, String> implements ConcurrentMap<String, String> {

    S3Bucket bucket;
    String prefix;

    /// The whole bucket, with the AWS access found in the environment.
    /// Missing access is reported by the first request.
    public static S3Map of(String bucket) {
        return new S3Map(ZSigV4.fromEnvironment(), bucket, "");
    }

    /// The whole bucket, in the given region.
    /// The credentials are found in the environment, its region is ignored.
    public static S3Map of(String bucket, Region region) {
        return of(bucket, region, "");
    }

    /// The keys that start with the prefix, in a bucket of the given region.
    /// The credentials are found in the environment, its region is ignored.
    public static S3Map of(String bucket, Region region, String prefix) {
        return new S3Map(access(region), bucket, prefix);
    }

    static ZSigV4 access(Region region) {
        var environment = new HashMap<>(System.getenv());
        environment.put(ZSigV4.REGION, region.name());
        return ZSigV4.from(environment);
    }

    /// The prefix is literal: `config/` for the keys of a folder, an empty text for the whole bucket.
    public S3Map(ZSigV4 access, String bucket, String prefix) {
        this.bucket = new S3Bucket(access, bucket);
        this.prefix = Objects.requireNonNull(prefix);
    }

    /// Reads the object with every call, so that changes of other writers are seen.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_GetObject.html">GetObject</a>
    @Override
    public String get(Object key) {
        return key instanceof String name
                ? this.bucket.find(objectKey(name)).map(StoredObject::text).orElse(null)
                : null;
    }

    /// Reads the object, because a HEAD request does not tell a missing object from a missing bucket.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_GetObject.html">GetObject</a>
    @Override
    public boolean containsKey(Object key) {
        return get(key) != null;
    }

    /// Stores without reading: one request instead of the two `put` needs for the previous value.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_PutObject.html">PutObject</a>
    public void store(String key, String value) {
        this.bucket.store(objectKey(key), value);
    }

    /// Overwrites the object and answers exactly the value it replaced, even with concurrent writers.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_PutObject.html">PutObject</a>
    @Override
    public String put(String key, String value) {
        while (true) {
            var previous = replace(key, value);
            if (previous != null) {
                return previous;
            }
            if (this.bucket.storeIfAbsent(objectKey(key), value)) {
                return null;
            }
        }
    }

    /// Lets only one of several concurrent writers create the object, for example to acquire a lock.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_PutObject.html">PutObject</a>
    @Override
    public String putIfAbsent(String key, String value) {
        while (true) {
            if (this.bucket.storeIfAbsent(objectKey(key), value)) {
                return null;
            }
            var present = get(key);
            if (present != null) {
                return present;
            }
        }
    }

    /// Updates an existing object, never creates one.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_PutObject.html">PutObject</a>
    @Override
    public String replace(String key, String value) {
        var objectKey = objectKey(key);
        while (true) {
            var current = this.bucket.find(objectKey);
            if (current.isEmpty()) {
                return null;
            }
            if (this.bucket.storeIfUnchanged(objectKey, value, current.get().etag())) {
                return current.get().text();
            }
        }
    }

    /// Updates only the value the caller expects, so that no change of another writer is lost.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_PutObject.html">PutObject</a>
    @Override
    public boolean replace(String key, String expected, String value) {
        var objectKey = objectKey(key);
        while (true) {
            var current = this.bucket.find(objectKey);
            if (!holds(current, expected)) {
                return false;
            }
            if (this.bucket.storeIfUnchanged(objectKey, value, current.get().etag())) {
                return true;
            }
        }
    }

    /// Removes the object and answers exactly the value that was removed, even with concurrent writers.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_DeleteObject.html">DeleteObject</a>
    @Override
    public String remove(Object key) {
        if (!(key instanceof String name)) {
            return null;
        }
        var objectKey = objectKey(name);
        while (true) {
            var current = this.bucket.find(objectKey);
            if (current.isEmpty()) {
                return null;
            }
            if (this.bucket.removeIfUnchanged(objectKey, current.get().etag())) {
                return current.get().text();
            }
        }
    }

    /// Removes only the value the caller expects, for example to release only the own lock.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_DeleteObject.html">DeleteObject</a>
    @Override
    public boolean remove(Object key, Object expected) {
        if (!(key instanceof String name)) {
            return false;
        }
        var objectKey = objectKey(name);
        while (true) {
            var current = this.bucket.find(objectKey);
            if (!holds(current, expected)) {
                return false;
            }
            if (this.bucket.removeIfUnchanged(objectKey, current.get().etag())) {
                return true;
            }
        }
    }

    static boolean holds(Optional<StoredObject> current, Object expected) {
        return current.map(StoredObject::text)
                .filter(text -> text.equals(expected))
                .isPresent();
    }

    /// Stores entry by entry, not atomically: a failure keeps the entries stored before it.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_PutObject.html">PutObject</a>
    @Override
    public void putAll(Map<? extends String, ? extends String> entries) {
        entries.forEach(this::store);
    }

    /// Counts by listing every key, because S3 does not offer the number of keys.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_ListObjectsV2.html">ListObjectsV2</a>
    @Override
    public int size() {
        return Math.clamp(keys().count(), 0, Integer.MAX_VALUE);
    }

    /// Requests the first page of keys only, unlike `size`.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_ListObjectsV2.html">ListObjectsV2</a>
    @Override
    public boolean isEmpty() {
        return keys().findFirst().isEmpty();
    }

    /// Offers the keys without reading any object.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_ListObjectsV2.html">ListObjectsV2</a>
    @Override
    public Set<String> keySet() {
        return new KeyView(this);
    }

    /// The values are read one by one while iterating; an object removed in the meantime is skipped.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_GetObject.html">GetObject</a>
    @Override
    public Collection<String> values() {
        return new ValueView(this);
    }

    /// Each entry reads its value when it is asked for it.
    ///
    /// @see <a href="https://docs.aws.amazon.com/AmazonS3/latest/API/API_ListObjectsV2.html">ListObjectsV2</a>
    @Override
    public Set<Entry<String, String>> entrySet() {
        return new EntryView(this);
    }

    @Override
    public void clear() {
        throw new UnsupportedOperationException("clear would remove every object in " + this);
    }

    @Override
    public boolean containsValue(Object value) {
        throw new UnsupportedOperationException("containsValue would read every object in " + this);
    }

    @Override
    public boolean equals(Object other) {
        return this == other;
    }

    @Override
    public int hashCode() {
        return System.identityHashCode(this);
    }

    @Override
    public String toString() {
        return "s3://%s/%s".formatted(this.bucket.name(), this.prefix);
    }

    Stream<String> keys() {
        return this.bucket.keyNames(this.prefix)
                .map(name -> name.substring(this.prefix.length()));
    }

    ObjectKey objectKey(String key) {
        return new ObjectKey(this.prefix + Objects.requireNonNull(key));
    }
}
