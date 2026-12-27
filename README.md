# zs3
An Amazon S3 bucket as a java.util.concurrent.ConcurrentMap: get, put, remove and iterate over objects like Map entries. Atomic putIfAbsent and replace via S3 conditional writes, lazily loaded values, requests signed with SigV4. Java 25 CLI in a single executable JAR, built with zb. No AWS SDK, zero dependencies. For small objects, not streaming.
