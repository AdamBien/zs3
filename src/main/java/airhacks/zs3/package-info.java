/// # zs3
/// > Offers the objects of an Amazon S3 bucket as the entries of a `ConcurrentMap`, to Java applications.
///
/// ## Components
/// - `bucket`
///
/// ## Decisions
/// - D1 — zsigv4 signs the requests. _(rejected: the AWS SDK, which ends the zero-dependency build)_
/// - D2 — AWS credentials come from the environment only, never from a configuration file or the command line.
/// - D3 — The JAR is a library without a main class; the script `zs3` is a demo that uses it. _(why: an `airhacks.App`, a configuration and an option parser would end up in every host application; rejected: a command line in the JAR)_
package airhacks.zs3;
