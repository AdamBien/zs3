import module jdk.httpserver;

/// Each row runs the script `zs3bucket` against a stand-in for S3 that holds an empty and a filled bucket.
/// `raced-bucket` is created by someone else between two requests, `foreign-bucket` belongs to another account.
/// A generated name is random; the output and the requests are compared with `GENERATED` in its place.
record Case(String region, List<String> line, int status, String report, List<String> requests) {}

static final String LISTING = "?list-type=2&max-keys=1";
static final String GENERATED = "generated-bucket";
static final String GENERATED_NAME = "zs3-[0-9a-z]{6}";
static final String EU_LOCATION = "<LocationConstraint>eu-central-1</LocationConstraint>";

void main() {
    var eu = "eu-central-1";
    var us = "us-east-1";
    var cases = List.of(
        new Case(eu, List.of("create", "new-bucket"), 0, "created 'new-bucket' in eu-central-1",
                List.of("GET /new-bucket" + LISTING, "PUT /new-bucket " + EU_LOCATION)),
        new Case(us, List.of("create", "new-bucket"), 0, "created 'new-bucket' in us-east-1",
                List.of("GET /new-bucket" + LISTING, "PUT /new-bucket")),
        new Case(us, List.of("create", "new-bucket", eu), 0, "created 'new-bucket' in eu-central-1",
                List.of("GET /new-bucket" + LISTING, "PUT /new-bucket " + EU_LOCATION)),
        new Case(eu, List.of("create", "new-bucket", us), 0, "created 'new-bucket' in us-east-1",
                List.of("GET /new-bucket" + LISTING, "PUT /new-bucket")),
        new Case(eu, List.of("create"), 0, "created '%s' in eu-central-1".formatted(GENERATED),
                List.of("GET /" + GENERATED + LISTING, "PUT /" + GENERATED + " " + EU_LOCATION)),
        new Case(us, List.of("create", "-region", eu), 0, "created '%s' in eu-central-1".formatted(GENERATED),
                List.of("GET /" + GENERATED + LISTING, "PUT /" + GENERATED + " " + EU_LOCATION)),
        new Case(us, List.of("create", "-region"), 2, "'-region' is not a valid bucket name", List.of()),
        new Case(us, List.of("delete", "-region", eu), 2, "'-region' is not a valid bucket name", List.of()),
        new Case(us, List.of("create", "new-bucket", ""), 2, "'' is not a valid region", List.of()),
        new Case("", List.of("create", "new-bucket"), 2, "'' is not a valid region", List.of()),
        new Case(us, List.of("create", "empty-bucket"), 1, "already present", List.of("GET /empty-bucket" + LISTING)),
        new Case(us, List.of("create", "raced-bucket"), 1, "already present",
                List.of("GET /raced-bucket" + LISTING, "PUT /raced-bucket")),
        new Case(us, List.of("create", "foreign-bucket"), 2, "access denied", List.of("GET /foreign-bucket" + LISTING)),
        new Case(us, List.of("delete", "empty-bucket"), 0, "deleted 'empty-bucket'", List.of("DELETE /empty-bucket")),
        new Case(us, List.of("delete", "missing-bucket"), 1, "absent", List.of("DELETE /missing-bucket")),
        new Case(us, List.of("delete", "filled-bucket"), 2, "BucketNotEmpty", List.of("DELETE /filled-bucket")),
        new Case(us, List.of("delete", "filled-bucket/key"), 2, "not a valid bucket name", List.of()),
        new Case(us, List.of("drop", "empty-bucket"), 2, "'drop' is unknown", List.of()),
        new Case(us, List.of("delete"), 2, "expected a command, a bucket", List.of()),
        new Case(us, List.of("delete", "empty-bucket", us, "more"), 2, "expected a command, a bucket", List.of()));
    cases.parallelStream().forEach(this::verify);
}

void verify(Case c) {
    var requests = new CopyOnWriteArrayList<String>();
    try {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> answer(exchange, requests));
        server.start();
        try {
            run(c, server.getAddress().getPort(), requests);
        } finally {
            server.stop(0);
        }
    } catch (IOException | InterruptedException e) {
        throw new IllegalStateException("%s was not run".formatted(c.line()), e);
    }
}

void run(Case c, int port, List<String> requests) throws IOException, InterruptedException {
    var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    var command = Stream.concat(Stream.of(java, "--source", "25", "zs3bucket"), c.line().stream()).toList();
    var builder = new ProcessBuilder(command).redirectErrorStream(true);
    builder.environment().keySet().removeIf(variable -> variable.startsWith("AWS_"));
    builder.environment().putAll(Map.of("AWS_ACCESS_KEY_ID", "test", "AWS_SECRET_ACCESS_KEY", "test",
            "AWS_REGION", c.region(), "AWS_ENDPOINT_URL_S3", "http://127.0.0.1:" + port));
    var process = builder.start();
    if (!process.waitFor(Duration.ofSeconds(60))) {
        process.destroyForcibly();
        throw new AssertionError("%s did not finish".formatted(c.line()));
    }
    var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8)
            .replaceAll(GENERATED_NAME, GENERATED);
    assert process.exitValue() == c.status() && output.contains(c.report())
        : "%s: expected %d '%s' but got %d '%s'".formatted(c.line(), c.status(), c.report(), process.exitValue(), output);
    assert requests.equals(c.requests()) : "%s: expected %s but got %s".formatted(c.line(), c.requests(), requests);
}

void answer(HttpExchange exchange, List<String> requests) throws IOException {
    try (exchange) {
        var payload = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        var location = payload.replaceAll("^<CreateBucketConfiguration [^>]*>|</CreateBucketConfiguration>$", "");
        var method = exchange.getRequestMethod();
        requests.add("%s %s %s".formatted(method, exchange.getRequestURI(), location).strip().replaceAll(GENERATED_NAME, GENERATED));
        var error = error(method, exchange.getRequestURI().getPath().substring(1));
        var body = error.isEmpty() ? "" : "<Error><Code>%s</Code><Message>%s</Message></Error>".formatted(error, error);
        exchange.sendResponseHeaders(status(error), body.isEmpty() ? -1 : body.length());
        exchange.getResponseBody().write(body.getBytes(StandardCharsets.UTF_8));
    }
}

/// Accepts the creation of a present bucket, as S3 does in us-east-1.
String error(String method, String bucket) {
    return switch (bucket) {
        case "empty-bucket" -> "";
        case "filled-bucket" -> method.equals("DELETE") ? "BucketNotEmpty" : "";
        case "foreign-bucket" -> "AccessDenied";
        case "raced-bucket" -> method.equals("PUT") ? "BucketAlreadyOwnedByYou" : "NoSuchBucket";
        default -> method.equals("PUT") ? "" : "NoSuchBucket";
    };
}

int status(String error) {
    return switch (error) {
        case "" -> 200;
        case "AccessDenied" -> 403;
        case "NoSuchBucket" -> 404;
        default -> 409;
    };
}
