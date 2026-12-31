package airhacks.zs3.bucket.boundary;

import module java.base;
import airhacks.zs3.console.control.Log;
import airhacks.zs3.version.control.Version;
import airhacks.zsigv4.ZSigV4;

/// The command-line entry: performs one operation of the map per call.
public interface BucketCommands {

    static void run(List<String> arguments) {
        var outcome = perform(arguments, System.getenv());
        System.out.writeBytes(outcome.output().getBytes(StandardCharsets.UTF_8));
        System.out.flush();
        if (outcome.status() != Outcome.DONE) {
            Log.error(outcome.report());
            System.exit(outcome.status());
        }
        if (!outcome.report().isEmpty()) {
            Log.success(outcome.report());
        }
    }

    static Outcome perform(List<String> arguments, Map<String, String> environment) {
        try {
            var args = Args.from(arguments);
            if (args.help()) {
                return Outcome.printed(usage());
            }
            if (args.version()) {
                return Outcome.printed("zs3 " + Version.current() + "\n");
            }
            var command = Command.from(args.words());
            if (args.bucket().isEmpty()) {
                return Outcome.failed("the bucket is missing: name it with -bucket or configure it");
            }
            var objects = new S3Map(ZSigV4.from(environment), args.bucket(), args.prefix());
            return perform(command, args.words().subList(1, args.words().size()), objects);
        } catch (IllegalArgumentException e) {
            return Outcome.failed(e.getMessage() + " (see -help)");
        } catch (UncheckedIOException e) {
            return Outcome.failed(e.getMessage());
        } catch (ZSigV4.Failure failure) {
            return Outcome.failed(report(failure));
        }
    }

    static Outcome perform(Command command, List<String> operands, S3Map objects) {
        return switch (command) {
            case LIST -> list(objects);
            case GET -> get(objects, operands.getFirst());
            case PUT -> put(objects, operands.getFirst(), operands.getLast());
            case PUT_IF_ABSENT -> putIfAbsent(objects, operands.getFirst(), operands.getLast());
            case REPLACE -> replace(objects, operands.getFirst(), operands.get(1), operands.getLast());
            case REMOVE -> remove(objects, operands.getFirst());
        };
    }

    static Outcome list(S3Map objects) {
        return Outcome.printed(objects.keySet().stream()
                .map(key -> key + "\n")
                .collect(Collectors.joining()));
    }

    static Outcome get(S3Map objects, String key) {
        var value = objects.get(key);
        return value == null ? absent(key) : Outcome.printed(value);
    }

    static Outcome put(S3Map objects, String key, String value) {
        objects.store(key, value);
        return stored(key);
    }

    static Outcome putIfAbsent(S3Map objects, String key, String value) {
        var present = objects.putIfAbsent(key, value);
        return present == null ? stored(key) : Outcome.notApplied("the key '%s' is already present".formatted(key));
    }

    static Outcome replace(S3Map objects, String key, String expected, String value) {
        return objects.replace(key, expected, value)
                ? stored(key)
                : Outcome.notApplied("the key '%s' does not hold the expected value".formatted(key));
    }

    static Outcome remove(S3Map objects, String key) {
        return objects.remove(key) == null ? absent(key) : Outcome.done("removed '%s'".formatted(key));
    }

    static Outcome stored(String key) {
        return Outcome.done("stored '%s'".formatted(key));
    }

    static Outcome absent(String key) {
        return Outcome.notApplied("the key '%s' is absent".formatted(key));
    }

    static String report(ZSigV4.Failure failure) {
        var problem = switch (failure.kind()) {
            case ACCESS_MISSING -> "the AWS access is missing: ";
            case ACCESS_EXPIRED -> "the AWS access is expired: ";
            case ACCESS_DENIED -> "Amazon S3 denied the access: ";
            case THROTTLED -> "Amazon S3 asks for fewer requests: ";
            case UNAVAILABLE -> "Amazon S3 is not available: ";
            case REFUSED -> "Amazon S3 refused the request: ";
        };
        return problem + failure.reason();
    }

    static String usage() {
        return """
                Usage: zs3 [options] <command>

                Commands:
                %s

                Options, before the command:
                %s

                Exit status: 0 done, 1 not applied (key absent, present or changed), 2 failed

                The AWS access comes from the environment. After an AWS SSO sign-in:
                  eval "$(aws configure export-credentials --format env)"
                  export AWS_REGION="$(aws configure get region)"
                """.formatted(Command.usage(), Arg.usage());
    }
}
