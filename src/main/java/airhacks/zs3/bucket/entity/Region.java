package airhacks.zs3.bucket.entity;

import module java.base;

/// The AWS region of a bucket. Becomes a part of the host the requests are sent to.
/// The constants are a convenience: `of` accepts any other region, such as a newer one or that of an S3-compatible service.
///
/// @see <a href="https://docs.aws.amazon.com/global-infrastructure/latest/regions/aws-regions.html">AWS Regions</a>
/// @see <a href="https://docs.aws.amazon.com/general/latest/gr/s3.html">Amazon S3 endpoints</a>
public record Region(String name) {

    /// Declared before the regions, which are checked against it.
    static final Pattern VALID_NAME = Pattern.compile("[a-z0-9-]+");

    public static final Region AF_SOUTH_1 = of("af-south-1");
    public static final Region AP_EAST_1 = of("ap-east-1");
    public static final Region AP_EAST_2 = of("ap-east-2");
    public static final Region AP_NORTHEAST_1 = of("ap-northeast-1");
    public static final Region AP_NORTHEAST_2 = of("ap-northeast-2");
    public static final Region AP_NORTHEAST_3 = of("ap-northeast-3");
    public static final Region AP_SOUTH_1 = of("ap-south-1");
    public static final Region AP_SOUTH_2 = of("ap-south-2");
    public static final Region AP_SOUTHEAST_1 = of("ap-southeast-1");
    public static final Region AP_SOUTHEAST_2 = of("ap-southeast-2");
    public static final Region AP_SOUTHEAST_3 = of("ap-southeast-3");
    public static final Region AP_SOUTHEAST_4 = of("ap-southeast-4");
    public static final Region AP_SOUTHEAST_5 = of("ap-southeast-5");
    public static final Region AP_SOUTHEAST_6 = of("ap-southeast-6");
    public static final Region AP_SOUTHEAST_7 = of("ap-southeast-7");
    public static final Region CA_CENTRAL_1 = of("ca-central-1");
    public static final Region CA_WEST_1 = of("ca-west-1");
    public static final Region EU_CENTRAL_1 = of("eu-central-1");
    public static final Region EU_CENTRAL_2 = of("eu-central-2");
    public static final Region EU_NORTH_1 = of("eu-north-1");
    public static final Region EU_SOUTH_1 = of("eu-south-1");
    public static final Region EU_SOUTH_2 = of("eu-south-2");
    public static final Region EU_WEST_1 = of("eu-west-1");
    public static final Region EU_WEST_2 = of("eu-west-2");
    public static final Region EU_WEST_3 = of("eu-west-3");
    public static final Region IL_CENTRAL_1 = of("il-central-1");
    public static final Region ME_CENTRAL_1 = of("me-central-1");
    public static final Region ME_SOUTH_1 = of("me-south-1");
    public static final Region MX_CENTRAL_1 = of("mx-central-1");
    public static final Region SA_EAST_1 = of("sa-east-1");
    public static final Region SA_WEST_1 = of("sa-west-1");
    public static final Region US_EAST_1 = of("us-east-1");
    public static final Region US_EAST_2 = of("us-east-2");
    public static final Region US_WEST_1 = of("us-west-1");
    public static final Region US_WEST_2 = of("us-west-2");

    public Region {
        if (!VALID_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("'%s' is not a valid region".formatted(name));
        }
    }

    public static Region of(String name) {
        return new Region(name);
    }
}
