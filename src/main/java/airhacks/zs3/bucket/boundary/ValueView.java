package airhacks.zs3.bucket.boundary;

import module java.base;

/// The values, read-only.
/// The inherited spliterator and `toArray` would list the bucket once more, only to learn the size.
class ValueView extends AbstractCollection<String> {

    BucketMap objects;

    ValueView(BucketMap objects) {
        this.objects = objects;
    }

    @Override
    public Stream<String> stream() {
        return this.objects.keys()
                .map(this.objects::get)
                .filter(Objects::nonNull);
    }

    @Override
    public Iterator<String> iterator() {
        return stream().iterator();
    }

    @Override
    public Spliterator<String> spliterator() {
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
    public boolean contains(Object value) {
        return this.objects.containsValue(value);
    }
}
