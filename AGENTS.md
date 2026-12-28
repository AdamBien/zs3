# AGENTS.md

Zero-dependency Java 25 CLI application and source library. The rules live in the skills, not here.

- `/java-cli-app` — project shape, build, code style (composes `/bce`, `/java-conventions`, `/zunit`)
- [zb](https://github.com/AdamBien/zb) — build with `zb`, run with `java -jar zbo/zs3.jar`
- [zunit](https://github.com/AdamBien/zunit) — tests are `*Test.java` scripts in `test/`, run by every `zb` build against `test/FakeS3.java`; no AWS access needed
- `airhacks.zsigv4` is an unchanged copy; replace it, never edit it

Decisions, with their reasons, are in the package docs: [`zs3`](src/main/java/airhacks/zs3/package-info.java) and [`bucket`](src/main/java/airhacks/zs3/bucket/package-info.java).
