# AGENTS.md

Zero-dependency Java 25 library: `S3Map` is the product, the script `zs3` only a demo of it. The rules live in the skills, not here.

- `/java-cli-app` — project shape, build, code style (composes `/bce`, `/java-conventions`, `/zunit`)
- [zb](https://github.com/AdamBien/zb) — build with `zb`, which reports the missing main class: the JAR is a library. Run the demo with `./zs3`
- [zunit](https://github.com/AdamBien/zunit) — tests are `*Test.java` and `*IT.java` scripts in `test/`, run by every `zb` build against `test/FakeS3.java`; no AWS access needed
- [zbump](https://github.com/AdamBien/zeeds/blob/main/zbump) — run it with every change; it increments `version.txt`. The scripts `zs3` and `zs3bucket` keep their own versions
- [zcentral](https://github.com/AdamBien/zcentral) — publishes to Maven Central, only from the workflow `central.yml`; its metadata is in `.zb`
- `airhacks.zsigv4` is an unchanged copy; replace it, never edit it

Decisions, with their reasons, are in the package docs: [`zs3`](src/main/java/airhacks/zs3/package-info.java) and [`bucket`](src/main/java/airhacks/zs3/bucket/package-info.java).
