/// # Bucket
/// > Offers the objects of one bucket whose keys start with a prefix as the entries of a `ConcurrentMap`.
///
/// ## Boundary
/// - `S3Map`
///
/// ## Decisions
/// - D1 — The prefix is given at construction and is literal: `config/` and `config` are different prefixes. _(why: S3 has no folders; rejected: adding a missing `/`)_
/// - D2 — Every write that depends on the current object is conditional on its ETag; when another writer was faster, the object is read again and the decision is repeated. _(rejected: comparing the ETag with an MD5 of the expected value, which fails for objects encrypted with SSE-KMS)_
/// - D3 — `clear`, `containsValue` and removal through a view are refused. _(why: one harmless-looking call would empty or download the bucket)_
/// - D4 — `equals` and `hashCode` go by identity and `toString` names the place only. _(why: the contract of `Map` would download every object for a log statement; rejected: following it)_
/// - D5 — Values are UTF-8 text, and an object that holds anything else is refused. _(why: `replace` and `remove` compare values, `byte[]` compares by identity; rejected: replacing malformed bytes, which corrupts the object at the next write)_
/// - D6 — `containsKey` reads the object. _(why: the answer to a HEAD request does not tell a missing object from a missing bucket)_
/// - D7 — Keys with a `.` or `..` segment are refused. _(why: a proxy that resolves them would reach another object, or another bucket)_
/// - D8 — No request is repeated after a failure. _(why: the caller knows whether an unanswered write may be sent twice)_
/// - D9 — `S3Map.of` takes the AWS access from the environment, the constructor takes a given one. The region can be given to `of` as a `Region`, the prefix only together with it. _(why: the environment belongs to the host application, which may use buckets in several regions; as two texts, a region would silently become a prefix; rejected: a builder, for one required and two optional settings; an enum of all regions, which excludes newer regions and the names of S3-compatible services, the constants of `Region` only save typing)_
/// - D10 — The bucket has to exist; a missing one is reported, never created. The script `zs3bucket` creates and deletes buckets. _(why: a mistyped name would create a bucket, and a lock in it would exclude nobody; rejected: creating it at the first write)_
///
/// ## Out of scope
/// - objects larger than memory, streaming, multipart uploads
/// - metadata, versions, ranges, presigned URLs
package airhacks.zs3.bucket;
