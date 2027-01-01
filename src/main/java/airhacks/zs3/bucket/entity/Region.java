package airhacks.zs3.bucket.entity;

import module java.base;

/// The AWS region of a bucket. Becomes a part of the host the requests are sent to.
public record Region(String name) {

    static final Pattern VALID_NAME = Pattern.compile("[a-z0-9-]+");

    public Region {
        if (!VALID_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("'%s' is not a valid region".formatted(name));
        }
    }

    public static Region of(String name) {
        return new Region(name);
    }
}
