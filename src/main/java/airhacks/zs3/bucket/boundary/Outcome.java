package airhacks.zs3.bucket.boundary;

/// What a command hands back: output for a script and a report for a person, either may be empty.
public record Outcome(int status, String output, String report) {

    static final int DONE = 0;
    static final int NOT_APPLIED = 1;
    static final int FAILED = 2;

    static Outcome printed(String output) {
        return new Outcome(DONE, output, "");
    }

    static Outcome done(String report) {
        return new Outcome(DONE, "", report);
    }

    /// The bucket answered, and its content did not allow the operation.
    static Outcome notApplied(String report) {
        return new Outcome(NOT_APPLIED, "", report);
    }

    static Outcome failed(String report) {
        return new Outcome(FAILED, "", report);
    }
}
