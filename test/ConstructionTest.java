import airhacks.zs3.bucket.boundary.S3Map;

/// The factories address the place they name and send no request.
void main() {
    expect("s3://my-bucket/config/", S3Map.of("my-bucket", "config/").toString());
    expect("s3://my-bucket/", S3Map.of("my-bucket").toString());
    try {
        S3Map.of("config/", "my-bucket");
        throw new AssertionError("expected swapped arguments to be refused");
    } catch (IllegalArgumentException expected) {
    }
}

void expect(String expected, String actual) {
    assert expected.equals(actual) : "expected %s but got %s".formatted(expected, actual);
}
