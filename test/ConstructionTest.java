import airhacks.zs3.bucket.boundary.S3Map;
import airhacks.zs3.bucket.entity.Region;

/// The factories address the place they name and send no request.
void main() {
    expect("s3://my-bucket/", S3Map.of("my-bucket").toString());
    expect("s3://my-bucket/", S3Map.of("my-bucket", Region.of("eu-central-1")).toString());
    expect("s3://my-bucket/config/", S3Map.of("my-bucket", Region.of("eu-central-1"), "config/").toString());
    refused("a prefix in place of the bucket", () -> S3Map.of("config/"));
    refused("a prefix in place of the region", () -> S3Map.of("my-bucket", Region.of("config/")));
    refused("an empty region", () -> S3Map.of("my-bucket", Region.of("")));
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
