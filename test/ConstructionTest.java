import airhacks.zs3.bucket.boundary.S3Map;

/// The factories address the place they name and send no request.
void main() {
    expect("s3://my-bucket/config/", S3Map.of("my-bucket", "config/").toString());
    expect("s3://my-bucket/", S3Map.of("my-bucket").toString());
    expect("s3://my-bucket/config/", S3Map.of("my-bucket", "config/", "eu-central-1").toString());
    refused("swapped bucket and prefix", () -> S3Map.of("config/", "my-bucket"));
    refused("swapped prefix and region", () -> S3Map.of("my-bucket", "eu-central-1", "config/"));
    refused("an empty region", () -> S3Map.of("my-bucket", "config/", ""));
}

void refused(String arguments, Supplier<S3Map> construction) {
    try {
        construction.get();
    } catch (IllegalArgumentException _) {
        return;
    }
    throw new AssertionError("expected %s to be refused".formatted(arguments));
}

void expect(String expected, String actual) {
    assert expected.equals(actual) : "expected %s but got %s".formatted(expected, actual);
}
