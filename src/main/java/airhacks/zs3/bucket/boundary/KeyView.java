package airhacks.zs3.bucket.boundary;

import module java.base;

/// The keys, read-only.
/// The inherited spliterator and `toArray` would list the bucket once more, only to learn the size.
class KeyView extends AbstractSet<String> {

    BucketMap objects;

    KeyView(BucketMap objects) {
        this.objects = objects;
    }

    @Override
    public Stream<String> stream() {
        return this.objects.keys();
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
    public boolean contains(Object key) {
        return this.objects.containsKey(key);
    }
}
