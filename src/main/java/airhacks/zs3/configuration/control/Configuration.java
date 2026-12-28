package airhacks.zs3.configuration.control;

public interface Configuration {

    /// bucket used when the command line names none, empty if not set
    static String bucket() {
        return ZCfg.string("bucket", "");
    }

    /// prefix used when the command line names none; the whole bucket if not set
    static String prefix() {
        return ZCfg.string("prefix", "");
    }
}
