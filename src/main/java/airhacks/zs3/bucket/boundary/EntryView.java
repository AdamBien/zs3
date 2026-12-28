package airhacks.zs3.bucket.boundary;

import module java.base;

/// The entries, read-only.
/// The inherited spliterator and `toArray` would list the bucket once more, only to learn the size.
class EntryView extends AbstractSet<Map.Entry<String, String>> {

    BucketMap objects;

    EntryView(BucketMap objects) {
        this.objects = objects;
    }

    @Override
    public Stream<Map.Entry<String, String>> stream() {
        return this.objects.keys()
                .map(key -> new ObjectEntry(this.objects, key));
    }

    @Override
    public Iterator<Map.Entry<String, String>> iterator() {
        return stream().iterator();
    }

    @Override
    public Spliterator<Map.Entry<String, String>> spliterator() {
        return stream().spliterator();
    }

    @Override
    public Object[] toArray() {
        return stream().toArray();
    }

    @Override
    public int size() {
        return this.objects.size();
    }

    @Override
    public boolean contains(Object candidate) {
        return candidate instanceof Map.Entry<?, ?> entry
                && entry.getValue() != null
                && entry.getValue().equals(this.objects.get(entry.getKey()));
    }
}
