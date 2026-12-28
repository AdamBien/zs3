# zs3

An Amazon S3 bucket as a `java.util.concurrent.ConcurrentMap`: get, put, remove and iterate over objects like `Map` entries. Atomic `putIfAbsent` and `replace` via S3 conditional writes, lazily loaded values, requests signed with SigV4. A Java 25 CLI in a single executable JAR, built with [zb](https://github.com/AdamBien/zb). No AWS SDK, zero dependencies. For small text objects, not streaming.

## Use in Java

```java
var settings = new BucketMap(ZSigV4.fromEnvironment(), "my-bucket", "config/");

settings.put("greeting", "hello");                       // object config/greeting
settings.putIfAbsent("lock", "me");                      // null: the lock is taken
settings.merge("counter", "1", this::sum);               // atomic across JVMs
settings.keySet().stream().filter(this::isOutdated);     // lists page by page, reads no object
```

The prefix is given at construction and is literal: with `config`, instead of `config/`, the map also holds the keys of `configuration/`. An empty prefix is the whole bucket.

`BucketMap` is a `ConcurrentMap<String, String>`; in a test, a `ConcurrentHashMap` replaces it.

## Use at the command line

```
zb
java -jar zbo/zs3.jar -bucket my-bucket -prefix config/ put greeting hello
java -jar zbo/zs3.jar -bucket my-bucket -prefix config/ get greeting
```

| Command | Effect |
|---|---|
| `list` | print the keys, one per line |
| `get <key>` | print the value, without a line break added |
| `put <key> <value>` | store the value, replacing a present one |
| `putIfAbsent <key> <value>` | store the value if the key is absent |
| `replace <key> <expected> <value>` | store the value if the key holds the expected one |
| `remove <key>` | remove the key and its value |

Options (`-bucket`, `-prefix`, `-help`, `-version`) come before the command and take a value as `-bucket name` or `-bucket:name`. What follows the command belongs to it, so a value may start with `-`.

| Exit status | Meaning |
|---|---|
| 0 | done |
| 1 | not applied: the key is absent, already present or holds another value |
| 2 | failed: invalid command line, missing access, or S3 refused or did not answer |

## Requests

| Operation | Requests |
|---|---|
| `get`, `containsKey`, `store` | 1 |
| `putIfAbsent` | 1 when the key is absent, else 2 |
| `put`, `replace`, `remove` | 2, because they return or compare the previous value |
| `isEmpty` | 1 |
| `size`, `keySet` | 1 per 1000 keys |
| `values`, `entrySet` with values | 1 per 1000 keys and 1 per value read |

When another writer changes the object in between, the operation reads it again and decides again. `store(key, value)` replaces without reading; the command `put` uses it.

## Where it differs from a map in memory

- `clear` and `containsValue` throw an `UnsupportedOperationException`, as does removing through `keySet`, `values` or `entrySet`.
- `equals` and `hashCode` go by identity, `toString` names the bucket and the prefix.
- Iterating is weakly consistent. `getValue` of an entry whose object was removed throws an `IllegalStateException`; `forEach` and `values` skip it.
- Values are UTF-8 text. Reading any other object throws an `UncheckedIOException`.
- A failed request throws a `ZSigV4.Failure` and is not repeated. After the kind `UNAVAILABLE` it is unknown whether a write took place.
- Objects are written as `text/plain; charset=utf-8`; replacing an object drops its metadata.
- Keys that are empty or have a `.` or `..` segment are refused.

## AWS access

From the environment only:

| Variable | Meaning |
|---|---|
| `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` | required |
| `AWS_SESSION_TOKEN` | required for temporary credentials |
| `AWS_REGION`, else `AWS_DEFAULT_REGION` | region of the bucket, `us-east-1` when neither is set |
| `AWS_ENDPOINT_URL_S3` | address of an S3-compatible service; it has to support `If-Match` and `If-None-Match` for writes and deletes |

After an AWS SSO sign-in:

```
eval "$(aws configure export-credentials --format env)"
```

The access needs `s3:GetObject`, `s3:PutObject`, `s3:DeleteObject` and `s3:ListBucket`. Without `s3:ListBucket`, S3 answers a missing key with "access denied" instead of "not found", so an absent key is reported as a failure.

## Configuration

Optional. `bucket` and `prefix` are read from `~/.zs3/app.properties`, then `./app.properties`, then `-D` system properties; a later source wins, and an option wins over all of them.

```properties
bucket=my-bucket
prefix=config/
```

## Build and test

Java 25+, [zb](https://github.com/AdamBien/zb) and [zunit](https://github.com/AdamBien/zunit). `zb` compiles, packages `zbo/zs3.jar` and runs the tests in `test/` against a stand-in for S3; they need no AWS access.
