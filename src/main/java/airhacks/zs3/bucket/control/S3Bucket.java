package airhacks.zs3.bucket.control;

import module java.base;
import module java.net.http;
import airhacks.zs3.bucket.entity.KeyPage;
import airhacks.zs3.bucket.entity.ObjectKey;
import airhacks.zs3.bucket.entity.StoredObject;
import airhacks.zsigv4.ZSigV4;

/// The requests to one bucket, each sent once.
/// A conditional write answers `false` when another writer changed the object first.
public record S3Bucket(ZSigV4 access, String name) {

    static final Pattern VALID_NAME = Pattern.compile("[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]");
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    static final Duration ANSWER_TIMEOUT = Duration.ofSeconds(60);
    static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .build();
    static final String S3 = "s3";
    static final String GET = "GET";
    static final String PUT = "PUT";
    static final String DELETE = "DELETE";
    static final byte[] NO_PAYLOAD = new byte[0];
    static final String NO_SUCH_KEY = "NoSuchKey";
    /// A concurrent delete lets S3 answer a write that expects an ETag with `NoSuchKey`.
    static final Set<String> CHANGED_BY_OTHERS = Set.of("PreconditionFailed", "ConditionalRequestConflict", NO_SUCH_KEY);
    static final Map<String, String> TEXT = Map.of("Content-Type", "text/plain; charset=utf-8");
    static final Map<String, String> IF_ABSENT = Map.of("If-None-Match", "*");

    public S3Bucket {
        if (!VALID_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("'%s' is not a valid bucket name".formatted(name));
        }
    }

    public Optional<StoredObject> find(ObjectKey key) {
        try {
            var response = send(GET, address(key), Map.of(), NO_PAYLOAD);
            var etag = response.headers().firstValue("ETag").orElseThrow();
            return Optional.of(StoredObject.from(key, response.body(), etag));
        } catch (ZSigV4.Failure failure) {
            if (NO_SUCH_KEY.equals(failure.type())) {
                return Optional.empty();
            }
            throw failure;
        }
    }

    public void store(ObjectKey key, String text) {
        send(PUT, address(key), TEXT, bytes(text));
    }

    public boolean storeIfAbsent(ObjectKey key, String text) {
        return sendConditional(PUT, key, with(TEXT, IF_ABSENT), bytes(text));
    }

    public boolean storeIfUnchanged(ObjectKey key, String text, String etag) {
        return sendConditional(PUT, key, with(TEXT, ifUnchanged(etag)), bytes(text));
    }

    public boolean removeIfUnchanged(ObjectKey key, String etag) {
        return sendConditional(DELETE, key, ifUnchanged(etag), NO_PAYLOAD);
    }

    /// The names of all keys that start with the prefix. A page is requested when the stream reaches it.
    public Stream<String> keyNames(String prefix) {
        var names = Stream.iterate(page(prefix, ""), Objects::nonNull, page -> next(prefix, page))
                .flatMap(page -> page.keys().stream())
                .iterator();
        return oneByOne(names);
    }

    /// The iterator of a `flatMap` pushes a whole page through the steps that follow it.
    /// If one of them reads the object, asking for the first value would read a thousand.
    static Stream<String> oneByOne(Iterator<String> names) {
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(names, Spliterator.ORDERED), false);
    }

    KeyPage next(String prefix, KeyPage page) {
        return page.isLast() ? null : page(prefix, page.nextToken());
    }

    KeyPage page(String prefix, String token) {
        var continued = token.isEmpty() ? "" : "&continuation-token=" + ZSigV4.encoded(token);
        var address = URI.create("%s?list-type=2&encoding-type=url&prefix=%s%s"
                .formatted(address(), ZSigV4.encoded(prefix), continued));
        return KeyPage.from(send(GET, address, Map.of(), NO_PAYLOAD).body());
    }

    String address() {
        return this.access.endpoint(S3) + "/" + this.name;
    }

    URI address(ObjectKey key) {
        return URI.create(address() + "/" + key.encoded());
    }

    boolean sendConditional(String method, ObjectKey key, Map<String, String> headers, byte[] payload) {
        try {
            send(method, address(key), headers, payload);
            return true;
        } catch (ZSigV4.Failure failure) {
            if (CHANGED_BY_OTHERS.contains(failure.type())) {
                return false;
            }
            throw failure;
        }
    }

    HttpResponse<byte[]> send(String method, URI address, Map<String, String> headers, byte[] payload) {
        var request = this.access.request(S3, method, address, headers, payload)
                .timeout(ANSWER_TIMEOUT)
                .build();
        try {
            var response = CLIENT.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() / 100 != 2) {
                throw ZSigV4.Failure.from(response);
            }
            return response;
        } catch (IOException e) {
            throw ZSigV4.Failure.unavailable(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ZSigV4.Failure.unavailable(e);
        }
    }

    static Map<String, String> ifUnchanged(String etag) {
        return Map.of("If-Match", etag);
    }

    static Map<String, String> with(Map<String, String> headers, Map<String, String> condition) {
        var all = new HashMap<>(headers);
        all.putAll(condition);
        return all;
    }

    static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
