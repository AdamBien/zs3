package airhacks.zs3.bucket.entity;

import module java.base;
import module java.xml;

/// One page of the keys in a bucket. The token leads to the next page; it is empty on the last one.
public record KeyPage(List<String> keys, String nextToken) {

    static final String NO_DOCTYPE = "http://apache.org/xml/features/disallow-doctype-decl";

    /// Expects the keys URL-encoded: XML 1.0 cannot carry every character S3 accepts in a key.
    public static KeyPage from(byte[] xml) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(NO_DOCTYPE, true);
            var listing = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
            var keys = texts(listing, "Key")
                    .map(key -> URLDecoder.decode(key, StandardCharsets.UTF_8))
                    .toList();
            return new KeyPage(keys, texts(listing, "NextContinuationToken").findFirst().orElse(""));
        } catch (SAXException | ParserConfigurationException e) {
            throw new IllegalArgumentException("the listing of the bucket is not readable", e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Stream<String> texts(Document listing, String element) {
        var nodes = listing.getElementsByTagName(element);
        return IntStream.range(0, nodes.getLength())
                .mapToObj(nodes::item)
                .map(Node::getTextContent);
    }

    public boolean isLast() {
        return this.nextToken.isEmpty();
    }
}
