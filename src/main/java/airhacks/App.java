package airhacks;

import airhacks.zs3.bucket.boundary.BucketCommands;
import airhacks.zs3.configuration.control.ZCfg;
import java.util.List;

public interface App {

    static void main(String... args) {
        ZCfg.load("zs3");
        BucketCommands.run(List.of(args));
    }

}
