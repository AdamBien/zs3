/// # zs3
/// > Offers the objects of an Amazon S3 bucket as the entries of a `ConcurrentMap`, to Java code and at the command line.
///
/// ## Components
/// - `bucket` calls `configuration` for the bucket and the prefix the command line does not name, `console` for its reports and `version` for the version it prints.
///
/// ## Decisions
/// - D1 — zsigv4 signs the requests. _(rejected: the AWS SDK, which ends the zero-dependency build)_
/// - D2 — AWS credentials come from the environment only, never from the configuration or the command line.
package airhacks.zs3;
