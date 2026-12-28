import module java.base;
import module jdk.httpserver;

/// A stand-in for Amazon S3 with one bucket: conditional writes, paged and URL-encoded listings.
/// `rival` runs once, right before the next conditional request is decided: another writer that was faster.
public class FakeS3 implements AutoCloseable {

    static final String BUCKET = "fake-bucket";
    static final int PAGE_SIZE = 2;
    static final String TOKEN_START = "+/=";

    public ConcurrentSkipListMap<String, byte[]> objects = new ConcurrentSkipListMap<>();
    public List<String> requests = new CopyOnWriteArrayList<>();
    public AtomicReference<Runnable> rival = new AtomicReference<>();
    /// Answers the next request with this error code and status 409 instead of deciding it.
    public AtomicReference<String> refusal = new AtomicReference<>();
    HttpServer server;

    public FakeS3() throws IOException {
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        this.server.createContext("/", this::answer);
        this.server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        this.server.start();
    }

    public Map<String, String> environment() {
        return Map.of("AWS_ACCESS_KEY_ID", "test", "AWS_SECRET_ACCESS_KEY", "test",
                "AWS_ENDPOINT_URL_S3", "http://127.0.0.1:" + this.server.getAddress().getPort());
    }

    public void put(String key, String text) {
        this.objects.put(key, text.getBytes(StandardCharsets.UTF_8));
    }

    public String text(String key) {
        var content = this.objects.get(key);
        return content == null ? null : new String(content, StandardCharsets.UTF_8);
    }

    public int requestCount() {
        var count = this.requests.size();
        this.requests.clear();
        return count;
    }

    void answer(HttpExchange exchange) throws IOException {
        try (exchange) {
            var payload = exchange.getRequestBody().readAllBytes();
            var path = exchange.getRequestURI().getRawPath();
            this.requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            var refused = this.refusal.getAndSet(null);
            if (refused != null) {
                error(exchange, 409, refused);
            } else if (path.equals("/" + BUCKET)) {
                list(exchange);
            } else if (path.startsWith("/" + BUCKET + "/")) {
                var key = URLDecoder.decode(path.substring(BUCKET.length() + 2).replace("+", "%2B"), StandardCharsets.UTF_8);
                object(exchange, key, payload);
            } else {
                error(exchange, 404, "NoSuchBucket");
            }
        }
    }

    void object(HttpExchange exchange, String key, byte[] payload) throws IOException {
        var ifMatch = exchange.getRequestHeaders().getFirst("If-Match");
        var ifNoneMatch = exchange.getRequestHeaders().getFirst("If-None-Match");
        if (ifMatch != null || ifNoneMatch != null) {
            var faster = this.rival.getAndSet(null);
            if (faster != null) {
                faster.run();
            }
        }
        synchronized (this) {
            var present = this.objects.get(key);
            if (ifMatch != null && present == null) {
                error(exchange, 404, "NoSuchKey");
            } else if (ifMatch != null && !ifMatch.equals(etag(present)) || ifNoneMatch != null && present != null) {
                error(exchange, 412, "PreconditionFailed");
            } else {
                decided(exchange, key, present, payload);
            }
        }
    }

    void decided(HttpExchange exchange, String key, byte[] present, byte[] payload) throws IOException {
        switch (exchange.getRequestMethod()) {
            case "PUT" -> {
                this.objects.put(key, payload);
                respond(exchange, 200, new byte[0]);
            }
            case "DELETE" -> {
                this.objects.remove(key);
                exchange.sendResponseHeaders(204, -1);
            }
            case "GET" -> {
                if (present == null) {
                    error(exchange, 404, "NoSuchKey");
                    return;
                }
                exchange.getResponseHeaders().set("ETag", etag(present));
                respond(exchange, 200, present);
            }
            default -> error(exchange, 405, "MethodNotAllowed");
        }
    }

    /// The token of the next page carries the last key of this one and starts with characters a query has to encode.
    void list(HttpExchange exchange) throws IOException {
        var query = Stream.of(exchange.getRequestURI().getRawQuery().split("&"))
                .map(parameter -> parameter.split("=", 2))
                .collect(Collectors.toMap(p -> p[0], p -> URLDecoder.decode(p[1], StandardCharsets.UTF_8)));
        var after = new String(Base64.getDecoder().decode(query.getOrDefault("continuation-token", TOKEN_START)
                .substring(TOKEN_START.length())), StandardCharsets.UTF_8);
        var matching = this.objects.keySet().stream()
                .filter(key -> key.startsWith(query.get("prefix")) && key.compareTo(after) > 0)
                .toList();
        var page = matching.stream().limit(PAGE_SIZE).toList();
        var contents = page.stream()
                .map(key -> "<Contents><Key>%s</Key></Contents>".formatted(URLEncoder.encode(key, StandardCharsets.UTF_8)))
                .collect(Collectors.joining());
        var next = matching.size() > PAGE_SIZE
                ? "<NextContinuationToken>%s%s</NextContinuationToken>".formatted(TOKEN_START,
                        Base64.getEncoder().encodeToString(page.getLast().getBytes(StandardCharsets.UTF_8)))
                : "";
        respond(exchange, 200, """
                <?xml version="1.0" encoding="UTF-8"?>
                <ListBucketResult xmlns="http://s3.amazonaws.com/doc/2006-03-01/">%s%s</ListBucketResult>"""
                .formatted(contents, next).getBytes(StandardCharsets.UTF_8));
    }

    static void error(HttpExchange exchange, int status, String code) throws IOException {
        respond(exchange, status, "<Error><Code>%s</Code><Message>%s</Message></Error>".formatted(code, code).getBytes(StandardCharsets.UTF_8));
    }

    static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        exchange.getResponseBody().write(body);
    }

    static String etag(byte[] content) {
        return "\"%s\"".formatted(HexFormat.of().toHexDigits(Arrays.hashCode(content)));
    }

    @Override
    public void close() {
        this.server.stop(0);
    }
}
