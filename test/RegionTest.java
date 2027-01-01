import airhacks.zs3.bucket.entity.Region;

/// Every constant holds the region it is named after: a mistake would send the requests to another region.
void main() throws IllegalAccessException {
    var constants = Stream.of(Region.class.getFields())
            .filter(field -> field.getType() == Region.class)
            .toList();
    assert !constants.isEmpty() : "expected constants";
    for (var constant : constants) {
        var expected = constant.getName().toLowerCase(Locale.ROOT).replace('_', '-');
        var actual = ((Region) constant.get(null)).name();
        assert expected.equals(actual) : "expected %s but got %s".formatted(expected, actual);
    }
}
