# zs3

zs3 offers the objects of an Amazon S3 bucket as the entries of a `java.util.concurrent.ConcurrentMap`, to Java applications and at the command line. `putIfAbsent`, `replace`, `remove` and `merge` are atomic across JVMs through S3 conditional requests. Plain Java 25, no AWS SDK, zero dependencies. For text objects that fit into memory, not for streaming.

## Prerequisites

Java 25+ to run. [zb](https://github.com/AdamBien/zb) and [zunit](https://github.com/AdamBien/zunit) on the `PATH` to build.

An existing bucket, and the [AWS access](#aws-access) in the environment. zs3 does not create buckets, the script [`zs3bucket`](zs3bucket) does:

```
./zs3bucket create my-bucket
```

## Build

```
zb
```

`zb` compiles, packages `zbo/zs3.jar` and runs the tests against a stand-in for S3, without AWS access. The version is kept in `version.txt` and incremented with [zbump](https://github.com/AdamBien/zeeds/blob/main/zbump).

## Use in Java

With `zbo/zs3.jar` on the classpath:

```java
import airhacks.zs3.bucket.boundary.S3Map;

void main() {
    var config = S3Map.of("my-bucket", "config/");

    config.put("greeting", "hello");                          // stores the object config/greeting
    var acquired = config.putIfAbsent("lock", "me") == null;
    config.merge("log", "started\n", String::concat);         // appends, even with concurrent writers
    config.keySet().stream().limit(10).forEach(IO::println);  // reads no object
}
```

The prefix is literal: `config` also matches `configuration/`, `S3Map.of("my-bucket")` is the whole bucket. `S3Map.of("my-bucket", "config/", "eu-central-1")` names the region of the bucket, for an application whose environment names another one or none. The constructor takes a given `ZSigV4` instead of the access in the environment. Declare fields and parameters as `ConcurrentMap<String, String>` and a `ConcurrentHashMap` replaces the bucket in tests.

### Requests

| Operation | Requests |
|---|---|
| `get`, `containsKey`, `isEmpty`, `store` | 1 |
| `put`, `putIfAbsent`, `replace`, `remove` | up to 2, more when another writer interferes |
| `merge`, `compute` | up to 3, more when another writer interferes |
| `size`, `keySet` | 1 per 1000 keys |
| `values`, `entrySet` | 1 per 1000 keys, and 1 per value read |

`store` is `put` without the previous value, only on `S3Map`.

### Differences from a map in memory

- `clear`, `containsValue` and removing through a view throw an `UnsupportedOperationException`: one call would empty or download the bucket.
- `equals` and `hashCode` go by identity, `toString` names the bucket and the prefix.
- `getValue` of an entry whose object was removed throws an `IllegalStateException`; `forEach` and `values` skip it.
- An object that is not UTF-8 text throws an `UncheckedIOException`, also from `put`, `replace` and `remove`, which read it first; `store` overwrites it.
- A failed request throws a `ZSigV4.Failure` and is not repeated. After the kind `UNAVAILABLE` it is unknown whether a write took place.
- Objects are written as `text/plain; charset=utf-8`; replacing an object drops its metadata.

The reasons are in the [package doc](src/main/java/airhacks/zs3/bucket/package-info.java).

## Use at the command line

Install the JAR and its launcher [`zs3`](zs3); after a new build repeat only the `cp`:

```
mkdir -p ~/.zs3
cp zbo/zs3.jar zs3 ~/.zs3/
sudo ln -s ~/.zs3/zs3 /usr/local/bin/zs3
```

```
zs3 -bucket my-bucket -prefix config/ put greeting hello
zs3 -bucket my-bucket -prefix config/ get greeting
```

Without the installation, `java -jar zbo/zs3.jar` takes the same arguments. It also starts faster, because the launcher is compiled at every call.

| Command | Effect |
|---|---|
| `list` | print the keys, one per line |
| `get <key>` | print the value, without a line break added |
| `put <key> <value>` | store the value, replacing a present one |
| `putIfAbsent <key> <value>` | store the value if the key is absent |
| `replace <key> <expected> <value>` | store the value if the key holds the expected one |
| `remove <key>` | remove the key and its value |

Options come before the command; `-help` lists them. The exit status is 0 when done, 1 when not applied (the key is absent, already present or holds another value) and 2 when failed, so a script can tell a lock held by someone else from an outage. This migration runs once, because the lock is never removed:

```
zs3 -bucket my-bucket putIfAbsent lock "$HOSTNAME" && ./migrate.sh
```

After an outage the lock may be stored nevertheless; `get lock` tells who holds it. If `~/.zs3/zs3.jar` is missing, the launcher reports a compiler error and also ends with 1.

### Configuration

Optional defaults for `-bucket` and `-prefix`, read from `~/.zs3/app.properties`, then `./app.properties`, then `-D` system properties of `java -jar`; a later source wins, an option wins over all of them.

```properties
bucket=my-bucket
prefix=config/
```

## AWS access

`S3Map.of` and the command line read it from the environment; a region given to `S3Map.of` replaces the one found there:

| Variable | Meaning |
|---|---|
| `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` | required |
| `AWS_SESSION_TOKEN` | required for temporary credentials |
| `AWS_REGION`, else `AWS_DEFAULT_REGION` | region of the bucket, `us-east-1` when neither is set |
| `AWS_ENDPOINT_URL_S3`, else `AWS_ENDPOINT_URL` | address of an S3-compatible service; it has to support `If-None-Match` on PUT and `If-Match` on PUT and DELETE |

After an AWS SSO sign-in, the AWS CLI exports the credentials, but not the region:

```
eval "$(aws configure export-credentials --format env)"
export AWS_REGION="$(aws configure get region)"
```

Required permissions: `s3:GetObject`, `s3:PutObject`, `s3:DeleteObject` and `s3:ListBucket`. Without `s3:ListBucket`, S3 denies access to an absent key instead of reporting it as absent.

`zs3bucket` reads the same variables; a region given as the last argument replaces the one of the environment. `create` requires `s3:CreateBucket` and `s3:ListBucket`, `delete` requires `s3:DeleteBucket`.
