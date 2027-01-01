import module jdk.httpserver;

/// Runs an application whose environment names another region than the one it gives to the factory:
/// the requests have to be signed for the given one, with the credentials of the environment.
static final String APPLICATION = """
        import airhacks.zs3.bucket.boundary.S3Map;
        import airhacks.zs3.bucket.entity.Region;

        void main() {
            S3Map.of("my-bucket", Region.of("eu-central-1")).store("a", "1");
            S3Map.of("my-bucket", Region.of("eu-west-1"), "config/").store("a", "1");
            S3Map.of("my-bucket").store("a", "1");
        }
        """;

void main() throws Exception {
    var scopes = new CopyOnWriteArrayList<String>();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> accept(exchange, scopes));
    server.start();
    var application = Files.createTempFile("RegionApplication", ".java");
    try {
        Files.writeString(application, APPLICATION);
        run(application, server.getAddress().getPort());
    } finally {
        server.stop(0);
        Files.delete(application);
    }
    var expected = List.of("test/eu-central-1/s3", "test/eu-west-1/s3", "test/us-west-2/s3");
    assert expected.equals(scopes) : "expected %s but got %s".formatted(expected, scopes);
}

void run(Path application, int port) throws IOException, InterruptedException {
    var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    var builder = new ProcessBuilder(java, "--class-path", System.getProperty("java.class.path"),
            "--source", "25", application.toString()).redirectErrorStream(true);
    builder.environment().keySet().removeIf(variable -> variable.startsWith("AWS_"));
    builder.environment().putAll(Map.of("AWS_ACCESS_KEY_ID", "test", "AWS_SECRET_ACCESS_KEY", "test",
            "AWS_REGION", "us-west-2", "AWS_ENDPOINT_URL_S3", "http://127.0.0.1:" + port));
    var process = builder.start();
    if (!process.waitFor(Duration.ofSeconds(60))) {
        process.destroyForcibly();
        throw new AssertionError("the application did not finish");
    }
    var output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    assert process.exitValue() == 0 : "expected the application to succeed but got " + output;
}

/// Keeps the credential scope of the signature without its date.
void accept(HttpExchange exchange, List<String> scopes) throws IOException {
    try (exchange) {
        var authorization = exchange.getRequestHeaders().getFirst("Authorization");
        scopes.add(authorization.replaceAll(".*Credential=(\\w+)/\\d+/([^/]+/[^/]+)/.*", "$1/$2"));
        exchange.sendResponseHeaders(200, -1);
    }
}
