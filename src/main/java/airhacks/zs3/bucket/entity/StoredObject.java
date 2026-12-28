package airhacks.zs3.bucket.entity;

import module java.base;

/// The text an object holds, with the ETag that names exactly this content.
public record StoredObject(String text, String etag) {

    public static StoredObject from(ObjectKey key, byte[] content, String etag) {
        try {
            var text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString();
            return new StoredObject(text, etag);
        } catch (CharacterCodingException e) {
            throw new UncheckedIOException("the object '%s' holds no UTF-8 text".formatted(key.name()), e);
        }
    }
}
