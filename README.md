# zs3

An Amazon S3 bucket as a `java.util.concurrent.ConcurrentMap`, in a single 32 KB JAR for Java 25+.

- **32 KB, zero dependencies.** Nothing but the Java standard library: no AWS SDK, no transitive dependencies, no configuration files.
- **About 10 µs on top of the HTTP request.** Signing and mapping included, a `get` is as fast as the network and S3 allow ([measured](#overhead)).
- **Few requests.** `get` and `store` send one, `keySet` one per 1000 keys. Values are read only when asked for ([all operations](#requests)).
- **Atomic across JVMs.** `putIfAbsent`, `replace`, `remove` and `merge` use S3 conditional requests: a lock needs no additional service.

For text objects that fit into memory, not for streaming.

## Quick start

No build tool required, only Java 25+ and an existing bucket. Download the JAR:

```
curl -o zs3.jar https://repo1.maven.org/maven2/com/airhacks/zs3/2027.01.01.09/zs3-2027.01.01.09.jar
```

Save as `Hello.java`, with the name of your bucket:

```java
import airhacks.zs3.bucket.boundary.S3Map;

void main() {
    var config = S3Map.of("my-bucket");
    config.put("greeting", "hello");           // stores the object greeting
    IO.println(config.get("greeting"));
}
```

Export the [AWS access](#aws-access), here from the AWS CLI, and run it:

```
eval "$(aws configure export-credentials --format env)"
export AWS_REGION="$(aws configure get region)"
java -cp zs3.jar Hello.java
```

zs3 does not create buckets. Without one, run `./zs3bucket create my-bucket` with the script [`zs3bucket`](zs3bucket) from this repository. `./zs3bucket create` generates a short random name such as `zs3-k3v9qa` and prints it, `./zs3bucket create -region eu-central-1` does so in the given region.

## Use

zs3 is available from [Maven Central](https://central.sonatype.com/artifact/com.airhacks/zs3):

```xml
<dependency>
    <groupId>com.airhacks</groupId>
    <artifactId>zs3</artifactId>
    <version>2027.01.01.09</version>
</dependency>
```

The operations of a `ConcurrentMap`, on S3:

```java
import airhacks.zs3.bucket.boundary.S3Map;

void main() {
    var config = S3Map.of("my-bucket");

    config.store("greeting", "hello");                        // one request, put needs two for the previous value
    var acquired = config.putIfAbsent("lock", "me") == null;
    config.merge("log", "started\n", String::concat);         // appends, even with concurrent writers
    config.keySet().stream().limit(10).forEach(IO::println);  // reads no object
}
```

`S3Map.of("my-bucket")` takes the region from the environment. An application whose environment names another region or none gives it to the factory, optionally with a prefix:

```java
import airhacks.zs3.bucket.entity.Region;

S3Map.of("my-bucket", Region.EU_CENTRAL_1);
S3Map.of("my-bucket", Region.EU_CENTRAL_1, "config/");    // "greeting" is the object config/greeting
```

`Region.of("eu-central-1")` takes the name as text, also of a region without a constant: a new one, one in GovCloud or one of an S3-compatible service.

The prefix is literal: `config` also matches `configuration/`. The constructor takes a given `ZSigV4`; `new S3Map(ZSigV4.fromEnvironment(), "my-bucket", "config/")` combines a prefix with the region of the environment.

Declare fields and parameters as `ConcurrentMap<String, String>` and a `ConcurrentHashMap` replaces the bucket in tests.

### In a script

A single-file Java script needs no build of its own, the JAR is in the classpath of its shebang. An executable file `config`, without the extension `.java`:

```java
#!/usr/bin/env -Sjava\_--source\_25\_-cp\_./zs3.jar

import airhacks.zs3.bucket.boundary.S3Map;

void main(String... args) {
    var config = S3Map.of(args[0]);
    config.forEach((key, value) -> IO.println(key + "=" + value));
}
```

`./config my-bucket` prints the entries of the bucket. The path `./zs3.jar`, the download of the [quick start](#quick-start), is relative to the current directory; for a script on the `PATH`, name the JAR with `${HOME}` or an absolute path. In the shebang, `\_` stands for a blank.

The script [`zs3`](zs3) is a complete example, see [Demo](#demo). Such scripts are written with the skill `java-cli-script` from [airails.dev](https://airails.dev).

### As source

Instead of the JAR, zs3 can be embedded as a [BCE](https://bce.design) subsystem. This is a task for a coding agent with the skill [`java-conventions`](https://github.com/AdamBien/airails/blob/main/java/java-conventions/SKILL.md#copied-source) from [airails.dev](https://airails.dev), not for manual work:

```
/java-conventions embed https://github.com/AdamBien/zs3 as source
```

The agent copies `airhacks/zs3` and `airhacks/zsigv4` next to the top-level package of the application. Following the skill, it also declares the annotation `Origin` in the application's base package and marks both copies with their repository and version. A control of the application then calls `S3Map`.

### Requests

| Operation | Requests | S3 operations |
|---|---|---|
| `get`, `containsKey` | 1 | [GetObject] |
| `store` | 1 | [PutObject] |
| `putAll` | 1 per entry | [PutObject] |
| `put`, `putIfAbsent`, `replace` | up to 2, more when another writer interferes | [GetObject], [PutObject] |
| `remove` | up to 2, more when another writer interferes | [GetObject], [DeleteObject] |
| `merge`, `compute` | up to 3, more when another writer interferes | [GetObject], [PutObject], [DeleteObject] |
| `isEmpty` | 1 | [ListObjectsV2] |
| `size`, `keySet` | 1 per 1000 keys | [ListObjectsV2] |
| `values`, `entrySet` | 1 per 1000 keys, and 1 per value read | [ListObjectsV2], [GetObject] |

[GetObject]: https://docs.aws.amazon.com/AmazonS3/latest/API/API_GetObject.html
[PutObject]: https://docs.aws.amazon.com/AmazonS3/latest/API/API_PutObject.html
[DeleteObject]: https://docs.aws.amazon.com/AmazonS3/latest/API/API_DeleteObject.html
[ListObjectsV2]: https://docs.aws.amazon.com/AmazonS3/latest/API/API_ListObjectsV2.html

`store` is `put` without the previous value, only on `S3Map`.

### Overhead

Median of 20,000 sequential calls on a warm JVM, against a server on the same machine, over HTTP without TLS:

| Call | Median |
|---|---|
| GET with a plain `java.net.http.HttpClient`, unsigned | 108 µs |
| `S3Map.get` | 117 µs |

Signing takes 3 µs of the difference. With S3 instead of a local server, the network and S3 determine the duration. All maps share one `HttpClient`, which reuses its connections.

### Differences from a map in memory

- `clear`, `containsValue` and removing through a view throw an `UnsupportedOperationException`: one call would empty or download the bucket.
- `equals` and `hashCode` go by identity, `toString` names the bucket and the prefix.
- `getValue` of an entry whose object was removed throws an `IllegalStateException`; `forEach` and `values` skip it.
- An object that is not UTF-8 text throws an `UncheckedIOException`, also from `put`, `replace` and `remove`, which read it first; `store` overwrites it.
- A failed request throws a `ZSigV4.Failure` and is not repeated. After the kind `UNAVAILABLE` it is unknown whether a write took place.
- Objects are written as `text/plain; charset=utf-8`; replacing an object drops its metadata.

The reasons are in the [package doc](src/main/java/airhacks/zs3/bucket/package-info.java).

## Demo

The script [`zs3`](zs3) performs one operation of the map per call. It runs from the project root after a build:

```
./zs3 my-bucket put greeting hello
./zs3 my-bucket get greeting
./zs3 my-bucket replace greeting hello bye
./zs3 my-bucket list
```

`./zs3 -help` lists the commands and the exit status.

## AWS access

`S3Map.of` reads it from the environment; a region given to `S3Map.of` replaces the one found there:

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

The script `zs3bucket` reads the same variables; a region given after the bucket, or with `-region` when the name is generated, replaces the one of the environment. `create` requires `s3:CreateBucket` and `s3:ListBucket`, `delete` requires `s3:DeleteBucket`.

## Build

Requires [zb](https://github.com/AdamBien/zb) and [zunit](https://github.com/AdamBien/zunit) on the `PATH`.

```
zb
```

`zb` compiles, packages `zbo/zs3.jar` and runs the tests against a stand-in for S3, without AWS access. The version is kept in `version.txt` and incremented with [zbump](https://github.com/AdamBien/zeeds/blob/main/zbump).

The manually started workflow [`Publish to Maven Central`](.github/workflows/central.yml) uploads `com.airhacks:zs3` in the version from `version.txt` with [zcentral](https://github.com/AdamBien/zcentral), which takes the metadata from [`.zb`](.zb). The upload is released in the Central Portal by hand.

---

architecture by [bce.design](https://bce.design) | package docs by [sbce.space](https://sbce.space) | built by [zb](https://github.com/AdamBien/zb) | tested by [zunit](https://github.com/AdamBien/zunit)
